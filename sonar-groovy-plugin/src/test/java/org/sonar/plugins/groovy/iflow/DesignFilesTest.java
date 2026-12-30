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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import org.sonar.plugins.groovy.iflow.DesignFiles.Address;
import org.sonar.plugins.groovy.iflow.DesignFiles.Property;

public class DesignFilesTest {

  @Test
  public void readsThePropertiesOfADesignWithTheirOwnerAndTheirLine() throws IOException {
    List<Property> properties;
    try (InputStream design = getClass().getResourceAsStream("Pedidos.iflw")) {
      properties = DesignFiles.properties(design);
    }

    assertThat(properties).hasSize(24);
    assertThat(properties.get(0))
        .isEqualTo(
            new Property(
                "namespaceMapping",
                "xmlns:ped=http://empresa.test/esquemas/pedido",
                8,
                "Default Collaboration",
                properties.get(0).group()));
    assertThat(properties)
        .filteredOn(property -> "ERP".equals(property.owner()))
        .extracting(Property::key)
        .containsExactly(
            "ComponentType", "httpAddressWithoutQuery", "credentialName", "location_id");
    assertThat(properties)
        .filteredOn(property -> "ERP".equals(property.owner()))
        .extracting(Property::group)
        .containsOnly(group(properties, "ERP"));
    assertThat(group(properties, "ERP")).isNotEqualTo(group(properties, "Tienda"));
    assertThat(properties)
        .filteredOn(property -> "Tienda".equals(property.owner()))
        .extracting(Property::value)
        .containsExactly("{{urlTienda}}/api/pedidos", "{{credTiendaPedidos}}", "");
    assertThat(properties.get(21).key()).isEqualTo("headerTable");
    assertThat(properties.get(21).owner()).isEqualTo("Cabeceras");
    assertThat(properties.get(21).value())
        .startsWith("<row><cell id='Action'>Create</cell><cell id='Type'>constant</cell>");
    assertThat(properties.get(23).owner()).isEqualTo("Mapear");
  }

  @Test
  public void aValueKeepsItsTextAsItIsWritten() throws IOException {
    List<Property> properties =
        DesignFiles.properties(
            stream(
                "<a><step name='Paso'><x><property><key> clave </key>"
                    + "<value>a &amp; b &lt;c&gt; <![CDATA[<d/>]]></value></property></x></step>"
                    + "<property><value>sin clave</value></property>"
                    + "<key>suelta</key><value>suelto</value></a>"));

    assertThat(properties).hasSize(1);
    assertThat(properties.get(0).key()).isEqualTo("clave");
    assertThat(properties.get(0).value()).isEqualTo("a & b <c> <d/>");
    assertThat(properties.get(0).owner()).isEqualTo("Paso");
  }

  @Test
  public void readsTheLocationOfEveryAddressOfAWsdl() throws IOException {
    List<Address> addresses;
    try (InputStream wsdl = getClass().getResourceAsStream("Pedidos.wsdl")) {
      addresses = DesignFiles.addresses(wsdl);
    }

    assertThat(addresses)
        .containsExactly(
            new Address("http://erp-qas.empresa.test:8000/sap/bc/srt/pedidos", 6),
            new Address("http://localhost/pedidos", 9),
            new Address("/sap/bc/srt/pedidos", 12));
  }

  @Test
  public void aFileThatIsNotXmlIsAnError() {
    assertThatThrownBy(() -> DesignFiles.properties(stream("<a><b></a>")))
        .isInstanceOf(IOException.class);
    assertThatThrownBy(() -> DesignFiles.addresses(stream("no es xml")))
        .isInstanceOf(IOException.class);
  }

  @Test
  public void anExternalEntityIsNotRead() {
    String xml =
        "<!DOCTYPE a [<!ENTITY e SYSTEM 'file:///no-existe.txt'>]>"
            + "<a><property><key>k</key><value>&e;</value></property></a>";

    assertThatThrownBy(() -> DesignFiles.properties(stream(xml))).isInstanceOf(IOException.class);
  }

  private static int group(List<Property> properties, String owner) {
    return properties.stream()
        .filter(property -> owner.equals(property.owner()))
        .findFirst()
        .orElseThrow()
        .group();
  }

  private static InputStream stream(String xml) {
    return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
  }
}
