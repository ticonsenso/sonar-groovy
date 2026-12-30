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
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.CodeVisitorSupport;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.Parameter;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ClosureExpression;
import org.codehaus.groovy.ast.expr.DeclarationExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.TupleExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codehaus.groovy.ast.stmt.CatchStatement;
import org.codehaus.groovy.ast.stmt.ForStatement;
import org.codenarc.rule.AbstractAstVisitor;

/**
 * A variable of a script that is assigned without being declared. It is not local: it goes to the
 * binding of the script, which outlives the call.
 *
 * <p>The rule NoScriptBindings of CodeNarc reports every assignment to a variable, also the ones to
 * a variable that the method declares. This one reports only the names that the method neither
 * declares nor receives.
 */
public class ScriptBindingVariableRule extends IflowScriptRule {

  public static final String NAME = "ScriptBindingVariable";

  /**
   * Methods of Groovy that run their closure without giving it another object to resolve names
   * against, so that a name the closure does not know is a name of the script.
   */
  private static final Set<String> ITERATIONS =
      Set.of(
          "each",
          "eachWithIndex",
          "eachLine",
          "reverseEach",
          "collect",
          "collectEntries",
          "collectMany",
          "find",
          "findAll",
          "findResult",
          "findResults",
          "findIndexOf",
          "any",
          "every",
          "times",
          "upto",
          "downto",
          "step",
          "inject",
          "sort",
          "groupBy",
          "sum",
          "count",
          "max",
          "min",
          "unique",
          "forEach",
          "removeAll",
          "retainAll");

  public ScriptBindingVariableRule() {
    super(NAME, 2, Visitor.class);
  }

  public static class Visitor extends AbstractAstVisitor {

    private final Set<String> fields = new HashSet<>();
    private final Set<ClosureExpression> closuresOfTheScript =
        Collections.newSetFromMap(new IdentityHashMap<>());
    private Set<String> declared = new HashSet<>();
    private int otherClosures;

    @Override
    protected void visitClassEx(ClassNode node) {
      fields.clear();
      declared = new HashSet<>();
      node.getFields().forEach(field -> fields.add(field.getName()));
      node.getProperties().forEach(property -> fields.add(property.getName()));
      // A declaration with @Field is still inside the body of the script when CodeNarc reads it
      for (MethodNode method : node.getMethods()) {
        if (method.getCode() != null) {
          method.getCode().visit(new Declarations(fields, true));
        }
      }
      super.visitClassEx(node);
    }

    @Override
    protected void visitMethodEx(MethodNode node) {
      declared = new HashSet<>();
      if (node.getParameters() != null) {
        for (Parameter parameter : node.getParameters()) {
          declared.add(parameter.getName());
        }
      }
      if (node.getCode() != null) {
        node.getCode().visit(new Declarations(declared, false));
      }
      super.visitMethodEx(node);
    }

    @Override
    public void visitMethodCallExpression(MethodCallExpression call) {
      // A method called by a name that is built while running has no name here
      String method = call.getMethodAsString();
      if (method != null
          && ITERATIONS.contains(method)
          && call.getArguments() instanceof TupleExpression arguments) {
        for (Expression argument : arguments.getExpressions()) {
          if (argument instanceof ClosureExpression closure) {
            closuresOfTheScript.add(closure);
          }
        }
      }
      super.visitMethodCallExpression(call);
    }

    /**
     * Inside any other closure the name may belong to the object the closure is given, as in {@code
     * pedido.with { estado = 'N' }}: nothing is reported there.
     */
    @Override
    public void visitClosureExpression(ClosureExpression closure) {
      boolean other = !closuresOfTheScript.contains(closure);
      if (other) {
        otherClosures++;
      }
      super.visitClosureExpression(closure);
      if (other) {
        otherClosures--;
      }
    }

    @Override
    public void visitBinaryExpression(BinaryExpression expression) {
      if (assignsToTheBinding(expression) && isFirstVisit(expression)) {
        addViolation(
            expression,
            "La variable "
                + ((VariableExpression) expression.getLeftExpression()).getName()
                + " se asigna sin declararla: queda como variable de binding del script,"
                + " compartida entre ejecuciones.");
      }
      super.visitBinaryExpression(expression);
    }

    private boolean assignsToTheBinding(BinaryExpression expression) {
      ClassNode current = getCurrentClassNode();
      return current != null
          && current.isScript()
          && otherClosures == 0
          && !(expression instanceof DeclarationExpression)
          && "=".equals(expression.getOperation().getText())
          && expression.getLeftExpression() instanceof VariableExpression variable
          && !declared.contains(variable.getName())
          && !fields.contains(variable.getName());
    }
  }

  /**
   * Collects the names that a piece of code declares: variables, parameters of closures, and the
   * variables of the loops and of the catch blocks. With onlyFields, just the declarations that
   * carry the annotation Field, which become fields of the script.
   */
  private static final class Declarations extends CodeVisitorSupport {

    private final Set<String> names;
    private final boolean onlyFields;

    Declarations(Set<String> names, boolean onlyFields) {
      this.names = names;
      this.onlyFields = onlyFields;
    }

    @Override
    public void visitDeclarationExpression(DeclarationExpression declaration) {
      if (!onlyFields || isField(declaration)) {
        add(declaration.getLeftExpression());
      }
      super.visitDeclarationExpression(declaration);
    }

    private static boolean isField(DeclarationExpression declaration) {
      return declaration.getAnnotations().stream()
          .anyMatch(
              annotation -> "Field".equals(annotation.getClassNode().getNameWithoutPackage()));
    }

    private void add(Expression declared) {
      if (declared instanceof VariableExpression variable) {
        names.add(variable.getName());
      } else if (declared instanceof TupleExpression tuple) {
        tuple.getExpressions().forEach(this::add);
      }
    }

    @Override
    public void visitForLoop(ForStatement loop) {
      if (!onlyFields && loop.getVariable() != null) {
        names.add(loop.getVariable().getName());
      }
      super.visitForLoop(loop);
    }

    @Override
    public void visitCatchStatement(CatchStatement statement) {
      if (!onlyFields && statement.getVariable() != null) {
        names.add(statement.getVariable().getName());
      }
      super.visitCatchStatement(statement);
    }

    @Override
    public void visitClosureExpression(ClosureExpression closure) {
      if (!onlyFields) {
        names.add("it");
        if (closure.getParameters() != null) {
          for (Parameter parameter : closure.getParameters()) {
            names.add(parameter.getName());
          }
        }
      }
      super.visitClosureExpression(closure);
    }
  }
}
