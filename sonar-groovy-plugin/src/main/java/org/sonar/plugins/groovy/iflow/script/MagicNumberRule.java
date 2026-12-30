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

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.codehaus.groovy.ast.AnnotatedNode;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.Parameter;
import org.codehaus.groovy.ast.PropertyNode;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.DeclarationExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.ListExpression;
import org.codehaus.groovy.ast.expr.MapEntryExpression;
import org.codehaus.groovy.ast.expr.MapExpression;
import org.codehaus.groovy.ast.expr.UnaryMinusExpression;
import org.codenarc.rule.AbstractAstVisitor;

/**
 * A number written in the middle of the code, with no name that says what it is. A number that is
 * the value of a variable, a field, a parameter or a map entry already has that name.
 */
public class MagicNumberRule extends IflowScriptRule {

  public static final String NAME = "MagicNumber";
  public static final String DEFAULT_IGNORED_NUMBERS = "-1,0,1,2";

  private String ignoredNumbers = DEFAULT_IGNORED_NUMBERS;

  public MagicNumberRule() {
    super(NAME, 3, Visitor.class);
  }

  public String getIgnoredNumbers() {
    return ignoredNumbers;
  }

  public void setIgnoredNumbers(String ignoredNumbers) {
    this.ignoredNumbers = ignoredNumbers;
  }

  static List<BigDecimal> numbers(String list) {
    return Arrays.stream(list.split(","))
        .map(String::trim)
        .filter(number -> !number.isEmpty())
        .map(BigDecimal::new)
        .toList();
  }

  public static class Visitor extends AbstractAstVisitor {

    private List<BigDecimal> ignored;

    @Override
    public void visitDeclarationExpression(DeclarationExpression expression) {
      if (!HardCodedCatalogRule.isConstant(expression.getRightExpression())) {
        super.visitDeclarationExpression(expression);
      }
    }

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if ("=".equals(expression.getOperation().getText())
          && HardCodedCatalogRule.isConstant(expression.getRightExpression())) {
        expression.getLeftExpression().visit(this);
      } else {
        super.visitBinaryExpression(expression);
      }
    }

    @Override
    public void visitField(FieldNode node) {
      Expression value = node.getInitialExpression();
      if (value != null && !HardCodedCatalogRule.isConstant(value)) {
        super.visitField(node);
      }
    }

    @Override
    public void visitProperty(PropertyNode node) {
      Expression value = node.getInitialExpression();
      if (value != null && !HardCodedCatalogRule.isConstant(value)) {
        super.visitProperty(node);
      }
    }

    /** CodeNarc visits the default values of the parameters after this. */
    @Override
    protected void visitMethodEx(MethodNode node) {
      for (Parameter parameter : node.getParameters()) {
        if (parameter.hasInitialExpression()
            && HardCodedCatalogRule.isConstant(parameter.getInitialExpression())) {
          named(parameter.getInitialExpression());
        }
      }
      super.visitMethodEx(node);
    }

    /** Marks the numbers of a constant value as seen, so that they are not reported. */
    private void named(Expression value) {
      if (value instanceof UnaryMinusExpression minus) {
        named(minus.getExpression());
      } else if (value instanceof ListExpression list) {
        list.getExpressions().forEach(this::named);
      } else if (value instanceof MapExpression map) {
        map.getMapEntryExpressions().forEach(entry -> named(entry.getValueExpression()));
      } else {
        isFirstVisit(value);
      }
    }

    @Override
    public void visitMapEntryExpression(MapEntryExpression expression) {
      // The number of an entry has the name of its key
      if (!HardCodedCatalogRule.isConstant(expression.getValueExpression())) {
        super.visitMapEntryExpression(expression);
      }
    }

    @Override
    public void visitAnnotations(AnnotatedNode node) {
      // The numbers of an annotation are its configuration
    }

    @Override
    public void visitUnaryMinusExpression(UnaryMinusExpression expression) {
      if (expression.getExpression() instanceof ConstantExpression constant
          && constant.getValue() instanceof Number number) {
        if (isFirstVisit(constant)) {
          check(expression, new BigDecimal(number.toString()).negate());
        }
      } else {
        super.visitUnaryMinusExpression(expression);
      }
    }

    @Override
    public void visitConstantExpression(ConstantExpression expression) {
      if (expression.getValue() instanceof Number number && isFirstVisit(expression)) {
        check(expression, new BigDecimal(number.toString()));
      }
      super.visitConstantExpression(expression);
    }

    private void check(Expression expression, BigDecimal number) {
      if (ignored == null) {
        ignored = numbers(((MagicNumberRule) getRule()).getIgnoredNumbers());
      }
      if (ignored.stream().noneMatch(accepted -> accepted.compareTo(number) == 0)) {
        addViolation(
            expression,
            "El número "
                + number.toPlainString()
                + " está escrito sin nombre. Declárelo como una constante con nombre o, si puede"
                + " cambiar, recíbalo de un parámetro externalizado.");
      }
    }
  }
}
