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

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.codenarc.rule.Violation;
import org.codenarc.source.SourceCode;
import org.sonar.plugins.groovy.iflow.script.SourceComments.Comment;
import org.sonar.plugins.groovy.iflow.script.SourceComments.Kind;

/** A block of documentation that is longer than the words it is allowed to have. */
public class DocumentationTooLongRule extends IflowScriptRule {

  public static final String NAME = "DocumentationTooLong";
  public static final int DEFAULT_MAXIMUM_WORDS = 200;

  private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}_@]+");

  private int maximumWords = DEFAULT_MAXIMUM_WORDS;

  public DocumentationTooLongRule() {
    super(NAME, 3);
  }

  public int getMaximumWords() {
    return maximumWords;
  }

  public void setMaximumWords(int maximumWords) {
    this.maximumWords = maximumWords;
  }

  static int words(String text) {
    int words = 0;
    Matcher word = WORD.matcher(text);
    while (word.find()) {
      words++;
    }
    return words;
  }

  @Override
  public void applyTo(SourceCode sourceCode, List<Violation> violations) {
    for (Comment comment : SourceComments.of(sourceCode.getText())) {
      int words = comment.kind() == Kind.DOCUMENTATION ? words(comment.text()) : 0;
      if (words > maximumWords) {
        violations.add(
            createViolation(
                comment.line(),
                null,
                "El bloque de documentación tiene "
                    + words
                    + " palabras; el máximo es "
                    + maximumWords
                    + ". Deje en la primera frase qué hace y por qué, y quite lo que el código"
                    + " ya dice."));
      }
    }
  }
}
