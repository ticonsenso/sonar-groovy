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
package org.sonar.plugins.groovy.codenarc;

import static org.assertj.core.api.Assertions.assertThat;

import org.codehaus.groovy.control.Phases;
import org.codenarc.source.CustomCompilerPhaseSourceDecorator;
import org.junit.Test;

public class InputFileSourceCodeTest {

  private static final String TEXT = "class Sample {\n  String key = 'text-of-the-file'\n}\n";

  private final InputFileSourceCode source =
      new InputFileSourceCode(TEXT, "src/main/groovy/Sample.groovy", "Sample.groovy");

  @Test
  public void should_give_the_text_the_path_and_the_name() {
    assertThat(source.getText()).isEqualTo(TEXT);
    assertThat(source.getPath()).isEqualTo("src/main/groovy/Sample.groovy");
    assertThat(source.getName()).isEqualTo("Sample.groovy");
  }

  @Test
  public void should_show_the_path_and_not_the_text() {
    assertThat(source).hasToString("InputFileSourceCode[src/main/groovy/Sample.groovy]");
  }

  /** CodeNarc logs this form of the file when it can not compile it up to the phase of a rule. */
  @Test
  public void should_not_show_the_text_when_compiled_up_to_another_phase() {
    CustomCompilerPhaseSourceDecorator atPhase =
        new CustomCompilerPhaseSourceDecorator(source, Phases.SEMANTIC_ANALYSIS);

    assertThat(atPhase.toString())
        .contains("InputFileSourceCode[src/main/groovy/Sample.groovy]")
        .doesNotContain("text-of-the-file");
  }
}
