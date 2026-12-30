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
import org.codenarc.rule.Violation;
import org.codenarc.source.SourceCode;
import org.sonar.plugins.groovy.iflow.script.SourceComments.Comment;

/**
 * A script with no comment of its own. The comment that the editor of the platform puts in every
 * new script, with the links to its documentation, explains nothing of the script and does not
 * count.
 */
public class ScriptWithoutCommentsRule extends IflowScriptRule {

  public static final String NAME = "ScriptWithoutComments";

  /** How the comments of the template of a new script start. */
  private static final List<String> TEMPLATE =
      List.of("Refer the link below", "The integration developer needs to");

  public ScriptWithoutCommentsRule() {
    super(NAME, 3);
  }

  static boolean isOwn(Comment comment) {
    return comment.hasWords() && TEMPLATE.stream().noneMatch(comment.text()::contains);
  }

  @Override
  public void applyTo(SourceCode sourceCode, List<Violation> violations) {
    String text = sourceCode.getText();
    if (!text.isBlank()
        && SourceComments.of(text).stream().noneMatch(ScriptWithoutCommentsRule::isOwn)) {
      violations.add(
          createViolation(
              1,
              null,
              "El script no tiene ningún comentario propio. Explique al inicio qué hace y, en"
                  + " cada paso que no sea evidente, por qué lo hace."));
    }
  }
}
