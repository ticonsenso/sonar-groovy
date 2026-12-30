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

public class AddressSecretsTest {

  private static final Pattern WORDS = SecretNames.words(SecretNames.DEFAULT_WORDS);

  @Test
  public void findsASecretAmongTheParametersOfAnAddress() {
    assertThat(AddressSecrets.parameter("https://api.empresa.test/v1?api_key=abc", WORDS, false))
        .isEqualTo("api_key");
    assertThat(AddressSecrets.parameter("/v1/pedidos?pagina=1&access_token=${x}", WORDS, false))
        .isEqualTo("access_token");
    assertThat(AddressSecrets.parameter("pagina=1&token=abc", WORDS, true)).isEqualTo("token");

    assertThat(AddressSecrets.parameter("https://api.empresa.test/v1?pagina=1", WORDS, false))
        .isNull();
    assertThat(AddressSecrets.parameter("/v1?tokenUrl=https://otro.test", WORDS, false)).isNull();
  }

  @Test
  public void theBodyOfAFormIsNotAnAddress() {
    assertThat(
            AddressSecrets.parameter(
                "grant_type=client_credentials&client_secret=abc", WORDS, false))
        .isNull();
    assertThat(AddressSecrets.parameter("Falta? Revise &token=abc", WORDS, false)).isNull();
  }

  @Test
  public void findsAUserAndAPasswordBeforeTheHost() {
    assertThat(AddressSecrets.hasPassword("https://usuario:clave@api.empresa.test/v1")).isTrue();
    assertThat(AddressSecrets.hasPassword("sftp://u:${x}@archivos.empresa.test")).isTrue();

    assertThat(AddressSecrets.hasPassword("https://api.empresa.test:8443/v1")).isFalse();
    assertThat(AddressSecrets.hasPassword("https://usuario@api.empresa.test/v1")).isFalse();
    assertThat(AddressSecrets.hasPassword("https://api.empresa.test/v1?correo=a:b@c.test"))
        .isFalse();
  }
}
