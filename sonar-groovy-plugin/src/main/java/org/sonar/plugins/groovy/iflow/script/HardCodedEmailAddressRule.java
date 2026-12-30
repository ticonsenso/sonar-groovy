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

import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.EmailAddresses;

/** The address of a mailbox written in a script. The message never repeats the address. */
public class HardCodedEmailAddressRule extends IflowScriptRule {

  public static final String NAME = "HardCodedEmailAddress";

  public HardCodedEmailAddressRule() {
    super(NAME, 2, Visitor.class);
  }

  public static class Visitor extends AbstractAstVisitor {

    @Override
    public void visitConstantExpression(ConstantExpression expression) {
      if (expression.getValue() instanceof String text
          && EmailAddresses.isIn(text)
          && isFirstVisit(expression)) {
        addViolation(
            expression,
            "El script trae escrita una dirección de correo, que llega igual a todos los"
                + " ambientes. Recíbala de un parámetro externalizado del iFlow.");
      }
      super.visitConstantExpression(expression);
    }
  }
}
