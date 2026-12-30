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

import org.junit.Test;

public class EmailAddressesTest {

  @Test
  public void findsTheAddressOfAMailbox() {
    assertThat(EmailAddresses.isIn("soporte@empresa.test")).isTrue();
    assertThat(EmailAddresses.isIn("Avisar a ana.perez+alertas@correo.empresa.test; gracias"))
        .isTrue();
    assertThat(EmailAddresses.isIn("a@b.co,c@d.co")).isTrue();
  }

  @Test
  public void whatOnlyLooksLikeOneIsNot() {
    assertThat(EmailAddresses.isIn("https://usuario:clave@api.empresa.test/v1")).isFalse();
    assertThat(EmailAddresses.isIn("sftp://usuario@archivos.empresa.test")).isFalse();
    assertThat(EmailAddresses.isIn("//pedido[@tipo='venta.local']")).isFalse();
    assertThat(EmailAddresses.isIn("nodo.@id.text")).isFalse();
    assertThat(EmailAddresses.isIn("usuario@servidor")).isFalse();
    assertThat(EmailAddresses.isIn("@Field")).isFalse();
    assertThat(EmailAddresses.isIn("")).isFalse();
  }
}
