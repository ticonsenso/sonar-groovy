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
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.ListExpression;
import org.codehaus.groovy.ast.expr.MapEntryExpression;
import org.codehaus.groovy.ast.expr.MapExpression;
import org.codehaus.groovy.ast.expr.UnaryMinusExpression;
import org.codehaus.groovy.ast.stmt.CaseStatement;
import org.codehaus.groovy.ast.stmt.SwitchStatement;
import org.codenarc.rule.AbstractAstVisitor;

/**
 * A table of fixed values written in a script: a map or a list whose entries are all constants, or
 * a switch over constants. Changing one value means changing and deploying the script again.
 */
public class HardCodedCatalogRule extends IflowScriptRule {

  public static final String NAME = "HardCodedCatalog";
  public static final int DEFAULT_MINIMUM_ENTRIES = 5;

  private int minimumEntries = DEFAULT_MINIMUM_ENTRIES;

  public HardCodedCatalogRule() {
    super(NAME, 3, Visitor.class);
  }

  public int getMinimumEntries() {
    return minimumEntries;
  }

  public void setMinimumEntries(int minimumEntries) {
    this.minimumEntries = minimumEntries;
  }

  static boolean isConstant(Expression expression) {
    if (expression instanceof ConstantExpression) {
      return true;
    }
    if (expression instanceof UnaryMinusExpression minus) {
      return minus.getExpression() instanceof ConstantExpression;
    }
    if (expression instanceof ListExpression list) {
      return list.getExpressions().stream().allMatch(HardCodedCatalogRule::isConstant);
    }
    return expression instanceof MapExpression map && isConstantMap(map);
  }

  static boolean isConstantMap(MapExpression map) {
    for (MapEntryExpression entry : map.getMapEntryExpressions()) {
      if (!(entry.getKeyExpression() instanceof ConstantExpression)
          || !isConstant(entry.getValueExpression())) {
        return false;
      }
    }
    return true;
  }

  public static class Visitor extends AbstractAstVisitor {

    private int minimum() {
      return ((HardCodedCatalogRule) getRule()).getMinimumEntries();
    }

    @Override
    public void visitMapExpression(MapExpression expression) {
      int entries = expression.getMapEntryExpressions().size();
      if (entries >= minimum() && isConstantMap(expression)) {
        report(expression, "Mapa", entries);
      } else {
        super.visitMapExpression(expression);
      }
    }

    @Override
    public void visitListExpression(ListExpression expression) {
      List<Expression> elements = expression.getExpressions();
      if (elements.size() >= minimum() && isConstant(expression)) {
        report(expression, "Lista", elements.size());
      } else {
        super.visitListExpression(expression);
      }
    }

    @Override
    public void visitSwitch(SwitchStatement statement) {
      long constants =
          statement.getCaseStatements().stream()
              .map(CaseStatement::getExpression)
              .filter(HardCodedCatalogRule::isConstant)
              .count();
      if (constants >= minimum() && isFirstVisit(statement)) {
        addViolation(
            statement,
            "Switch con "
                + constants
                + " casos de valores fijos: es un catálogo escrito en el script. Si los valores"
                + " pueden cambiar, llévelos a un Value Mapping o a un parámetro externalizado.");
      }
      super.visitSwitch(statement);
    }

    private void report(Expression expression, String kind, int entries) {
      if (isFirstVisit(expression)) {
        addViolation(
            expression,
            kind
                + " con "
                + entries
                + " valores fijos: es un catálogo escrito en el script. Si los valores pueden"
                + " cambiar, llévelos a un Value Mapping o a un parámetro externalizado.");
      }
    }
  }
}
