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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.BooleanExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codehaus.groovy.ast.stmt.BlockStatement;
import org.codehaus.groovy.ast.stmt.CatchStatement;
import org.codehaus.groovy.ast.stmt.IfStatement;
import org.codehaus.groovy.ast.stmt.ReturnStatement;
import org.codehaus.groovy.ast.stmt.Statement;
import org.codehaus.groovy.ast.stmt.SwitchStatement;
import org.codehaus.groovy.ast.stmt.ThrowStatement;
import org.codenarc.rule.AbstractAstVisitor;

/**
 * A script that attaches data to the log of every message it processes. An attachment is fine when
 * something decides it: a condition, a failure that is caught, or the method that holds it being
 * called under a condition. Asking whether the log exists decides nothing.
 */
public class UnconditionalLogAttachmentRule extends IflowScriptRule {

  public static final String NAME = "UnconditionalLogAttachment";

  /** How the methods that attach data to the log of a message start. */
  static final String ATTACHMENT = "addAttachmentAs";

  public UnconditionalLogAttachmentRule() {
    super(NAME, 3, Visitor.class);
  }

  static boolean attaches(MethodCallExpression call) {
    String method = call.getMethodAsString();
    return method != null && method.startsWith(ATTACHMENT);
  }

  /** Whether a condition only asks if a variable has a value: by itself, or against null. */
  static boolean asksOnlyIfExists(Expression condition, String variable) {
    if (condition instanceof BooleanExpression truth) {
      return asksOnlyIfExists(truth.getExpression(), variable);
    }
    if (condition instanceof VariableExpression tested) {
      return tested.getName().equals(variable);
    }
    if (condition instanceof BinaryExpression binary) {
      Expression left = binary.getLeftExpression();
      Expression right = binary.getRightExpression();
      return switch (binary.getOperation().getText()) {
        case "&&" -> asksOnlyIfExists(left, variable) && asksOnlyIfExists(right, variable);
        case "==", "!=" ->
            (isNull(left) && asksOnlyIfExists(right, variable))
                || (isNull(right) && asksOnlyIfExists(left, variable));
        default -> false;
      };
    }
    return false;
  }

  private static boolean isNull(Expression expression) {
    return expression instanceof ConstantExpression constant && constant.isNullExpression();
  }

  /** Whether a statement leaves its method: what comes after it runs only when it did not. */
  static boolean leaves(Statement statement) {
    if (statement instanceof BlockStatement block) {
      List<Statement> statements = block.getStatements();
      return !statements.isEmpty() && leaves(statements.get(statements.size() - 1));
    }
    return statement instanceof ReturnStatement || statement instanceof ThrowStatement;
  }

  public static class Visitor extends AbstractAstVisitor {

    /** An attachment that nothing decides where it is, and the method that holds it. */
    private record Attachment(MethodCallExpression call, String method) {}

    private final Deque<Expression> conditions = new ArrayDeque<>();
    private final List<Attachment> attachments = new ArrayList<>();

    /** For each method of the script, whether each of its calls is under a condition. */
    private final Map<String, List<Boolean>> calls = new HashMap<>();

    private int branches;
    private String method;

    @Override
    protected void visitMethodEx(MethodNode node) {
      method = node.getName();
    }

    @Override
    protected void visitClassComplete(ClassNode node) {
      for (Attachment attachment : attachments) {
        List<Boolean> callers = calls.getOrDefault(attachment.method(), List.of());
        if (callers.isEmpty() || callers.contains(Boolean.FALSE)) {
          addViolation(
              attachment.call(),
              "El script adjunta datos al registro de cada mensaje que procesa. Adjunte solo"
                  + " cuando el mensaje falla o cuando un parámetro externalizado lo pide.");
        }
      }
      attachments.clear();
      calls.clear();
    }

    @Override
    public void visitIfElse(IfStatement statement) {
      conditions.push(statement.getBooleanExpression());
      super.visitIfElse(statement);
      conditions.pop();
    }

    @Override
    public void visitCatchStatement(CatchStatement statement) {
      branches++;
      super.visitCatchStatement(statement);
      branches--;
    }

    @Override
    public void visitSwitch(SwitchStatement statement) {
      branches++;
      super.visitSwitch(statement);
      branches--;
    }

    /** What follows an {@code if} that leaves the method runs under its condition too. */
    @Override
    public void visitBlockStatement(BlockStatement block) {
      int guards = 0;
      for (Statement statement : block.getStatements()) {
        statement.visit(this);
        if (statement instanceof IfStatement branch
            && (leaves(branch.getIfBlock()) || leaves(branch.getElseBlock()))) {
          conditions.push(branch.getBooleanExpression());
          guards++;
        }
      }
      while (guards > 0) {
        conditions.pop();
        guards--;
      }
    }

    @Override
    public void visitMethodCallExpression(MethodCallExpression call) {
      if (isFirstVisit(call)) {
        String name = call.getMethodAsString();
        if (attaches(call)) {
          if (!isDecided(receiver(call))) {
            attachments.add(new Attachment(call, method));
          }
        } else if (call.isImplicitThis() && name != null) {
          calls.computeIfAbsent(name, key -> new ArrayList<>()).add(isDecided(null));
        }
      }
      super.visitMethodCallExpression(call);
    }

    private static String receiver(MethodCallExpression call) {
      return call.getObjectExpression() instanceof VariableExpression variable
          ? variable.getName()
          : null;
    }

    /** Whether something decides if this place runs, besides the log of the message existing. */
    private boolean isDecided(String log) {
      return branches > 0
          || conditions.stream().anyMatch(condition -> !asksOnlyIfExists(condition, log));
    }
  }
}
