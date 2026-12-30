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
import static org.sonar.plugins.groovy.iflow.script.ScriptRules.lines;
import static org.sonar.plugins.groovy.iflow.script.ScriptRules.messages;
import static org.sonar.plugins.groovy.iflow.script.ScriptRules.violations;

import java.util.ArrayList;
import java.util.List;
import org.codenarc.rule.Violation;
import org.junit.Test;

public class ScriptDocumentationRulesTest {

  @Test
  public void aScriptHasCommentsOfItsOwn() throws Throwable {
    ScriptWithoutCommentsRule rule = new ScriptWithoutCommentsRule();

    assertThat(lines(violations(rule, "def processData(message) {", "  return message", "}")))
        .containsExactly(1);
    assertThat(
            violations(
                rule,
                "// Deja el mensaje como llega.",
                "def processData(message) {",
                "  return message",
                "}"))
        .isEmpty();
    assertThat(
            violations(
                rule, "def processData(message) {", "  return message /* sin cambios */", "}"))
        .isEmpty();
    assertThat(violations(rule, "")).isEmpty();
  }

  @Test
  public void theCommentOfTheTemplateOfANewScriptDoesNotCount() throws Throwable {
    ScriptWithoutCommentsRule rule = new ScriptWithoutCommentsRule();

    List<Violation> violations =
        violations(
            rule,
            "/* Refer the link below to learn more about the use cases of script.",
            "If you want to know more about the SCRIPT APIs, refer the link below */",
            "/*",
            " The integration developer needs to create the method processData",
            "*/",
            "//",
            "def processData(message) {",
            "  def url = 'http://empresa.test/a?x=1' + '// no es un comentario'",
            "  return message",
            "}");

    assertThat(lines(violations)).containsExactly(1);
    assertThat(violations.get(0).getMessage())
        .startsWith("El script no tiene ningún comentario propio.");
  }

  @Test
  public void aLongMethodIsDocumented() throws Throwable {
    List<String> script = new ArrayList<>();
    script.addAll(method("sinDocumentar", 35));
    script.add("/** Hace algo largo. */");
    script.add("@Deprecated");
    script.addAll(method("documentado", 35));
    script.add("// Hace otra cosa larga.");
    script.add("");
    script.addAll(method("conComentarioDeLinea", 35));
    script.addAll(method("corto", 5));
    script.add("def x = 1 // no documenta al siguiente");
    script.addAll(method("otroSinDocumentar", 31));
    script.addAll(method("justo", 30));
    String[] text = script.toArray(String[]::new);

    List<Violation> violations = violations(new UndocumentedMethodRule(), text);

    assertThat(lines(violations))
        .containsExactly(1, script.indexOf("def otroSinDocumentar(m) {") + 1);
    assertThat(messages(violations).get(0))
        .startsWith("El método sinDocumentar tiene 35 líneas y ningún comentario antes.");

    UndocumentedMethodRule strict = new UndocumentedMethodRule();
    strict.setMaximumLines(4);
    assertThat(violations(strict, text)).hasSize(4);
  }

  @Test
  public void theBodyOfAScriptIsNotAMethod() throws Throwable {
    List<String> script = new ArrayList<>();
    for (int line = 0; line < 60; line++) {
      script.add("message.setProperty('p" + line + "', " + line + ")");
    }

    assertThat(violations(new UndocumentedMethodRule(), script.toArray(String[]::new))).isEmpty();
  }

  @Test
  public void aBlockOfDocumentationHasAMaximumOfWords() throws Throwable {
    String[] script = {
      "/**",
      " * " + "palabra ".repeat(200),
      " */",
      "def uno() {}",
      "/**",
      " * " + "función ".repeat(201),
      " */",
      "def dos() {}",
      "/* " + "palabra ".repeat(300) + "*/",
      "def tres() {}"
    };

    List<Violation> violations = violations(new DocumentationTooLongRule(), script);

    assertThat(lines(violations)).containsExactly(5);
    assertThat(violations.get(0).getMessage())
        .startsWith("El bloque de documentación tiene 201 palabras; el máximo es 200.");

    DocumentationTooLongRule strict = new DocumentationTooLongRule();
    strict.setMaximumWords(150);
    assertThat(lines(violations(strict, script))).containsExactly(1, 5);
  }

  @Test
  public void theDocumentationOfAScriptSaysWhoWroteItAndSinceWhen() throws Throwable {
    ScriptDocumentationTagsRule rule = new ScriptDocumentationTagsRule();

    List<Violation> none = violations(rule, "// Sin bloque", "def processData(m) { m }");
    assertThat(lines(none)).containsExactly(1);
    assertThat(none.get(0).getMessage()).contains("no tiene @author ni @since.");

    List<Violation> one =
        violations(rule, "def x = 1", "/**", " * @author Equipo", " */", "def uno() {}");
    assertThat(lines(one)).containsExactly(2);
    assertThat(one.get(0).getMessage()).contains("no tiene @since.");

    assertThat(
            violations(
                rule,
                "/**",
                " * Arma la consulta.",
                " *",
                " * @author Equipo",
                " * @since 2026-01-15",
                " */",
                "def uno() {}"))
        .isEmpty();
    assertThat(violations(rule, "/** @since 2026 */", "/** @author Equipo */", "def a() {}"))
        .isEmpty();
    assertThat(violations(rule, "")).isEmpty();
  }

  /** A method of so many lines, from its declaration to its closing brace. */
  private static List<String> method(String name, int lines) {
    List<String> method = new ArrayList<>();
    method.add("def " + name + "(m) {");
    for (int line = 0; line < lines - 2; line++) {
      method.add("  m.setProperty('p" + line + "', " + line + ")");
    }
    method.add("}");
    return method;
  }
}
