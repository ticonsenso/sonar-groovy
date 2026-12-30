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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.batch.rule.internal.ActiveRulesBuilder;
import org.sonar.api.batch.rule.internal.NewActiveRule;
import org.sonar.api.batch.sensor.internal.SensorContextTester;
import org.sonar.api.batch.sensor.issue.Issue;
import org.sonar.api.batch.sensor.issue.IssueLocation;
import org.sonar.api.rule.RuleKey;

/**
 * A made-up integration flow, written to a folder the way an export keeps it: the design, the
 * manifest with its name, the file with its description and its scripts. The sensor runs on it.
 */
final class TestFlow {

  private static final String DESIGN =
      "src/main/resources/scenarioflows/integrationflow/Flujo.iflw";

  private final Path base;
  private final List<String> elements = new ArrayList<>();
  private SensorContextTester context;
  private String design;

  TestFlow(File base) {
    this.base = base.toPath();
  }

  static String element(String kind, String attributes, String... contents) {
    return "<bpmn2:"
        + kind
        + (attributes.isEmpty() ? "" : " " + attributes)
        + ">\n"
        + String.join("\n", contents)
        + "\n</bpmn2:"
        + kind
        + ">";
  }

  static String named(String kind, String name, String... contents) {
    return element(kind, "name=\"" + name + "\"", contents);
  }

  /** The properties of an element, each key followed by its value. */
  static String properties(String... keysAndValues) {
    StringBuilder xml = new StringBuilder("<bpmn2:extensionElements>\n");
    for (int index = 0; index < keysAndValues.length; index += 2) {
      xml.append("<ifl:property>\n<key>")
          .append(keysAndValues[index])
          .append("</key>\n<value>")
          .append(keysAndValues[index + 1].replace("&", "&amp;").replace("<", "&lt;"))
          .append("</value>\n</ifl:property>\n");
    }
    return xml.append("</bpmn2:extensionElements>").toString();
  }

  static String channel(String name, String... keysAndValues) {
    return named("messageFlow", name, properties(keysAndValues));
  }

  static String step(String name, String... keysAndValues) {
    return named("callActivity", name, properties(keysAndValues));
  }

  /** A row of the table of a Content Modifier that creates a header or a property. */
  static String row(String name, String type, String value) {
    return "<row><cell id='Action'>Create</cell><cell id='Type'>"
        + type
        + "</cell><cell id='Value'>"
        + value
        + "</cell><cell id='Default'></cell><cell id='Name'>"
        + name
        + "</cell><cell id='Datatype'></cell></row>";
  }

  TestFlow name(String name) throws IOException {
    return write(
        "META-INF/MANIFEST.MF",
        "Manifest-Version: 1.0\nBundle-Name: " + name + "\nBundle-SymbolicName: " + name + "\n");
  }

  TestFlow description(String description) throws IOException {
    return write("metainfo.prop", "#Store metainfo properties\ndescription=" + description + "\n");
  }

  TestFlow script(String file, String... lines) throws IOException {
    return write("src/main/resources/script/" + file, String.join("\n", lines));
  }

  TestFlow with(String... xml) {
    elements.addAll(List.of(xml));
    return this;
  }

  /** Runs the sensor with these rules active, and returns what it found as "rule line". */
  List<String> check(String... keys) throws IOException {
    ActiveRulesBuilder rules = new ActiveRulesBuilder();
    for (String key : keys) {
      rules.addRule(rule(key).build());
    }
    return check(rules);
  }

  List<String> check(NewActiveRule.Builder rule) throws IOException {
    return check(new ActiveRulesBuilder().addRule(rule.build()));
  }

  static NewActiveRule.Builder rule(String key) {
    return new NewActiveRule.Builder()
        .setRuleKey(RuleKey.of(IflowRulesDefinition.REPOSITORY_KEY, key));
  }

  private List<String> check(ActiveRulesBuilder rules) throws IOException {
    design =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<bpmn2:definitions xmlns:bpmn2=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
            + " xmlns:ifl=\"http:///com.sap.ifl.model/Ifl.xsd\">\n"
            + String.join("\n", elements)
            + "\n</bpmn2:definitions>\n";
    write(DESIGN, design);
    context = SensorContextTester.create(base);
    context
        .fileSystem()
        .add(
            TestInputFileBuilder.create("flujo", base.toFile(), base.resolve(DESIGN).toFile())
                .setLanguage(Iflow.KEY)
                .setCharset(StandardCharsets.UTF_8)
                .setContents(design)
                .build());
    context.setActiveRules(rules.build());
    new IflowSensor().execute(context);
    return context.allIssues().stream()
        .map(issue -> issue.ruleKey().rule() + " " + line(issue.primaryLocation()))
        .toList();
  }

  List<String> messages() {
    return context.allIssues().stream()
        .map(Issue::primaryLocation)
        .map(IssueLocation::message)
        .toList();
  }

  /** The line of the design where a text is first written. */
  int lineOf(String text) {
    int position = design.indexOf(text);
    if (position < 0) {
      throw new IllegalArgumentException(text);
    }
    return (int) design.substring(0, position).chars().filter(c -> c == '\n').count() + 1;
  }

  /** How an issue on a line of the design is told. */
  String at(String rule, String text) {
    return rule + " " + lineOf(text);
  }

  private static int line(IssueLocation location) {
    return location.textRange() == null ? 0 : location.textRange().start().line();
  }

  private TestFlow write(String path, String contents) throws IOException {
    Path file = base.resolve(path);
    Files.createDirectories(file.getParent());
    Files.write(file, contents.getBytes(StandardCharsets.UTF_8));
    return this;
  }
}
