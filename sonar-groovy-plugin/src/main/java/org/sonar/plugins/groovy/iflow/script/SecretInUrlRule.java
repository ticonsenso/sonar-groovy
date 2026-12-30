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
import java.util.regex.Pattern;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.GStringExpression;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.AddressSecrets;
import org.sonar.plugins.groovy.iflow.SecretNames;
import org.sonar.plugins.groovy.iflow.SqlText;

/**
 * A script that sends a secret inside an address: as a parameter of its query, or as the user and
 * the password before its host. It does not matter where the value comes from: what is reported is
 * the place where it travels.
 */
public class SecretInUrlRule extends IflowScriptRule {

  public static final String NAME = "SecretInUrl";

  private String credentialWords = SecretNames.DEFAULT_WORDS;

  public SecretInUrlRule() {
    super(NAME, 2, Visitor.class);
  }

  public String getCredentialWords() {
    return credentialWords;
  }

  public void setCredentialWords(String credentialWords) {
    this.credentialWords = credentialWords;
  }

  public static class Visitor extends AbstractAstVisitor {

    private final Set<Expression> checked = Collections.newSetFromMap(new IdentityHashMap<>());
    private Pattern words;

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

    @Override
    public void visitConstantExpression(ConstantExpression expression) {
      if (expression.getValue() instanceof String) {
        check(expression);
      }
      super.visitConstantExpression(expression);
    }

    private void check(Expression expression) {
      if (checked.contains(expression) || !isFirstVisit(expression)) {
        return;
      }
      Concatenation built = Concatenation.of(expression);
      checked.addAll(built.expressions());
      if (words == null) {
        words = SecretNames.words(((SecretInUrlRule) getRule()).getCredentialWords());
      }
      String text = built.text(SqlText.DATA);
      String parameter = AddressSecrets.parameter(text, words, false);
      if (parameter != null) {
        addViolation(
            expression,
            "El script pasa el secreto "
                + parameter
                + " como parámetro de la dirección, donde queda en registros y trazas. Envíelo"
                + " en una cabecera o deje la autenticación al adaptador.");
      } else if (AddressSecrets.hasPassword(text)) {
        addViolation(
            expression,
            "El script pone un usuario y una contraseña dentro de la dirección. Deje la"
                + " autenticación al adaptador, con una credencial del tenant.");
      }
    }
  }
}
