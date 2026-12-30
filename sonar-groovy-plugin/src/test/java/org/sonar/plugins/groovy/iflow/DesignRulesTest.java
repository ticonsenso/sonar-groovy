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
import static org.sonar.plugins.groovy.iflow.TestFlow.properties;
import static org.sonar.plugins.groovy.iflow.TestFlow.row;
import static org.sonar.plugins.groovy.iflow.TestFlow.step;

import java.io.IOException;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class DesignRulesTest {

  private static final String MAIN =
      properties("cmdVariantUri", "ctype::FlowElementVariant/cname::IntegrationProcess/version::1");
  private static final String LOCAL =
      properties(
          "cmdVariantUri", "ctype::FlowElementVariant/cname::LocalIntegrationProcess/version::1");
  private static final String ERROR_START =
      named("startEvent", "Error Start", element("errorEventDefinition", ""));
  private static final String ERROR_END =
      named("endEvent", "Error End", element("errorEventDefinition", ""));
  private static final String MESSAGE_END =
      named("endEvent", "End", element("messageEventDefinition", ""));

  @Rule public TemporaryFolder temp = new TemporaryFolder();

  private TestFlow flow;

  @Before
  public void setUp() throws IOException {
    flow = new TestFlow(temp.newFolder());
  }

  @Test
  public void aMainProcessHasToCatchItsErrors() throws IOException {
    flow.with(
        named("process", "Principal", MAIN),
        named("process", "Local", LOCAL),
        named("process", "Con captura", MAIN, named("subProcess", "Errores", ERROR_START)),
        named(
            "process",
            "Sin variante",
            named("startEvent", "Start", element("messageEventDefinition", ""))),
        named("process", "Otro sin variante", named("startEvent", "Start")));

    assertThat(flow.check(DesignRules.MISSING_EXCEPTION_SUBPROCESS))
        .containsExactly(
            flow.at("MissingExceptionSubprocess", "name=\"Principal\""),
            flow.at("MissingExceptionSubprocess", "name=\"Sin variante\""));
    assertThat(flow.messages().get(0)).startsWith("«Principal»: el proceso no tiene");
  }

  @Test
  public void anExceptionSubprocessWithANormalEndHidesTheFailure() throws IOException {
    flow.with(
        named(
            "process",
            "Principal",
            MAIN,
            named("subProcess", "Oculta el error", ERROR_START, MESSAGE_END),
            named("subProcess", "Falla", ERROR_START, ERROR_END),
            named(
                "subProcess",
                "Escala",
                ERROR_START,
                named("endEvent", "Fin", element("escalationEventDefinition", ""))),
            named("subProcess", "No es de excepción", named("startEvent", "Start"), MESSAGE_END)));

    assertThat(flow.check(DesignRules.EXCEPTION_SUBPROCESS_STATUS))
        .containsExactly(flow.at("ExceptionSubprocessWithoutStatus", "name=\"Oculta el error\""));
    assertThat(flow.messages().get(0))
        .contains("queda como Completed", "SAP_MessageProcessingLogCustomStatus");
  }

  @Test
  public void aStatusOfItsOwnTellsTheFailureApart() throws IOException {
    flow.with(
        named(
            "process",
            "Principal",
            named(
                "subProcess",
                "Errores",
                ERROR_START,
                step(
                    "Estado",
                    "propertyTable",
                    row("SAP_MessageProcessingLogCustomStatus", "constant", "ConError")),
                MESSAGE_END)));

    assertThat(flow.check(DesignRules.EXCEPTION_SUBPROCESS_STATUS)).isEmpty();
  }

  @Test
  public void theStatusMayBeSetByAScript() throws IOException {
    flow.script("estado.groovy", "message.setProperty('SAP_MessageProcessingLogCustomStatus', 'X')")
        .with(
            named(
                "process",
                "Principal",
                named(
                    "subProcess",
                    "Errores",
                    ERROR_START,
                    step("Registrar", "activityType", "Script", "script", "estado.groovy"),
                    MESSAGE_END)));

    assertThat(flow.check(DesignRules.EXCEPTION_SUBPROCESS_STATUS)).isEmpty();
  }

  @Test
  public void whatAScriptDoesIsNotGuessedWhenTheScriptsAreNotThere() throws IOException {
    flow.with(
        named(
            "process",
            "Principal",
            named(
                "subProcess",
                "Errores",
                ERROR_START,
                step("Registrar", "activityType", "Script", "script", "estado.groovy"),
                MESSAGE_END)),
        channel("Cola", "ComponentType", "JMS", "direction", "Sender"));

    assertThat(
            flow.check(
                DesignRules.EXCEPTION_SUBPROCESS_STATUS, DesignRules.JMS_RETRY_WITHOUT_LIMIT))
        .isEmpty();
  }

  @Test
  public void aScriptThatDoesNotSetTheStatusChangesNothing() throws IOException {
    flow.script("otro.groovy", "return message")
        .with(
            named(
                "process",
                "Principal",
                named(
                    "subProcess",
                    "Errores",
                    ERROR_START,
                    step("Registrar", "activityType", "Script", "script", "otro.groovy"),
                    MESSAGE_END)));

    assertThat(flow.check(DesignRules.EXCEPTION_SUBPROCESS_STATUS)).hasSize(1);
  }

  @Test
  public void aFlowThatReadsAQueueHasToLimitItsRetries() throws IOException {
    flow.with(
        channel("Entrada", "ComponentType", "JMS", "direction", "Sender"),
        channel("Salida", "ComponentType", "JMS", "direction", "Receiver"),
        channel("Web", "ComponentType", "HTTPS", "direction", "Sender"));

    assertThat(flow.check(DesignRules.JMS_RETRY_WITHOUT_LIMIT))
        .containsExactly(flow.at("JmsRetryWithoutLimit", "name=\"Entrada\""));
    assertThat(flow.messages().get(0)).contains("SAPJMSRetries");
  }

  @Test
  public void theRetriesMayBeReadInTheDesignOrInAScript() throws IOException {
    flow.with(
        channel("Entrada", "ComponentType", "JMS", "direction", "Sender"),
        step("Ruta", "expression", "${header.SAPJMSRetries} > 5"));
    assertThat(flow.check(DesignRules.JMS_RETRY_WITHOUT_LIMIT)).isEmpty();

    TestFlow other =
        new TestFlow(temp.newFolder())
            .script("tope.groovy", "def veces = message.getHeader('SAPJMSRetries', Integer)")
            .with(channel("Entrada", "ComponentType", "JMS", "direction", "Sender"));
    assertThat(other.check(DesignRules.JMS_RETRY_WITHOUT_LIMIT)).isEmpty();
  }

  @Test
  public void successFactorsIsNotCalledWithUserAndPassword() throws IOException {
    flow.with(
        channel(
            "Personal",
            "ComponentType",
            "SuccessFactors",
            "direction",
            "Receiver",
            "authenticationMethod",
            "Basic"),
        channel(
            "Personal con OAuth",
            "ComponentType",
            "SuccessFactors",
            "direction",
            "Receiver",
            "authenticationMethod",
            "OAuth2SAMLBearerAssertion"),
        channel(
            "ERP",
            "ComponentType",
            "SOAP",
            "direction",
            "Receiver",
            "authentication",
            "Basic",
            "authorName",
            "Basic"),
        channel(
            "Entrada", "ComponentType", "HTTPS", "direction", "Sender", "senderAuthType", "Basic"));

    assertThat(flow.check(DesignRules.SUCCESSFACTORS_BASIC))
        .containsExactly(flow.at("SuccessFactorsBasicAuthentication", "<value>Basic</value>"));
    assertThat(flow.check(DesignRules.BASIC_AUTHENTICATION))
        .containsExactly(
            flow.at("BasicAuthentication", "<value>Basic</value>"),
            "BasicAuthentication " + (flow.lineOf("<key>authentication</key>") + 1));
  }

  @Test
  public void anEmailAddressIsNotWrittenInTheDesign() throws IOException {
    flow.with(
        channel(
            "Aviso",
            "ComponentType",
            "Mail",
            "from",
            "alertas@empresa.test",
            "to",
            "{{correoAlertas}}",
            "cc",
            "${property.copia}",
            "subject",
            "Aviso para soporte@empresa.test"),
        step(
            "Destinatarios",
            "propertyTable",
            row("destinatario", "constant", "soporte@empresa.test")
                + row("remitente", "expression", "${header.remitente}")));

    assertThat(flow.check(DesignRules.FIXED_EMAIL_ADDRESS))
        .containsExactly(
            flow.at("FixedEmailAddress", "<value>alertas@empresa.test</value>"),
            "FixedEmailAddress " + (flow.lineOf("<key>propertyTable</key>") + 1));
    assertThat(flow.messages())
        .containsExactly(
            "«Aviso»: la propiedad from tiene escrita una dirección de correo. Use un parámetro"
                + " externalizado: los destinatarios cambian con el ambiente y con las"
                + " personas.",
            "«Destinatarios»: la propiedad destinatario tiene escrita una dirección de correo."
                + " Use un parámetro externalizado: los destinatarios cambian con el ambiente y"
                + " con las personas.");
  }

  @Test
  public void theScheduleOfATimerIsAParameter() throws IOException {
    flow.with(
        named(
            "process",
            "Principal",
            named(
                "startEvent",
                "Cada hora",
                named("timerEventDefinition", "", properties("scheduleKey", "0 0 0/1 ? * * *"))),
            named(
                "startEvent",
                "Configurable",
                named("timerEventDefinition", "", properties("scheduleKey", "{{horario}}")))));

    assertThat(flow.check(DesignRules.FIXED_TIMER_SCHEDULE))
        .containsExactly(flow.at("FixedTimerSchedule", "<value>0 0 0/1 ? * * *</value>"));
    assertThat(flow.messages().get(0)).startsWith("«Cada hora»: el horario del temporizador");
  }

  @Test
  public void aSplitterDoesNotSendRecordByRecord() throws IOException {
    flow.with(
        step("Uno por uno", "activityType", "Splitter", "grouping", "1"),
        step("Sin agrupar", "activityType", "Splitter"),
        step("En lotes", "activityType", "Splitter", "grouping", "100"),
        step("Configurable", "activityType", "Splitter", "grouping", "{{tamanoLote}}"),
        step("No divide", "activityType", "Enricher", "grouping", "1"));

    assertThat(flow.check(DesignRules.SPLITTER_ONE_BY_ONE))
        .containsExactly(
            flow.at("SplitterOneByOne", "<value>1</value>"),
            flow.at("SplitterOneByOne", "name=\"Sin agrupar\""));
  }

  @Test
  public void aStatementThatReceivesDataWhereAValueGoesIsToBeReviewed() throws IOException {
    flow.with(
        step(
            "Consulta",
            "wrapContent",
            "select * from pedidos where id = '${property.id}' and estado = ${header.estado}"),
        step("Tabla por parámetro", "wrapContent", "select * from ${property.tabla}"),
        step("Orden por parámetro", "wrapContent", "select * from pedidos order by ${header.o}"),
        step("Fija", "wrapContent", "select * from pedidos where estado = 'A'"),
        step("No es SQL", "wrapContent", "Pedido ${property.id} recibido"));

    assertThat(flow.check(DesignRules.SQL_BUILT_WITH_DATA))
        .containsExactly(flow.at("SqlBuiltWithData", "<value>select * from pedidos where id"));
    assertThat(flow.messages())
        .containsExactly(
            "«Consulta»: la sentencia SQL de la propiedad wrapContent recibe 2 datos pegados en"
                + " el texto. Compruebe que cada dato se valida antes de llegar aquí.");
  }

  @Test
  public void aSecretDoesNotTravelInAnAddress() throws IOException {
    flow.with(
        channel("Con clave", "httpAddressWithoutQuery", "https://api.empresa.test/v1?api_key=x1"),
        channel("En la consulta", "httpAddressQuery", "pagina=1&token={{valor}}"),
        channel("Con usuario", "address", "sftp://usuario:clave@archivos.empresa.test/entrada"),
        channel("Sin secreto", "httpAddressWithoutQuery", "https://api.empresa.test/v1?pagina=1"),
        step("Formulario", "wrapContent", "grant_type=client_credentials&client_secret=abc"));

    assertThat(flow.check(DesignRules.SECRET_IN_ADDRESS))
        .containsExactly(
            flow.at("SecretInAddress", "?api_key=x1"),
            flow.at("SecretInAddress", "pagina=1&amp;token="),
            flow.at("SecretInAddress", "sftp://usuario"));
    assertThat(flow.messages())
        .noneMatch(message -> message.contains("x1") || message.contains("clave@"))
        .anyMatch(message -> message.contains("pasa el secreto api_key como parámetro"));
  }

  @Test
  public void aSecretIsNotKeptInAParameterOfTheFlow() throws IOException {
    flow.with(
        channel("Tienda", "clave", "{{clientSecret}}", "otra", "{{clientSecret}}"),
        channel("Con alias", "credentialName", "{{credTienda}}", "ruta", "{{tokenUrl}}"),
        step(
            "Cabeceras",
            "headerTable",
            row("Authorization", "constant", "Bearer {{valorCabecera}}")
                + row("Accept", "constant", "{{formato}}")));

    assertThat(flow.check(DesignRules.SECRET_IN_PARAMETER))
        .containsExactly(
            flow.at("SecretInParameter", "<value>{{clientSecret}}</value>"),
            "SecretInParameter " + (flow.lineOf("<key>headerTable</key>") + 1));
    assertThat(flow.messages().get(0))
        .startsWith("«Tienda»: el parámetro externalizado clientSecret guarda un secreto");
    assertThat(flow.messages().get(1))
        .startsWith(
            "«Cabeceras»: la cabecera Authorization recibe el parámetro externalizado"
                + " valorCabecera, que guarda un secreto");
  }

  @Test
  public void theWordsThatNameASecretAreAParameterOfTheRules() throws IOException {
    flow.with(
        channel("Tienda", "clave", "{{llaveTienda}}"),
        channel("Con clave", "httpAddressWithoutQuery", "https://api.empresa.test/v1?llave=x1"));

    assertThat(
            flow.check(
                TestFlow.rule(DesignRules.SECRET_IN_PARAMETER)
                    .setParam(IflowRulesDefinition.SECRET_WORDS, "llave")))
        .hasSize(1);
    assertThat(
            flow.check(
                TestFlow.rule(DesignRules.SECRET_IN_ADDRESS)
                    .setParam(IflowRulesDefinition.SECRET_WORDS, "llave")))
        .hasSize(1);
    assertThat(flow.check(DesignRules.SECRET_IN_PARAMETER, DesignRules.SECRET_IN_ADDRESS))
        .isEmpty();
  }

  @Test
  public void theScriptsOfAFlowAreGroovy() throws IOException {
    flow.with(
        step("En JavaScript", "activityType", "Script", "script", "calcular.js"),
        step("En Groovy", "activityType", "Script", "script", "calcular.groovy"),
        step("Otro paso", "activityType", "Mapping", "script", "mapa.js"));

    assertThat(flow.check(DesignRules.SCRIPT_LANGUAGE))
        .containsExactly(flow.at("ScriptLanguage", "<value>calcular.js</value>"));
    assertThat(
            flow.check(
                TestFlow.rule(DesignRules.SCRIPT_LANGUAGE)
                    .setParam(DesignRules.ALLOWED_EXTENSIONS, "groovy, JS")))
        .isEmpty();
  }

  @Test
  public void aFlowHasADescription() throws IOException {
    flow.description("").with(named("process", "Principal"));
    assertThat(flow.check(DesignRules.MISSING_DESCRIPTION)).containsExactly("MissingDescription 0");
    assertThat(flow.messages().get(0)).startsWith("El iFlow no tiene descripción.");

    flow.description("Envía los pedidos de la tienda al ERP.");
    assertThat(flow.check(DesignRules.MISSING_DESCRIPTION)).isEmpty();

    TestFlow withoutTheFile = new TestFlow(temp.newFolder()).with(named("process", "Principal"));
    assertThat(withoutTheFile.check(DesignRules.MISSING_DESCRIPTION)).isEmpty();
  }

  @Test
  public void aFlowMadeByTheRulesRaisesNothing() throws IOException {
    flow.name("IF_ASYNC_TIENDA_ERP_PEDIDOS")
        .description("Recibe los pedidos de la tienda y los crea en el ERP.")
        .script(
            "tope.groovy",
            "def veces = message.getHeader('SAPJMSRetries', Integer)",
            "return message")
        .with(
            named(
                "collaboration",
                "Default Collaboration",
                element("participant", "ifl:type=\"EndpointSender\" name=\"OP_TIENDA\""),
                channel(
                    "HTTPS_SND_Pedidos",
                    "ComponentType",
                    "HTTPS",
                    "direction",
                    "Sender",
                    "urlPath",
                    "/pkg-tienda-erp-ventas/if-async-tienda-erp-pedidos",
                    "userRole",
                    "TIENDA.send"),
                channel(
                    "JMS_SND_Pedidos",
                    "ComponentType",
                    "JMS",
                    "direction",
                    "Sender",
                    "QueueName_inbound",
                    "JMS_IF_ASYNC_TIENDA_ERP_PEDIDOS"),
                channel(
                    "HTTP_RCV_CrearPedido",
                    "ComponentType",
                    "HTTP",
                    "direction",
                    "Receiver",
                    "httpAddressWithoutQuery",
                    "{{urlErp}}/pedidos",
                    "authenticationMethod",
                    "OAuth2ClientCredentials",
                    "credentialName",
                    "{{credErpPedidos}}")),
            named(
                "process",
                "Integration Process",
                MAIN,
                step("Tope", "activityType", "Script", "script", "tope.groovy"),
                step("Lotes", "activityType", "Splitter", "grouping", "{{tamanoLote}}"),
                named("subProcess", "Errores", ERROR_START, ERROR_END)));

    assertThat(flow.check(IflowRulesDefinition.defaultProfileKeys().toArray(String[]::new)))
        .isEmpty();
  }
}
