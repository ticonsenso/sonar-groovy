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

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.GStringExpression;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.SqlText;

/**
 * A SQL statement built by putting data into its text, with {@code +} or inside a GString. What is
 * reported is the data that stands where a value goes; the name of a table is not a value.
 */
public class DynamicSqlRule extends IflowScriptRule {

  public static final String NAME = "DynamicSql";

  public DynamicSqlRule() {
    super(NAME, 2, Visitor.class);
  }

  /**
   * How many computed parts of the text stand where a value of a statement goes; none when the text
   * is not SQL. A piece of a statement, as a condition, counts as SQL only in a script that has a
   * whole statement somewhere.
   */
  static int values(Concatenation text, boolean scriptHasStatements) {
    boolean sql =
        SqlText.isStatement(text.text(SqlText.DATA))
            || (scriptHasStatements
                && text.parts().stream()
                    .anyMatch(part -> part.isWritten() && SqlText.isFragment(part.text())));
    if (!sql) {
      return 0;
    }
    int values = 0;
    for (int index = 0; index < text.parts().size(); index++) {
      if (!text.parts().get(index).isWritten() && SqlText.endsWhereAValueGoes(text.before(index))) {
        values++;
      }
    }
    return values;
  }

  public static class Visitor extends AbstractAstVisitor {

    private final Set<Expression> checked = Collections.newSetFromMap(new IdentityHashMap<>());
    private Boolean scriptHasStatements;

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if (Concatenation.isJoin(expression)) {
        check(expression);
      }
      super.visitBinaryExpression(expression);
    }

    @Override
    public void visitGStringExpression(GStringExpression expression) {
      check(expression);
      super.visitGStringExpression(expression);
    }

    private void check(Expression expression) {
      if (checked.contains(expression) || !isFirstVisit(expression)) {
        return;
      }
      Concatenation text = Concatenation.of(expression);
      checked.addAll(text.expressions());
      int values = text.hasComputedParts() ? values(text, scriptHasStatements()) : 0;
      if (values > 0) {
        addViolation(
            expression,
            "La sentencia SQL se arma con "
                + values
                + (values == 1 ? " dato pegado" : " datos pegados")
                + " en su texto. Compruebe que cada dato se valida antes de llegar aquí;"
                + " duplicar la comilla no protege un valor que va sin comillas.");
      }
    }

    private boolean scriptHasStatements() {
      if (scriptHasStatements == null) {
        scriptHasStatements = SqlText.isStatement(getSourceCode().getText());
      }
      return scriptHasStatements;
    }
  }
}
