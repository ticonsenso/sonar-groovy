/*
 * Sonar Groovy Plugin
 * Copyright (C) 2010-2026 SonarQube Community
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */
package org.sonar.plugins.groovy.iflow;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * The design of an integration flow as a tree: its processes, the steps and the events inside them,
 * its participants and its channels, each one with its own properties and the line where it is
 * written. The drawing of the flow is left out.
 */
final class DesignModel {

  static final String PROCESS = "process";
  static final String SUB_PROCESS = "subProcess";
  static final String PARTICIPANT = "participant";
  static final String CHANNEL = "messageFlow";
  static final String START_EVENT = "startEvent";
  static final String END_EVENT = "endEvent";
  static final String ERROR_DEFINITION = "errorEventDefinition";
  static final String ESCALATION_DEFINITION = "escalationEventDefinition";
  static final String MESSAGE_DEFINITION = "messageEventDefinition";
  static final String TIMER_DEFINITION = "timerEventDefinition";

  private static final String PROPERTY = "property";
  private static final String EXTENSIONS = "extensionElements";
  private static final String DRAWING = "BPMNDiagram";

  /** The value of a property, with the line where it is written. */
  record Value(String text, int line) {}

  /** An element of the design, with its own properties and the elements inside it. */
  static final class Node {

    private final String kind;
    private final Map<String, String> attributes;
    private final int line;
    private final Map<String, Value> properties = new LinkedHashMap<>();
    private final List<Node> children = new ArrayList<>();

    private Node(String kind, Map<String, String> attributes, int line) {
      this.kind = kind;
      this.attributes = attributes;
      this.line = line;
    }

    String kind() {
      return kind;
    }

    int line() {
      return line;
    }

    List<Node> children() {
      return children;
    }

    Map<String, Value> properties() {
      return properties;
    }

    /** The attribute, without its namespace; empty when the element does not have it. */
    String attribute(String name) {
      return attributes.getOrDefault(name, "");
    }

    String name() {
      return attribute("name");
    }

    /** The value of the property; empty when the element does not have it. */
    String property(String key) {
      Value value = properties.get(key);
      return value == null ? "" : value.text().trim();
    }

    /** The line of the property, or the one of the element when it does not have it. */
    int lineOf(String key) {
      Value value = properties.get(key);
      return value == null ? line : value.line();
    }

    List<Node> children(String childKind) {
      return children.stream().filter(child -> child.kind.equals(childKind)).toList();
    }

    boolean hasChild(String childKind) {
      return children.stream().anyMatch(child -> child.kind.equals(childKind));
    }

    /** The element and every element inside it, in the order they are written. */
    List<Node> withDescendants() {
      List<Node> all = new ArrayList<>();
      collect(all);
      return all;
    }

    private void collect(List<Node> all) {
      all.add(this);
      children.forEach(child -> child.collect(all));
    }
  }

  private final List<Node> nodes = new ArrayList<>();

  private DesignModel(Node root) {
    root.children.forEach(child -> child.collect(nodes));
  }

  /** Every element of the design, in the order they are written. */
  List<Node> nodes() {
    return nodes;
  }

  List<Node> nodes(String kind) {
    return nodes.stream().filter(node -> node.kind.equals(kind)).toList();
  }

  /** Whether the value of some property has the text. */
  boolean mentions(String text) {
    return nodes.stream()
        .flatMap(node -> node.properties.values().stream())
        .anyMatch(value -> value.text().contains(text));
  }

  static DesignModel read(InputStream design) throws IOException {
    Node root = new Node("", Map.of(), 0);
    Deque<Node> open = new ArrayDeque<>();
    open.push(root);
    try {
      XMLStreamReader reader = DesignFiles.reader(design);
      while (reader.hasNext()) {
        int event = reader.next();
        if (event == XMLStreamConstants.START_ELEMENT) {
          start(reader, open);
        } else if (event == XMLStreamConstants.END_ELEMENT) {
          open.pop();
        }
      }
      reader.close();
    } catch (XMLStreamException e) {
      throw new IOException(e);
    }
    return new DesignModel(root);
  }

  /**
   * Opens an element. A property and the drawing are read here up to their end, so the loop of
   * {@link #read} never sees it and nothing is left open for them.
   */
  private static void start(XMLStreamReader reader, Deque<Node> open) throws XMLStreamException {
    String element = reader.getLocalName();
    Node owner = open.peek();
    if (PROPERTY.equals(element)) {
      readProperty(reader, owner);
    } else if (DRAWING.equals(element)) {
      skip(reader);
    } else if (EXTENSIONS.equals(element)) {
      open.push(owner);
    } else {
      Node node = new Node(element, attributes(reader), reader.getLocation().getLineNumber());
      owner.children.add(node);
      open.push(node);
    }
  }

  private static void readProperty(XMLStreamReader reader, Node owner) throws XMLStreamException {
    String key = null;
    String value = null;
    int line = 0;
    while (reader.nextTag() == XMLStreamConstants.START_ELEMENT) {
      if ("key".equals(reader.getLocalName())) {
        key = reader.getElementText().trim();
      } else if ("value".equals(reader.getLocalName())) {
        line = reader.getLocation().getLineNumber();
        value = reader.getElementText();
      } else {
        skip(reader);
      }
    }
    if (key != null && value != null) {
      owner.properties.putIfAbsent(key, new Value(value, line));
    }
  }

  /** Reads up to the end of the element that was just opened. */
  private static void skip(XMLStreamReader reader) throws XMLStreamException {
    int depth = 1;
    while (depth > 0 && reader.hasNext()) {
      int event = reader.next();
      if (event == XMLStreamConstants.START_ELEMENT) {
        depth++;
      } else if (event == XMLStreamConstants.END_ELEMENT) {
        depth--;
      }
    }
  }

  private static Map<String, String> attributes(XMLStreamReader reader) {
    Map<String, String> attributes = new LinkedHashMap<>();
    for (int index = 0; index < reader.getAttributeCount(); index++) {
      attributes.put(reader.getAttributeLocalName(index), reader.getAttributeValue(index).trim());
    }
    return attributes;
  }
}
