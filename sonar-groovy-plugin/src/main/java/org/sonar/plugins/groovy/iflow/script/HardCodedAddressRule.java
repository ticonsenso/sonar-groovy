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
import java.util.regex.Pattern;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.ConstructorCallExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MapEntryExpression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.Addresses;

/**
 * A script that names a system by its address (URL with a host, or IP address). The script is the
 * same in every environment, so the address is too.
 */
public class HardCodedAddressRule extends IflowScriptRule {

  public static final String NAME = "HardCodedAddress";

  /** Names of variables, map keys, methods and classes that hold or receive an XML namespace. */
  private static final Pattern NAMESPACE_NAME =
      Pattern.compile(
          "(?:[xX][mM][lL][nN][sS].*|[nN][sS]\\d*|ns[A-Z_].*|NS_.*|.*[nN]amespace.*|.*NAMESPACE.*"
              + "|.*Ns|.*_NS|QName)");

  private String ignoredHosts = Addresses.DEFAULT_IGNORED_HOSTS;

  public HardCodedAddressRule() {
    super(NAME, 2, Visitor.class);
  }

  public String getIgnoredHosts() {
    return ignoredHosts;
  }

  public void setIgnoredHosts(String ignoredHosts) {
    this.ignoredHosts = ignoredHosts;
  }

  static boolean isNamespaceName(String name) {
    return name != null && NAMESPACE_NAME.matcher(name).matches();
  }

  static String nameOf(Expression target) {
    if (target instanceof VariableExpression variable) {
      return variable.getName();
    }
    if (target instanceof PropertyExpression property) {
      return property.getPropertyAsString();
    }
    if (target instanceof ConstantExpression constant && constant.getValue() instanceof String) {
      return (String) constant.getValue();
    }
    return null;
  }

  public static class Visitor extends AbstractAstVisitor {

    private Set<String> ignored;

    @Override
    public void visitConstantExpression(ConstantExpression expression) {
      if (expression.getValue() instanceof String text && isFirstVisit(expression)) {
        if (ignored == null) {
          ignored = Addresses.hosts(((HardCodedAddressRule) getRule()).getIgnoredHosts());
        }
        String address = Addresses.find(text, ignored);
        if (address != null) {
          addViolation(
              expression,
              "La dirección "
                  + address
                  + " está escrita en el script y viaja igual a todos los ambientes. Recíbala de"
                  + " un parámetro externalizado del iFlow.");
        }
      }
      super.visitConstantExpression(expression);
    }

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if ("=".equals(expression.getOperation().getText())
          && isNamespaceName(nameOf(expression.getLeftExpression()))) {
        return;
      }
      super.visitBinaryExpression(expression);
    }

    @Override
    public void visitMapEntryExpression(MapEntryExpression expression) {
      if (!isNamespaceName(nameOf(expression.getKeyExpression()))) {
        super.visitMapEntryExpression(expression);
      }
    }

    @Override
    public void visitMethodCallExpression(MethodCallExpression call) {
      if (isNamespaceName(call.getMethodAsString())) {
        call.getObjectExpression().visit(this);
      } else {
        super.visitMethodCallExpression(call);
      }
    }

    @Override
    public void visitConstructorCallExpression(ConstructorCallExpression call) {
      if (!isNamespaceName(call.getType().getNameWithoutPackage())) {
        super.visitConstructorCallExpression(call);
      }
    }

    @Override
    public void visitField(FieldNode node) {
      if (!isNamespaceName(node.getName())) {
        super.visitField(node);
      }
    }
  }
}
