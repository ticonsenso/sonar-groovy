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

import java.util.regex.Pattern;
import org.codehaus.groovy.ast.ASTNode;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MapEntryExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.SecretNames;

/**
 * A secret written in a script: a variable, field, property or map entry whose name says it holds a
 * password, secret or token, and that receives a text written in the code. The message never
 * repeats the value.
 */
public class HardCodedCredentialRule extends IflowScriptRule {

  public static final String NAME = "HardCodedCredential";

  private String credentialWords = SecretNames.DEFAULT_WORDS;

  public HardCodedCredentialRule() {
    super(NAME, 1, Visitor.class);
  }

  public String getCredentialWords() {
    return credentialWords;
  }

  public void setCredentialWords(String credentialWords) {
    this.credentialWords = credentialWords;
  }

  static boolean isWrittenValue(Expression expression) {
    return expression instanceof ConstantExpression constant
        && constant.getValue() instanceof String text
        && SecretNames.isWritten(text);
  }

  public static class Visitor extends AbstractAstVisitor {

    private Pattern words;

    private Pattern words() {
      if (words == null) {
        words = SecretNames.words(((HardCodedCredentialRule) getRule()).getCredentialWords());
      }
      return words;
    }

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if ("=".equals(expression.getOperation().getText()) && isFirstVisit(expression)) {
        check(expression, nameOf(expression.getLeftExpression()), expression.getRightExpression());
      }
      super.visitBinaryExpression(expression);
    }

    @Override
    public void visitMapEntryExpression(MapEntryExpression expression) {
      if (expression.getKeyExpression() instanceof ConstantExpression key
          && key.getValue() instanceof String name
          && isFirstVisit(expression)) {
        check(expression, name, expression.getValueExpression());
      }
      super.visitMapEntryExpression(expression);
    }

    @Override
    public void visitField(FieldNode node) {
      if (node.getInitialExpression() != null && isFirstVisit(node)) {
        check(node, node.getName(), node.getInitialExpression());
      }
      super.visitField(node);
    }

    private static String nameOf(Expression target) {
      if (target instanceof VariableExpression variable) {
        return variable.getName();
      }
      if (target instanceof PropertyExpression property) {
        return property.getPropertyAsString();
      }
      return null;
    }

    private void check(ASTNode node, String name, Expression value) {
      if (SecretNames.isSecret(name, words()) && isWrittenValue(value)) {
        addViolation(
            node,
            "«"
                + name
                + "» recibe un valor escrito en el script. Un secreto no se escribe en el código:"
                + " se guarda como credencial del tenant y el iFlow la usa por su alias.");
      }
    }
  }
}
