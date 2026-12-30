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
import static org.sonar.plugins.groovy.iflow.TestFlow.channel;
import static org.sonar.plugins.groovy.iflow.TestFlow.element;
import static org.sonar.plugins.groovy.iflow.TestFlow.named;
import static org.sonar.plugins.groovy.iflow.TestFlow.row;
import static org.sonar.plugins.groovy.iflow.TestFlow.step;

import java.io.IOException;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class NamingRulesTest {

  private static final String PROCESS = named("process", "Integration Process");

  @Rule public TemporaryFolder temp = new TemporaryFolder();

  private TestFlow flow;

  @Before
  public void setUp() throws IOException {
    flow = new TestFlow(temp.newFolder()).with(PROCESS);
  }

  @Test
  public void theNameOfAFlowSaysHowItWorksAndBetweenWhichSystems() throws IOException {
    assertThat(flow.name("IF_SYNC_ERP_TIENDA_PEDIDOS").check(NamingRules.IFLOW_NAME)).isEmpty();
    assertThat(flow.name("IF_ASYNC_ERP_TIENDA").check(NamingRules.IFLOW_NAME)).isEmpty();

    for (String name :
        new String[] {
          "Pedidos de la tienda", "IF_Sync_ERP_TIENDA_PEDIDOS", "IF_SYNC_PEDIDOS", "SYNC_ERP_TIENDA"
        }) {
      assertThat(flow.name(name).check(NamingRules.IFLOW_NAME))
          .as(name)
          .containsExactly("IflowName 0");
    }
    assertThat(flow.messages().get(0))
        .startsWith("El nombre del iFlow no sigue el formato IF_<SYNC o ASYNC>_<ORIGEN>");
  }

  @Test
  public void theNameOfAFlowHasAMaximumLength() throws IOException {
    flow.name("IF_SYNC_ERP_TIENDA_" + "PEDIDOS".repeat(15));

    assertThat(flow.check(NamingRules.IFLOW_NAME)).containsExactly("IflowName 0");
    assertThat(flow.messages().get(0))
        .isEqualTo("El nombre del iFlow tiene 124 caracteres; el máximo es 120.");
    assertThat(
            flow.check(
                TestFlow.rule(NamingRules.IFLOW_NAME).setParam(NamingRules.MAXIMUM_LENGTH, "200")))
        .isEmpty();
    assertThat(
            flow.check(
                TestFlow.rule(NamingRules.IFLOW_NAME)
                    .setParam(NamingRules.MAXIMUM_LENGTH, "muchos")))
        .hasSize(1);
  }

  @Test
  public void theFormatOfANameIsAParameter() throws IOException {
    flow.name("Pedidos");

    assertThat(
            flow.check(
                TestFlow.rule(NamingRules.IFLOW_NAME).setParam(NamingRules.FORMAT, "[A-Z][a-z]+")))
        .isEmpty();
    assertThat(
            flow.check(TestFlow.rule(NamingRules.IFLOW_NAME).setParam(NamingRules.FORMAT, "[A-Z")))
        .hasSize(1);
  }

  @Test
  public void aFlowWithoutItsManifestHasNoNameToCheck() throws IOException {
    assertThat(flow.check(NamingRules.IFLOW_NAME, NamingRules.ENVIRONMENT_IN_IFLOW_NAME)).isEmpty();
  }

  @Test
  public void theNameOfAFlowDoesNotSayItsEnvironment() throws IOException {
    for (String name : new String[] {"IF_SYNC_ERP_TIENDA_PEDIDOS_QA", "Pedidos_qas", "X_PRD"}) {
      assertThat(flow.name(name).check(NamingRules.ENVIRONMENT_IN_IFLOW_NAME))
          .as(name)
          .containsExactly("EnvironmentInIflowName 0");
    }
    for (String name : new String[] {"IF_SYNC_ERP_TIENDA_PEDIDOS_DEV", "IF_SYNC_ERP_QA_PEDIDOS"}) {
      assertThat(flow.name(name).check(NamingRules.ENVIRONMENT_IN_IFLOW_NAME)).as(name).isEmpty();
    }
    assertThat(
            flow.name("IF_SYNC_ERP_TIENDA_PEDIDOS_DEV")
                .check(
                    TestFlow.rule(NamingRules.ENVIRONMENT_IN_IFLOW_NAME)
                        .setParam(NamingRules.ENVIRONMENTS, "dev, test")))
        .hasSize(1);
  }

  @Test
  public void theAddressAFlowIsCalledAtFollowsItsFormat() throws IOException {
    flow.with(
        channel("Bien", "direction", "Sender", "urlPath", "/pkg-erp-tienda/if-sync-pedidos"),
        channel("Con recurso", "direction", "Sender", "urlPath", "/pkg-erp/if-sync-pedidos/*"),
        channel("Corta", "direction", "Sender", "urlPath", "/pedidos"),
        channel("Con mayúsculas", "direction", "Sender", "urlPath", "/Pkg_Erp/Pedidos"),
        channel("Con ambiente", "direction", "Sender", "urlPath", "/pkg-erp/if-sync-pedidos-qa"),
        channel("Por parámetro", "direction", "Sender", "urlPath", "{{ruta}}"),
        channel("De salida", "direction", "Receiver", "urlPath", "/Pedidos"));

    assertThat(flow.check(NamingRules.ENDPOINT_PATH))
        .containsExactly(
            flow.at("EndpointPath", "<value>/pedidos</value>"),
            flow.at("EndpointPath", "<value>/Pkg_Erp/Pedidos</value>"),
            flow.at("EndpointPath", "<value>/pkg-erp/if-sync-pedidos-qa</value>"));
    assertThat(flow.messages().get(1))
        .startsWith("«Con mayúsculas»: la dirección de entrada no sigue el formato");
    assertThat(flow.messages().get(2))
        .startsWith("«Con ambiente»: la dirección de entrada nombra un ambiente");
  }

  @Test
  public void theParameterOfAnAliasSaysWhatItHolds() throws IOException {
    flow.with(
        channel("ERP", "credentialName", "{{USUARIO_ERP}}"),
        channel("ERP otra vez", "credentialName", "{{USUARIO_ERP}}"),
        channel("Tienda", "credentialName", "{{credTiendaPedidos}}"),
        channel("Base", "alias", "{{jdbcVentas}}"),
        channel("Otra base", "alias", "{{baseVentas}}"),
        channel("Escrita", "credentialName", "ERP_PEDIDOS"),
        channel("No es un alias", "address", "{{URL_ERP}}"));

    assertThat(flow.check(NamingRules.CREDENTIAL_PARAMETER_NAME))
        .containsExactly(
            flow.at("CredentialParameterName", "<value>{{USUARIO_ERP}}</value>"),
            flow.at("CredentialParameterName", "<value>{{baseVentas}}</value>"));
    assertThat(flow.messages().get(0))
        .startsWith("«ERP»: el parámetro USUARIO_ERP guarda el alias de una credencial");
  }

  @Test
  public void theParametersOfAFlowAreInCamelCase() throws IOException {
    flow.with(
        channel("ERP", "address", "{{URL_ERP}}/pedidos?pais={{pais}}", "otra", "{{URL_ERP}}"),
        channel("Tienda", "address", "{{urlTienda}}", "tiempo", "{{Timeout}}"),
        channel("Con alias", "credentialName", "{{USUARIO_ERP}}"));

    assertThat(flow.check(NamingRules.PARAMETER_NAME))
        .containsExactly(
            flow.at("ParameterName", "<value>{{URL_ERP}}/pedidos"),
            flow.at("ParameterName", "<value>{{Timeout}}</value>"),
            flow.at("ParameterName", "<value>{{USUARIO_ERP}}</value>"));
    assertThat(flow.messages().get(0))
        .isEqualTo("«ERP»: el parámetro externalizado URL_ERP no está en camelCase.");
    // The parameter of an alias is told once, by the rule about its own name
    assertThat(flow.check(NamingRules.PARAMETER_NAME, NamingRules.CREDENTIAL_PARAMETER_NAME))
        .containsExactlyInAnyOrder(
            flow.at("ParameterName", "<value>{{URL_ERP}}/pedidos"),
            flow.at("ParameterName", "<value>{{Timeout}}</value>"),
            flow.at("CredentialParameterName", "<value>{{USUARIO_ERP}}</value>"));
  }

  @Test
  public void theRoleOfASenderNamesItsSystem() throws IOException {
    flow.with(
        channel("Bien", "direction", "Sender", "userRole", "TIENDA.send"),
        channel("Sin sistema", "direction", "Sender", "userRole", "ventas"),
        channel("Por defecto", "direction", "Sender", "userRole", "ESBMessaging.send"),
        channel("Por parámetro", "direction", "Sender", "userRole", "{{rol}}"),
        channel("De salida", "direction", "Receiver", "userRole", "ventas"));

    assertThat(flow.check(NamingRules.SENDER_ROLE_NAME))
        .containsExactly(flow.at("SenderRoleName", "<value>ventas</value>"));
  }

  @Test
  public void aQueueIsNamedAfterTheFlowThatWritesToIt() throws IOException {
    flow.with(
        channel("Bien", "ComponentType", "JMS", "QueueName_outbound", "JMS_IF_ASYNC_ERP_PEDIDOS"),
        channel("Mal", "ComponentType", "JMS", "QueueName_inbound", "pedidos-pendientes"),
        channel("Larga", "ComponentType", "JMS", "QueueName_inbound", "JMS_" + "A".repeat(80)),
        channel("Por parámetro", "ComponentType", "JMS", "QueueName_inbound", "{{cola}}"),
        channel("No es JMS", "ComponentType", "HTTP", "QueueName_inbound", "pedidos"));

    assertThat(flow.check(NamingRules.JMS_QUEUE_NAME))
        .containsExactly(
            flow.at("JmsQueueName", "<value>pedidos-pendientes</value>"),
            flow.at("JmsQueueName", "<value>JMS_AAAA"));
  }

  @Test
  public void theNamesOfTheElementsOfADesignHaveAFormatToo() throws IOException {
    flow.with(
        channel("HTTP_RCV_CrearPedido"),
        channel("Entrada"),
        element("participant", "ifl:type=\"EndpointSender\" name=\"OP_TIENDA\""),
        element("participant", "ifl:type=\"EndpointRecevier\" name=\"Receiver1\""),
        element("participant", "ifl:type=\"IntegrationProcess\" name=\"Integration Process\""),
        step("Bien", "activityType", "Mapping", "mappingname", "MM_Pedido_to_Orden"),
        step("Mal", "activityType", "Mapping", "mappingname", "PedidoAOrden"),
        step("No es un mapeo", "activityType", "Script", "mappingname", "PedidoAOrden"));

    assertThat(flow.check(NamingRules.CHANNEL_NAME))
        .containsExactly(flow.at("ChannelName", "name=\"Entrada\""));
    assertThat(flow.check(NamingRules.PARTICIPANT_NAME))
        .containsExactly(flow.at("ParticipantName", "name=\"Receiver1\""));
    assertThat(flow.check(NamingRules.MAPPING_NAME))
        .containsExactly(flow.at("MappingName", "<value>PedidoAOrden</value>"));
  }

  @Test
  public void theHeadersAndPropertiesAFlowCreatesAreInCamelCase() throws IOException {
    flow.with(
        step(
            "Cabeceras",
            "headerTable",
            row("estado_pedido", "constant", "A")
                + row("estadoPedido", "constant", "A")
                + row("Content-Type", "constant", "application/json")
                + row("SAP_MessageProcessingLogCustomStatus", "constant", "ConError")
                + row("CamelHttpMethod", "constant", "POST")
                + row("Authorization", "expression", "${property.valor}"),
            "propertyTable",
            row("Pais", "constant", "EC")
                + row("pais", "constant", "EC").replace(">Create<", ">Delete<")
                + row("NUMERO", "constant", "1").replace(">Create<", ">Delete<")));

    assertThat(flow.check(NamingRules.HEADER_OR_PROPERTY_NAME))
        .containsExactly(
            "HeaderOrPropertyName " + (flow.lineOf("<key>headerTable</key>") + 1),
            "HeaderOrPropertyName " + (flow.lineOf("<key>propertyTable</key>") + 1));
    assertThat(flow.messages())
        .containsExactly(
            "«Cabeceras»: la cabecera estado_pedido no está en camelCase.",
            "«Cabeceras»: la propiedad Pais no está en camelCase.");
    assertThat(
            flow.check(
                TestFlow.rule(NamingRules.HEADER_OR_PROPERTY_NAME)
                    .setParam(NamingRules.IGNORED_NAMES, "estado_.*|Pais")))
        .hasSize(4);
  }
}
