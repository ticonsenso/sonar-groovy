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

import java.util.Set;
import org.junit.Test;

public class AddressesTest {

  private static final Set<String> IGNORED = Addresses.hosts(Addresses.DEFAULT_IGNORED_HOSTS);

  @Test
  public void findsTheSchemeAndTheHostOfAUrl() {
    assertThat(Addresses.find("https://API.proveedor.test:8443/v1/pedidos?a=1", IGNORED))
        .isEqualTo("https://api.proveedor.test");
    assertThat(Addresses.find("la base es sftp://archivos.empresa.test/entrada", IGNORED))
        .isEqualTo("sftp://archivos.empresa.test");
    assertThat(Addresses.find("http://servidor/ruta", IGNORED)).isEqualTo("http://servidor");
  }

  @Test
  public void neverGivesTheUserOfAUrl() {
    assertThat(Addresses.find("https://usuario:clave@api.proveedor.test/v1", IGNORED))
        .isEqualTo("https://api.proveedor.test");
  }

  @Test
  public void findsAnIpAddress() {
    assertThat(Addresses.find("conectar a 10.20.30.40 por el puerto 22", IGNORED))
        .isEqualTo("10.20.30.40");
    assertThat(Addresses.find("version 1.2.3.4.5", IGNORED)).isNull();
    assertThat(Addresses.find("300.1.1.1", IGNORED)).isNull();
  }

  @Test
  public void aTextWithNoAddressGivesNothing() {
    assertThat(Addresses.find("", IGNORED)).isNull();
    assertThat(Addresses.find("/interno/pedidos", IGNORED)).isNull();
    assertThat(Addresses.find("application/json", IGNORED)).isNull();
    assertThat(Addresses.find("https://", IGNORED)).isNull();
  }

  @Test
  public void namespacesAndTheLocalMachineAreNotAddresses() {
    assertThat(Addresses.find("http://www.w3.org/2001/XMLSchema", IGNORED)).isNull();
    assertThat(Addresses.find("http://schemas.xmlsoap.org/soap/envelope/", IGNORED)).isNull();
    assertThat(Addresses.find("http://sap.com/xi/SAPGlobal20/Global", IGNORED)).isNull();
    assertThat(Addresses.find("http://localhost:8080/prueba", IGNORED)).isNull();
    assertThat(Addresses.find("http://apache.org/xml/features/disallow-doctype-decl", IGNORED))
        .isNull();
    assertThat(Addresses.find("http://xml.org/sax/features/external-general-entities", IGNORED))
        .isNull();
    assertThat(Addresses.find("http://javax.xml.XMLConstants/feature/secure-processing", IGNORED))
        .isNull();
    assertThat(Addresses.find("127.0.0.1", IGNORED)).isNull();
    assertThat(
            Addresses.find(
                "<p:Pedido xmlns:p=\"http://empresa.test/esquemas/pedido\" xmlns='urn:x'/>",
                IGNORED))
        .isNull();
  }

  @Test
  public void aHostThatIsAParameterIsNotFixed() {
    assertThat(Addresses.find("https://{{hostTienda}}/api", IGNORED)).isNull();
    assertThat(Addresses.find("https://${property.host}/api", IGNORED)).isNull();
    assertThat(Addresses.find("https://tienda.empresa.test/{{ruta}}", IGNORED))
        .isEqualTo("https://tienda.empresa.test");
  }

  @Test
  public void aResourceOfTheArtifactIsNotAnAddress() {
    assertThat(Addresses.find("dir://mmap/src/main/resources/mapping/Pedido.mmap", IGNORED))
        .isNull();
    assertThat(Addresses.find("file://datos/entrada.csv", IGNORED)).isNull();
  }

  @Test
  public void theIgnoredHostsAreAListSeparatedByCommas() {
    assertThat(Addresses.hosts(" Uno.test , ,dos.test,")).containsOnly("uno.test", "dos.test");
    assertThat(Addresses.find("https://uno.test/x", Addresses.hosts("uno.test"))).isNull();
    assertThat(Addresses.find("https://localhost/x", Addresses.hosts("uno.test")))
        .isEqualTo("https://localhost");
  }
}
