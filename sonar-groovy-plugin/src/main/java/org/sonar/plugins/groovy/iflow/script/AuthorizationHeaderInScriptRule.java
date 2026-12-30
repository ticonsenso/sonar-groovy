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

import java.util.Set;
import org.codehaus.groovy.ast.ASTNode;
import org.codehaus.groovy.ast.expr.ArgumentListExpression;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MapEntryExpression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codenarc.rule.AbstractAstVisitor;

/**
 * A script that writes the Authorization header itself. The credential then goes through the script
 * and the message, where the trace can show it.
 */
public class AuthorizationHeaderInScriptRule extends IflowScriptRule {

  public static final String NAME = "AuthorizationHeaderInScript";

  private static final String HEADER = "Authorization";

  private static final Set<String> METHODS =
      Set.of("setHeader", "addHeader", "put", "setRequestProperty", "addRequestProperty");

  public AuthorizationHeaderInScriptRule() {
    super(NAME, 2, Visitor.class);
  }

  static boolean isHeaderName(Expression expression) {
    return expression instanceof ConstantExpression constant
        && constant.getValue() instanceof String name
        && HEADER.equalsIgnoreCase(name.trim());
  }

  /** {@code message.setHeader('Authorization', value)} and the like. */
  static boolean setsHeader(MethodCallExpression call) {
    // A method called by a name that is built while running has no name here
    String method = call.getMethodAsString();
    return method != null
        && METHODS.contains(method)
        && call.getArguments() instanceof ArgumentListExpression arguments
        && arguments.getExpressions().size() >= 2
        && isHeaderName(arguments.getExpression(0));
  }

  /** {@code headers.Authorization = value} and {@code headers['Authorization'] = value}. */
  static boolean assignsHeader(BinaryExpression expression) {
    if (!"=".equals(expression.getOperation().getText())) {
      return false;
    }
    Expression target = expression.getLeftExpression();
    if (target instanceof PropertyExpression property) {
      return isHeaderName(property.getProperty());
    }
    return target instanceof BinaryExpression index
        && "[".equals(index.getOperation().getText())
        && isHeaderName(index.getRightExpression());
  }

  public static class Visitor extends AbstractAstVisitor {

    @Override
    public void visitMethodCallExpression(MethodCallExpression call) {
      if (setsHeader(call)) {
        report(call);
      }
      super.visitMethodCallExpression(call);
    }

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if (assignsHeader(expression)) {
        report(expression);
      }
      super.visitBinaryExpression(expression);
    }

    @Override
    public void visitMapEntryExpression(MapEntryExpression expression) {
      if (isHeaderName(expression.getKeyExpression())) {
        report(expression);
      }
      super.visitMapEntryExpression(expression);
    }

    private void report(ASTNode node) {
      if (isFirstVisit(node)) {
        addViolation(
            node,
            "El script escribe la cabecera Authorization. La autenticación la pone el adaptador"
                + " con una credencial del tenant, no un script.");
      }
    }
  }
}
