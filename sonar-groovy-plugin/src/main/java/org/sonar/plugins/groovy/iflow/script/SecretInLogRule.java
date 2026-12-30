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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.regex.Pattern;
import org.codehaus.groovy.ast.CodeVisitorSupport;
import org.codehaus.groovy.ast.expr.ArgumentListExpression;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codenarc.rule.AbstractAstVisitor;
import org.sonar.plugins.groovy.iflow.SecretNames;

/**
 * A script that writes a secret where it is kept and read: the log of the message, its attachments,
 * the log of the tenant or the console. What counts as a secret is a variable or a property whose
 * name says so, the header Authorization, and the headers of the message all together, since that
 * header may be among them. The name that an entry of the log is given is not looked at: it says
 * little of what the entry holds. The message never repeats a value.
 */
public class SecretInLogRule extends IflowScriptRule {

  public static final String NAME = "SecretInLog";

  private static final String AUTHORIZATION = "la cabecera Authorization";
  private static final String ALL_HEADERS =
      "todas las cabeceras del mensaje, entre las que puede venir Authorization";

  private static final Pattern LOGGER = Pattern.compile("(?i)log(ger)?");
  private static final Set<String> LOGGER_METHODS =
      Set.of("trace", "debug", "info", "warn", "error");
  private static final Set<String> MESSAGE_LOG_METHODS =
      Set.of("setStringProperty", "addCustomHeaderProperty");
  private static final Set<String> PRINT_METHODS = Set.of("println", "print", "printf");
  private static final Set<String> CONSOLES = Set.of("out", "err");

  /** Methods that read one entry of a map by its name. */
  private static final Set<String> READ_ONE =
      Set.of("get", "getAt", "getHeader", "getProperty", "getOrDefault");

  /** Methods that say something of a value without giving it. */
  private static final Set<String> NOT_THE_VALUE =
      Set.of("size", "length", "isEmpty", "isBlank", "keySet", "containsKey");

  private String credentialWords = SecretNames.DEFAULT_WORDS;

  public SecretInLogRule() {
    super(NAME, 2, Visitor.class);
  }

  public String getCredentialWords() {
    return credentialWords;
  }

  public void setCredentialWords(String credentialWords) {
    this.credentialWords = credentialWords;
  }

  /** Whether a call writes what it receives to a log, an attachment or the console. */
  static boolean writesToALog(MethodCallExpression call) {
    String method = call.getMethodAsString();
    if (method == null) {
      return false;
    }
    Expression receiver = call.getObjectExpression();
    if (PRINT_METHODS.contains(method)) {
      return call.isImplicitThis()
          || (receiver instanceof PropertyExpression console
              && CONSOLES.contains(console.getPropertyAsString()));
    }
    if (LOGGER_METHODS.contains(method)) {
      return receiver instanceof VariableExpression logger
          && LOGGER.matcher(logger.getName()).matches();
    }
    return MESSAGE_LOG_METHODS.contains(method)
        || method.startsWith(UnconditionalLogAttachmentRule.ATTACHMENT);
  }

  /** {@code message.getHeaders()} and {@code message.headers}: the headers all together. */
  static boolean isAllHeaders(Expression expression) {
    if (expression instanceof MethodCallExpression call) {
      return "getHeaders".equals(call.getMethodAsString())
          && call.getArguments() instanceof ArgumentListExpression arguments
          && arguments.getExpressions().isEmpty();
    }
    return expression instanceof PropertyExpression property
        && "headers".equals(property.getPropertyAsString());
  }

  private static boolean isNull(Expression expression) {
    return expression instanceof ConstantExpression constant && constant.isNullExpression();
  }

  /** Looks in what a call writes for something that is a secret, and keeps the first it finds. */
  private static final class Search extends CodeVisitorSupport {

    private final Pattern words;
    private final Set<String> headers;

    /** The maps that are read by the name of one entry: they are not written whole. */
    private final Set<Expression> readByName = Collections.newSetFromMap(new IdentityHashMap<>());

    private String found;

    Search(Pattern words, Set<String> headers) {
      this.words = words;
      this.headers = headers;
    }

    private void found(String what) {
      if (found == null) {
        found = what;
      }
    }

    /** The name of an entry: the header Authorization, or a name that says it is a secret. */
    private void name(Expression name) {
      if (AuthorizationHeaderInScriptRule.isHeaderName(name)) {
        found(AUTHORIZATION);
      } else if (name instanceof ConstantExpression constant
          && constant.getValue() instanceof String text
          && SecretNames.isSecret(text, words)) {
        found("«" + text + "»");
      }
    }

    @Override
    public void visitVariableExpression(VariableExpression expression) {
      if (SecretNames.isSecret(expression.getName(), words)) {
        found("«" + expression.getName() + "»");
      } else if (headers.contains(expression.getName()) && !readByName.contains(expression)) {
        found(ALL_HEADERS);
      }
    }

    @Override
    public void visitPropertyExpression(PropertyExpression expression) {
      if (isAllHeaders(expression)) {
        if (!readByName.contains(expression)) {
          found(ALL_HEADERS);
        }
        return;
      }
      name(expression.getProperty());
      readByName.add(expression.getObjectExpression());
      super.visitPropertyExpression(expression);
    }

    @Override
    public void visitMethodCallExpression(MethodCallExpression call) {
      String method = call.getMethodAsString();
      if (isAllHeaders(call)) {
        if (!readByName.contains(call)) {
          found(ALL_HEADERS);
        }
        return;
      }
      if (method == null || NOT_THE_VALUE.contains(method)) {
        return;
      }
      if (READ_ONE.contains(method)) {
        readByName.add(call.getObjectExpression());
        if (call.getArguments() instanceof ArgumentListExpression arguments
            && !arguments.getExpressions().isEmpty()) {
          name(arguments.getExpression(0));
        }
      }
      super.visitMethodCallExpression(call);
    }

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      String operation = expression.getOperation().getText();
      boolean againstNull =
          ("==".equals(operation) || "!=".equals(operation))
              && (isNull(expression.getLeftExpression())
                  || isNull(expression.getRightExpression()));
      if (againstNull) {
        return;
      }
      if ("[".equals(operation)) {
        readByName.add(expression.getLeftExpression());
        name(expression.getRightExpression());
      }
      super.visitBinaryExpression(expression);
    }
  }

  public static class Visitor extends AbstractAstVisitor {

    /** The variables that hold the headers of the message all together. */
    private final Set<String> headers = new HashSet<>();

    private Pattern words;

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if ("=".equals(expression.getOperation().getText())
          && expression.getLeftExpression() instanceof VariableExpression variable
          && isAllHeaders(expression.getRightExpression())) {
        headers.add(variable.getName());
      }
      super.visitBinaryExpression(expression);
    }

    @Override
    public void visitMethodCallExpression(MethodCallExpression call) {
      if (writesToALog(call) && isFirstVisit(call)) {
        if (words == null) {
          words = SecretNames.words(((SecretInLogRule) getRule()).getCredentialWords());
        }
        Search search = new Search(words, headers);
        call.getArguments().visit(search);
        if (search.found != null) {
          addViolation(
              call,
              "El script registra "
                  + search.found
                  + ". Lo que se registra queda a la vista de quien consulta el monitor o los"
                  + " logs: registre solo lo que no es secreto.");
        }
      }
      super.visitMethodCallExpression(call);
    }
  }
}
