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
package org.sonar.plugins.groovy.iflow;

import java.util.regex.Pattern;

/**
 * Tells whether a text is a SQL statement, and whether the place where a piece of data is put into
 * it is the place of a value, or the place of a condition or of an assignment that was built
 * somewhere else. A name of a table, of a schema, of a column or of a procedure is neither: it
 * cannot be sent apart from the statement.
 */
public final class SqlText {

  /** What stands for a piece of data when the written parts of a statement are joined. */
  public static final String DATA = "${x}";

  private static final Pattern STATEMENT =
      Pattern.compile(
          "\\bselect\\b[\\s\\S]{1,400}?\\bfrom\\b"
              + "|\\binsert\\s+into\\b"
              + "|\\bupdate\\s+[\\w.\"\\[\\]${}]+\\s+set\\b"
              + "|\\bdelete\\s+from\\b"
              + "|\\bmerge\\s+into\\b"
              + "|\\b(call|exec|execute)\\s+[\\w.\"\\[\\]${}]+\\s*\\(",
          Pattern.CASE_INSENSITIVE);

  /**
   * A piece of a statement that ends where a value goes, a condition or a list of values, or where
   * a condition built somewhere else goes.
   */
  private static final Pattern FRAGMENT =
      Pattern.compile(
          "\\b(where|and|or|values|set|on|having|when)\\b[^\\n]{0,80}"
              + "(=|<|>|\\(|,|\\blike|\\bin)\\s*'?%?\\s*$"
              + "|\\b(where|having)\\s+$",
          Pattern.CASE_INSENSITIVE);

  private static final Pattern NAME_POSITION =
      Pattern.compile(
          "\\b(from|into|update|join|table|call|exec|execute)\\s+[\\w.\"\\[\\]]*$",
          Pattern.CASE_INSENSITIVE);

  private static final Pattern WORD_BEFORE_A_VALUE =
      Pattern.compile(
          "\\b(like|in|between|values|then|else|when|limit|top|offset"
              + "|where|and|or|on|having|set)$",
          Pattern.CASE_INSENSITIVE);

  private static final String SIGNS_BEFORE_A_VALUE = "=<>(,'%";

  private SqlText() {}

  public static boolean isStatement(String text) {
    return STATEMENT.matcher(text).find();
  }

  public static boolean isFragment(String text) {
    return FRAGMENT.matcher(text).find();
  }

  /**
   * Whether what is put right after the text takes the place of a value, or the place of a
   * condition or of an assignment: after {@code where}, {@code and}, {@code or}, {@code on}, {@code
   * having} or {@code set}.
   */
  public static boolean endsWhereAValueGoes(String before) {
    String text = before.stripTrailing();
    if (text.isEmpty() || NAME_POSITION.matcher(before).find()) {
      return false;
    }
    char last = text.charAt(text.length() - 1);
    if (SIGNS_BEFORE_A_VALUE.indexOf(last) >= 0) {
      return true;
    }
    return text.length() < before.length() && WORD_BEFORE_A_VALUE.matcher(text).find();
  }
}
