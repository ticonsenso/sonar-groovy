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
package org.sonar.plugins.groovy.iflow.script;

import java.util.List;
import org.codenarc.rule.Rule;
import org.codenarc.rule.Violation;
import org.codenarc.source.SourceString;

/** Applies a rule to a script written in a test, the way CodeNarc does. */
final class ScriptRules {

  private ScriptRules() {}

  static List<Violation> violations(Rule rule, String... script) throws Throwable {
    return rule.applyTo(new SourceString(String.join("\n", script)));
  }

  static List<Integer> lines(List<Violation> violations) {
    return violations.stream().map(Violation::getLineNumber).toList();
  }

  static List<String> messages(List<Violation> violations) {
    return violations.stream().map(Violation::getMessage).toList();
  }
}
