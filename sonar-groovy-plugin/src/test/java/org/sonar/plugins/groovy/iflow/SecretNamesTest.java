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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import org.junit.Test;

public class SecretNamesTest {

  private static final Pattern WORDS = SecretNames.words(SecretNames.DEFAULT_WORDS);

  @Test
  public void aNameThatHoldsASecret() {
    assertThat(SecretNames.isSecret("password", WORDS)).isTrue();
    assertThat(SecretNames.isSecret("clientSecret", WORDS)).isTrue();
    assertThat(SecretNames.isSecret("client_secret", WORDS)).isTrue();
    assertThat(SecretNames.isSecret("X-Api-Key", WORDS)).isTrue();
    assertThat(SecretNames.isSecret("apiKey", WORDS)).isTrue();
    assertThat(SecretNames.isSecret("accessToken", WORDS)).isTrue();
  }

  @Test
  public void aNameThatOnlyTalksAboutTheSecret() {
    assertThat(SecretNames.isSecret(null, WORDS)).isFalse();
    assertThat(SecretNames.isSecret("usuario", WORDS)).isFalse();
    assertThat(SecretNames.isSecret("tokenUrl", WORDS)).isFalse();
    assertThat(SecretNames.isSecret("urlToken", WORDS)).isFalse();
    assertThat(SecretNames.isSecret("passwordField", WORDS)).isFalse();
    assertThat(SecretNames.isSecret("tokenType", WORDS)).isFalse();
    assertThat(SecretNames.isSecret("x-csrf-token", WORDS)).isFalse();
    assertThat(SecretNames.isSecret("secretAlias", WORDS)).isFalse();
  }

  @Test
  public void aListOfWordsThatIsNotAnExpressionFallsBackToTheDefaultOne() {
    assertThat(SecretNames.isSecret("password", SecretNames.words("llave("))).isTrue();
    assertThat(SecretNames.isSecret("llaveMaestra", SecretNames.words("llave"))).isTrue();
    assertThat(SecretNames.isSecret("password", SecretNames.words("llave"))).isFalse();
  }

  @Test
  public void aValueThatIsWritten() {
    assertThat(SecretNames.isWritten("abc123")).isTrue();
    assertThat(SecretNames.isWritten("  ")).isFalse();
    assertThat(SecretNames.isWritten("{{clave}}")).isFalse();
    assertThat(SecretNames.isWritten("${property.clave}")).isFalse();
    assertThat(SecretNames.isWritten("https://idp.empresa.test/oauth/token")).isFalse();
  }
}
