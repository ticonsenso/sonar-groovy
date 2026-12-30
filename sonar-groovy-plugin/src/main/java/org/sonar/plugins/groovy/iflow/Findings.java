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

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.rule.ActiveRule;
import org.sonar.api.batch.sensor.SensorContext;
import org.sonar.api.batch.sensor.issue.NewIssue;
import org.sonar.api.batch.sensor.issue.NewIssueLocation;
import org.sonar.api.rule.RuleKey;
import org.sonar.plugins.groovy.iflow.DesignModel.Node;

/**
 * Where the checks of one design leave what they find. A rule that is not active finds nothing, and
 * the parameters are the ones of the active rule.
 */
final class Findings {

  private static final Logger LOG = LoggerFactory.getLogger(Findings.class);

  private final SensorContext context;
  private final InputFile design;
  private final Map<String, Pattern> patterns = new HashMap<>();
  private int count;

  Findings(SensorContext context, InputFile design) {
    this.context = context;
    this.design = design;
  }

  int count() {
    return count;
  }

  boolean isActive(String rule) {
    return find(rule) != null;
  }

  /** The value of a parameter of the rule, or the default one when it was not changed. */
  String parameter(String rule, String name, String defaultValue) {
    ActiveRule active = find(rule);
    String value = active == null ? null : active.param(name);
    return value == null ? defaultValue : value;
  }

  /** A parameter that is a regular expression; the default one when the value is not valid. */
  Pattern pattern(String rule, String name, String defaultValue) {
    return patterns.computeIfAbsent(rule + ' ' + name, key -> compile(rule, name, defaultValue));
  }

  private Pattern compile(String rule, String name, String defaultValue) {
    String expression = parameter(rule, name, defaultValue);
    try {
      return Pattern.compile(expression);
    } catch (PatternSyntaxException e) {
      LOG.warn(
          "The parameter {} of the rule {} is not a regular expression; its default value is used",
          name,
          rule);
      return Pattern.compile(defaultValue);
    }
  }

  /** A parameter that is a number; the default one when the value is not valid. */
  int number(String rule, String name, int defaultValue) {
    try {
      return Integer.parseInt(parameter(rule, name, String.valueOf(defaultValue)).trim());
    } catch (NumberFormatException e) {
      LOG.warn(
          "The parameter {} of the rule {} is not a number; its default value is used", name, rule);
      return defaultValue;
    }
  }

  /** Something found in an element of the design, said with the name of that element. */
  void add(String rule, Node node, int line, String message) {
    String owner = node.name().isEmpty() ? "El diseño" : "«" + node.name() + "»";
    add(rule, line, owner + ": " + message);
  }

  /** Something found in the flow as a whole when the line is 0, or in a line of its design. */
  void add(String rule, int line, String message) {
    ActiveRule active = find(rule);
    if (active == null) {
      return;
    }
    NewIssue issue = context.newIssue().forRule(active.ruleKey());
    NewIssueLocation location = issue.newLocation().on(design).message(message);
    if (line >= 1 && line <= design.lines()) {
      location.at(design.selectLine(line));
    }
    issue.at(location).save();
    count++;
  }

  private ActiveRule find(String rule) {
    return context.activeRules().find(RuleKey.of(IflowRulesDefinition.REPOSITORY_KEY, rule));
  }
}
