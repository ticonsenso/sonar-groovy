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
import java.util.List;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/** Reads what the design rules look at, with the line where each thing is written. */
final class DesignFiles {

  /**
   * A property of a step or an adapter of the flow. The owner is the name of that step or adapter,
   * and the properties of one same step or adapter have the same group.
   */
  record Property(String key, String value, int line, String owner, int group) {}

  /** The location of a port of a WSDL. */
  record Address(String location, int line) {}

  /** An element that is open while reading. */
  private record Element(String name, int id, boolean property) {}

  private static final String NO_NAME = "";

  private DesignFiles() {}

  /** The {@code <property><key/><value/></property>} entries of a design file. */
  static List<Property> properties(InputStream design) throws IOException {
    List<Property> result = new ArrayList<>();
    Deque<Element> open = new ArrayDeque<>();
    int elements = 0;
    String key = null;
    String value = null;
    int line = 0;
    try {
      XMLStreamReader reader = reader(design);
      while (reader.hasNext()) {
        int event = reader.next();
        if (event == XMLStreamConstants.START_ELEMENT) {
          String element = reader.getLocalName();
          boolean inProperty = !open.isEmpty() && open.peek().property();
          if (inProperty && "key".equals(element)) {
            key = reader.getElementText().trim();
          } else if (inProperty && "value".equals(element)) {
            line = reader.getLocation().getLineNumber();
            value = reader.getElementText();
          } else {
            boolean property = "property".equals(element);
            if (property) {
              key = null;
              value = null;
            }
            String name = reader.getAttributeValue(null, "name");
            open.push(new Element(name == null ? NO_NAME : name.trim(), ++elements, property));
          }
        } else if (event == XMLStreamConstants.END_ELEMENT) {
          Element closed = open.pop();
          if (closed.property() && key != null && value != null) {
            result.add(new Property(key, value, line, owner(open), group(open)));
          }
        }
      }
      reader.close();
    } catch (XMLStreamException e) {
      throw new IOException(e);
    }
    return result;
  }

  /** The {@code location} of every {@code address} element of a WSDL. */
  static List<Address> addresses(InputStream wsdl) throws IOException {
    List<Address> result = new ArrayList<>();
    try {
      XMLStreamReader reader = reader(wsdl);
      while (reader.hasNext()) {
        if (reader.next() == XMLStreamConstants.START_ELEMENT
            && "address".equals(reader.getLocalName())) {
          String location = reader.getAttributeValue(null, "location");
          if (location != null) {
            result.add(new Address(location, reader.getLocation().getLineNumber()));
          }
        }
      }
      reader.close();
    } catch (XMLStreamException e) {
      throw new IOException(e);
    }
    return result;
  }

  /** The name of the nearest element that has one. */
  private static String owner(Deque<Element> open) {
    for (Element element : open) {
      if (!element.name().isEmpty()) {
        return element.name();
      }
    }
    return NO_NAME;
  }

  private static int group(Deque<Element> open) {
    return open.isEmpty() ? 0 : open.peek().id();
  }

  private static XMLStreamReader reader(InputStream input) throws XMLStreamException {
    XMLInputFactory factory = XMLInputFactory.newInstance();
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    factory.setProperty(XMLInputFactory.IS_COALESCING, true);
    return factory.createXMLStreamReader(input);
  }
}
