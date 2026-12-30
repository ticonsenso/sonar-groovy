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

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.codehaus.groovy.ast.expr.BinaryExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.GStringExpression;

/**
 * A text that a script builds by joining parts, with {@code +} or inside a GString. Each part is
 * either written in the code or computed while the script runs.
 */
final class Concatenation {

  /** A part of the text; the text of a computed part is null. */
  record Part(String text) {
    boolean isWritten() {
      return text != null;
    }
  }

  private final List<Part> parts = new ArrayList<>();
  private final Set<Expression> expressions = Collections.newSetFromMap(new IdentityHashMap<>());

  private Concatenation() {}

  static Concatenation of(Expression expression) {
    Concatenation text = new Concatenation();
    text.add(expression);
    return text;
  }

  static boolean isJoin(Expression expression) {
    return expression instanceof BinaryExpression binary
        && "+".equals(binary.getOperation().getText());
  }

  List<Part> parts() {
    return parts;
  }

  /** The joins, the GStrings and the written parts inside the text, the outer one included. */
  Set<Expression> expressions() {
    return expressions;
  }

  boolean hasComputedParts() {
    return parts.stream().anyMatch(part -> !part.isWritten());
  }

  /** The whole text, with each computed part replaced by a mark. */
  String text(String computed) {
    StringBuilder whole = new StringBuilder();
    for (Part part : parts) {
      whole.append(part.isWritten() ? part.text() : computed);
    }
    return whole.toString();
  }

  /** What is written right before a part; empty when a computed part comes before it. */
  String before(int index) {
    return index > 0 && parts.get(index - 1).isWritten() ? parts.get(index - 1).text() : "";
  }

  private void add(Expression expression) {
    if (expression instanceof BinaryExpression binary && isJoin(binary)) {
      expressions.add(expression);
      add(binary.getLeftExpression());
      add(binary.getRightExpression());
    } else if (expression instanceof GStringExpression gstring) {
      expressions.add(expression);
      int size = Math.max(gstring.getStrings().size(), gstring.getValues().size());
      for (int index = 0; index < size; index++) {
        if (index < gstring.getStrings().size()) {
          add(gstring.getStrings().get(index));
        }
        if (index < gstring.getValues().size()) {
          add(gstring.getValues().get(index));
        }
      }
    } else if (expression instanceof ConstantExpression constant) {
      expressions.add(expression);
      written(String.valueOf(constant.getValue()));
    } else {
      parts.add(new Part(null));
    }
  }

  private void written(String text) {
    if (text.isEmpty()) {
      return;
    }
    int last = parts.size() - 1;
    if (last >= 0 && parts.get(last).isWritten()) {
      parts.set(last, new Part(parts.get(last).text() + text));
    } else {
      parts.add(new Part(text));
    }
  }
}
