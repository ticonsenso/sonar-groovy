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
import org.codehaus.groovy.ast.MethodNode;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.script.SourceComments.Comment;

/**
 * A long method with no comment before it. A short one may explain itself; a long one has to say
 * what it does and why.
 */
public class UndocumentedMethodRule extends IflowScriptRule {

  public static final String NAME = "UndocumentedMethod";
  public static final int DEFAULT_MAXIMUM_LINES = 30;

  private int maximumLines = DEFAULT_MAXIMUM_LINES;

  public UndocumentedMethodRule() {
    super(NAME, 3, Visitor.class);
  }

  public int getMaximumLines() {
    return maximumLines;
  }

  public void setMaximumLines(int maximumLines) {
    this.maximumLines = maximumLines;
  }

  public static class Visitor extends AbstractAstVisitor {

    private List<Comment> comments;

    @Override
    protected void visitMethodEx(MethodNode node) {
      // The body of the script is a method too, and so is what the compiler adds: none has a line
      if (node.isScriptBody() || node.isSynthetic() || node.getLineNumber() < 1) {
        return;
      }
      int lines = node.getLastLineNumber() - node.getLineNumber() + 1;
      int maximum = ((UndocumentedMethodRule) getRule()).getMaximumLines();
      if (lines > maximum && !isDocumented(node) && isFirstVisit(node)) {
        addViolation(
            node,
            "El método "
                + node.getName()
                + " tiene "
                + lines
                + " líneas y ningún comentario antes. Documente con un bloque /** */ qué hace y"
                + " por qué.");
      }
    }

    private boolean isDocumented(MethodNode node) {
      if (comments == null) {
        comments = SourceComments.of(getSourceCode().getText());
      }
      return SourceComments.endsBefore(comments, getSourceCode().getLines(), node.getLineNumber());
    }
  }
}
