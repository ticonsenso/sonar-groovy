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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.Test;
import org.sonar.plugins.groovy.iflow.script.SourceComments.Comment;
import org.sonar.plugins.groovy.iflow.script.SourceComments.Kind;

public class SourceCommentsTest {

  @Test
  public void readsTheCommentsWithTheirKindAndTheirLines() {
    List<Comment> comments =
        SourceComments.of(
            String.join(
                "\n",
                "/** Documenta. */",
                "def a = 1 // al final",
                "/* bloque",
                "   de dos líneas */",
                "def b = 2",
                "/**/"));

    assertThat(comments)
        .extracting(Comment::kind)
        .containsExactly(Kind.DOCUMENTATION, Kind.LINE, Kind.BLOCK, Kind.BLOCK);
    assertThat(comments).extracting(Comment::line).containsExactly(1, 2, 3, 6);
    assertThat(comments).extracting(Comment::lastLine).containsExactly(1, 2, 4, 6);
    assertThat(comments.get(1).text()).isEqualTo("// al final");
    assertThat(comments).extracting(Comment::hasWords).containsExactly(true, true, true, false);
  }

  @Test
  public void whatIsInsideATextOfTheCodeIsNotAComment() {
    List<Comment> comments =
        SourceComments.of(
            String.join(
                "\n",
                "def url = 'http://empresa.test/a' // uno",
                "def otra = \"/* no */ // tampoco\"",
                "def larga = '''",
                "  // dentro",
                "'''",
                "def patron = ~/^https?:\\/\\// // dos",
                "def division = total / partes // tres",
                "def dolar = $/ // dentro /$",
                "def escapada = 'no termina \\' // dentro' // cuatro",
                "def abierta = 'sin cerrar",
                "// cinco"));

    assertThat(comments)
        .extracting(Comment::text)
        .containsExactly("// uno", "// dos", "// tres", "// cuatro", "// cinco");
    assertThat(comments).extracting(Comment::line).containsExactly(1, 6, 7, 9, 11);
  }

  @Test
  public void aCommentThatIsNotClosedEndsWithTheScript() {
    List<Comment> comments = SourceComments.of("def a = 1\n/* sin cerrar\n def b = 2");

    assertThat(comments).extracting(Comment::lastLine).containsExactly(3);
    assertThat(SourceComments.of("")).isEmpty();
  }

  @Test
  public void tellsWhetherACommentEndsRightBeforeALine() {
    List<String> lines =
        List.of(
            "/** Uno. */",
            "@Field",
            "",
            "def uno() {}",
            "def x = 1 // no es de dos",
            "def dos() {}",
            "// de tres",
            "def tres() {}",
            "/* no es de cuatro */ def y = 2",
            "def cuatro() {}");
    List<Comment> comments = SourceComments.of(String.join("\n", lines));

    assertThat(SourceComments.endsBefore(comments, lines, 4)).isTrue();
    assertThat(SourceComments.endsBefore(comments, lines, 6)).isFalse();
    assertThat(SourceComments.endsBefore(comments, lines, 8)).isTrue();
    assertThat(SourceComments.endsBefore(comments, lines, 10)).isFalse();
    assertThat(SourceComments.endsBefore(comments, lines, 1)).isFalse();
  }
}
