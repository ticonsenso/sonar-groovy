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
import java.util.List;

/**
 * The comments of a script, read from its text. What looks like a comment inside a text of the code
 * is not one, so the texts are read too: the quoted ones, the ones of three quotes and the patterns
 * between slashes.
 */
final class SourceComments {

  enum Kind {
    LINE,
    BLOCK,
    DOCUMENTATION
  }

  /** A comment, with the lines where it starts and ends, counted from 1. */
  record Comment(Kind kind, int line, int lastLine, String text) {

    boolean hasWords() {
      return text.chars().anyMatch(Character::isLetter);
    }
  }

  /** A slash after one of these signs opens a pattern; after anything else it divides. */
  private static final String BEFORE_A_PATTERN = "=(,~:[!&|?{;";

  private final String source;
  private final List<Comment> comments = new ArrayList<>();
  private int index;
  private int line = 1;
  private char previous;

  private SourceComments(String source) {
    this.source = source;
  }

  static List<Comment> of(String source) {
    SourceComments reader = new SourceComments(source);
    while (reader.index < source.length()) {
      int end = reader.next();
      reader.line += newLines(source.substring(reader.index, end));
      reader.index = end;
    }
    return reader.comments;
  }

  /**
   * Whether a comment ends right before a line, with nothing but blank lines and annotations in
   * between. A comment after the code of its own line does not count.
   */
  static boolean endsBefore(List<Comment> comments, List<String> lines, int line) {
    int before = line - 1;
    while (before >= 1 && isSkipped(lines.get(before - 1))) {
      before--;
    }
    if (before < 1) {
      return false;
    }
    String text = lines.get(before - 1).trim();
    for (Comment comment : comments) {
      boolean closesTheLine =
          comment.kind() == Kind.LINE ? text.startsWith("//") : text.endsWith("*/");
      if (comment.lastLine() == before && closesTheLine) {
        return true;
      }
    }
    return false;
  }

  private static boolean isSkipped(String line) {
    String text = line.trim();
    return text.isEmpty() || text.startsWith("@");
  }

  private static int newLines(String text) {
    return (int) text.chars().filter(character -> character == '\n').count();
  }

  /** Reads what starts at the index, and returns where it ends. */
  private int next() {
    if (source.startsWith("/*", index)) {
      return comment(endAfter("*/", index + 2));
    }
    if (source.startsWith("//", index)) {
      int end = source.indexOf('\n', index);
      return comment(end < 0 ? source.length() : end);
    }
    char current = source.charAt(index);
    int end = text(current);
    if (end > index) {
      previous = '"';
      return end;
    }
    if (!Character.isWhitespace(current)) {
      previous = current;
    }
    return index + 1;
  }

  private int comment(int end) {
    String text = source.substring(index, end);
    Kind kind = Kind.LINE;
    if (text.startsWith("/*")) {
      kind = text.startsWith("/**") && !text.startsWith("/**/") ? Kind.DOCUMENTATION : Kind.BLOCK;
    }
    comments.add(new Comment(kind, line, line + newLines(text), text));
    return end;
  }

  /** Where the text of the code that opens at the index ends; the index when none opens there. */
  private int text(char current) {
    if (source.startsWith("\"\"\"", index) || source.startsWith("'''", index)) {
      return endAfter(source.substring(index, index + 3), index + 3);
    }
    if (current == '"' || current == '\'') {
      return endOfLine(current);
    }
    if (source.startsWith("$/", index)) {
      return endAfter("/$", index + 2);
    }
    if (current == '/' && BEFORE_A_PATTERN.indexOf(previous) >= 0) {
      return endOfLine('/');
    }
    return index;
  }

  private int endAfter(String closing, int from) {
    int end = source.indexOf(closing, from);
    return end < 0 ? source.length() : end + closing.length();
  }

  /** Where a text of one line ends: after its closing sign, or with its line. */
  private int endOfLine(char closing) {
    int end = index + 1;
    while (end < source.length() && source.charAt(end) != closing && source.charAt(end) != '\n') {
      end += source.charAt(end) == '\\' ? 2 : 1;
    }
    return Math.min(source.length(), end + 1);
  }
}
