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
import org.sonar.plugins.groovy.iflow.script.SourceComments.Kind;

/**
 * A script whose documentation does not say who wrote it or since when it exists, with the tags
 * that Groovydoc has for that.
 */
public class ScriptDocumentationTagsRule extends IflowScriptRule {

  public static final String NAME = "ScriptDocumentationTags";

  private static final String AUTHOR = "@author";
  private static final String SINCE = "@since";

  public ScriptDocumentationTagsRule() {
    super(NAME, 3);
  }

  @Override
  public void applyTo(SourceCode sourceCode, List<Violation> violations) {
    String text = sourceCode.getText();
    if (text.isBlank()) {
      return;
    }
    List<Comment> blocks =
        SourceComments.of(text).stream()
            .filter(comment -> comment.kind() == Kind.DOCUMENTATION)
            .toList();
    boolean author = blocks.stream().anyMatch(comment -> comment.text().contains(AUTHOR));
    boolean since = blocks.stream().anyMatch(comment -> comment.text().contains(SINCE));
    if (author && since) {
      return;
    }
    String missing = AUTHOR + " ni " + SINCE;
    if (author || since) {
      missing = author ? SINCE : AUTHOR;
    }
    violations.add(
        createViolation(
            blocks.isEmpty() ? 1 : blocks.get(0).line(),
            null,
            "La documentación del script no tiene "
                + missing
                + ". Agregue al inicio un bloque /** */ con el autor y la fecha."));
  }
}
