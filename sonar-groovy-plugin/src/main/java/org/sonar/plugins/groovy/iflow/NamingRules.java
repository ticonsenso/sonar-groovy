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

import java.util.List;
import org.sonar.api.rule.Severity;
import org.sonar.api.rules.RuleType;
import org.sonar.api.server.rule.RulesDefinition.NewRepository;
import org.sonar.api.server.rule.RulesDefinition.NewRule;

/**
 * The rules about names: the one of the flow, the address it is called at, its parameters, its
 * roles, its queues and the elements of its design. Every format is a parameter of its rule.
 */
final class NamingRules {

  static final String IFLOW_NAME = "IflowName";
  static final String ENVIRONMENT_IN_IFLOW_NAME = "EnvironmentInIflowName";
  static final String ENDPOINT_PATH = "EndpointPath";
  static final String CREDENTIAL_PARAMETER_NAME = "CredentialParameterName";
  static final String PARAMETER_NAME = "ParameterName";
  static final String SENDER_ROLE_NAME = "SenderRoleName";
  static final String JMS_QUEUE_NAME = "JmsQueueName";
  static final String CHANNEL_NAME = "ChannelName";
  static final String PARTICIPANT_NAME = "ParticipantName";
  static final String MAPPING_NAME = "MappingName";
  static final String HEADER_OR_PROPERTY_NAME = "HeaderOrPropertyName";

  static final String FORMAT = "format";
  static final String MAXIMUM_LENGTH = "maximumLength";
  static final String ENVIRONMENTS = "environments";
  static final String IGNORED_NAMES = "ignoredNames";

  static final String CAMEL_CASE = "[a-z][a-z0-9]*([A-Z][a-z0-9]*)*";
  static final String DEFAULT_IFLOW_NAME = "IF_(SYNC|ASYNC)_[A-Z0-9]+(_[A-Z0-9]+)+";
  static final int DEFAULT_IFLOW_NAME_LENGTH = 120;
  static final String DEFAULT_NAME_ENVIRONMENTS = "QA,QAS,PRD";
  static final String DEFAULT_ENDPOINT_PATH = "/[a-z0-9-]+(/[a-z0-9-]+)+(/\\*)?";
  static final String DEFAULT_PATH_ENVIRONMENTS = "qa,qas,prd,dev,cer";
  static final String DEFAULT_CREDENTIAL_PARAMETER = "(cred|jdbc)[A-Z][A-Za-z0-9]*";
  static final String DEFAULT_SENDER_ROLE = "[A-Za-z0-9_]+\\.send";
  static final String DEFAULT_JMS_QUEUE = "JMS_[A-Za-z0-9_]+";
  static final int DEFAULT_JMS_QUEUE_LENGTH = 80;
  static final String DEFAULT_CHANNEL_NAME = "[A-Za-z0-9]+_(SND|RCV)_\\w+";
  static final String DEFAULT_PARTICIPANT_NAME = "(OP|B2B|CP)_\\w+";
  static final String DEFAULT_MAPPING_NAME = "(MM|XSL)_\\w+_to_\\w+";

  /** Names that are not the flow's own: the ones of the platform and the headers of HTTP. */
  static final String DEFAULT_IGNORED_NAMES =
      "(SAP|Camel).*|.*-.*|Authorization|Accept|SOAPAction|Cookie";

  private static final String TAG = "convention";
  private static final String FORMAT_DESCRIPTION = "Expresión regular que el nombre debe cumplir.";
  private static final String KEPT =
      "<p>Los nombres que ya están en uso en el tenant no se cambian por esta regla: cambiar un"
          + " nombre rompe a quien lo usa. Aplíquela a lo nuevo y acepte el issue en lo"
          + " existente.</p>";

  private NamingRules() {}

  static List<String> keys() {
    return List.of(
        IFLOW_NAME,
        ENVIRONMENT_IN_IFLOW_NAME,
        ENDPOINT_PATH,
        CREDENTIAL_PARAMETER_NAME,
        PARAMETER_NAME,
        SENDER_ROLE_NAME,
        JMS_QUEUE_NAME,
        CHANNEL_NAME,
        PARTICIPANT_NAME,
        MAPPING_NAME,
        HEADER_OR_PROPERTY_NAME);
  }

  /**
   * The names that matter outside the flow: the ones someone calls, configures or grants. The names
   * of the elements inside the design are left to whoever wants to adopt that convention.
   */
  static List<String> defaultProfileKeys() {
    return List.of(
        IFLOW_NAME,
        ENVIRONMENT_IN_IFLOW_NAME,
        ENDPOINT_PATH,
        CREDENTIAL_PARAMETER_NAME,
        PARAMETER_NAME,
        SENDER_ROLE_NAME,
        JMS_QUEUE_NAME);
  }

  static void define(NewRepository repository) {
    defineIflowName(repository);
    defineEndpointPath(repository);
    defineParameters(repository);
    defineRoleAndQueue(repository);
    defineDesignElements(repository);
  }

  private static NewRule rule(NewRepository repository, String key, String name) {
    return IflowRulesDefinition.rule(repository, key)
        .setName(name)
        .setType(RuleType.CODE_SMELL)
        .setSeverity(Severity.MINOR)
        .addTags(TAG);
  }

  private static void format(NewRule rule, String defaultValue) {
    rule.createParam(FORMAT).setDefaultValue(defaultValue).setDescription(FORMAT_DESCRIPTION);
  }

  private static void defineIflowName(NewRepository repository) {
    NewRule name = rule(repository, IFLOW_NAME, "El nombre del iFlow debe seguir el formato");
    format(name, DEFAULT_IFLOW_NAME);
    name.createParam(MAXIMUM_LENGTH)
        .setDefaultValue(String.valueOf(DEFAULT_IFLOW_NAME_LENGTH))
        .setDescription("Cantidad máxima de caracteres del nombre.");
    RuleTexts.describe(
        name,
        "<p>El nombre es lo único que se ve del iFlow en el monitor, en los transportes y en"
            + " los avisos. Con un formato común dice sin abrirlo si es síncrono o asíncrono,"
            + " de qué sistema sale, a cuál llega y qué proceso atiende.</p>"
            + "<p>El nombre se lee de <code>Bundle-Name</code>, en"
            + " <code>META-INF/MANIFEST.MF</code>.</p>",
        "<p>Nombre el iFlow"
            + " <code>IF_&lt;SYNC o ASYNC&gt;_&lt;ORIGEN&gt;_&lt;DESTINO&gt;_&lt;PROCESO&gt;</code>,"
            + " en mayúsculas, por ejemplo <code>IF_SYNC_ERP_TIENDA_PEDIDOS</code>.</p>"
            + KEPT);
    NewRule environment =
        rule(
            repository,
            ENVIRONMENT_IN_IFLOW_NAME,
            "El nombre del iFlow no debe llevar el ambiente");
    environment
        .createParam(ENVIRONMENTS)
        .setDefaultValue(DEFAULT_NAME_ENVIRONMENTS)
        .setDescription("Ambientes que el nombre no debe llevar al final, separados por comas.");
    RuleTexts.describe(
        environment,
        "<p>El mismo iFlow se transporta de un ambiente al siguiente. Si el nombre dice"
            + " <code>_QA</code>, el iFlow que llega a producción se llama como el de pruebas, o"
            + " hay que crear otro distinto y deja de ser el que se probó.</p>",
        "<p>Quite el ambiente del nombre. El ambiente lo dice el tenant donde está"
            + " desplegado.</p>"
            + KEPT);
  }

  private static void defineEndpointPath(NewRepository repository) {
    NewRule path =
        rule(repository, ENDPOINT_PATH, "La dirección de entrada HTTPS debe seguir el formato");
    format(path, DEFAULT_ENDPOINT_PATH);
    path.createParam(ENVIRONMENTS)
        .setDefaultValue(DEFAULT_PATH_ENVIRONMENTS)
        .setDescription("Ambientes que la dirección no debe nombrar, separados por comas.");
    RuleTexts.describe(
        path,
        "<p>La dirección de entrada es parte del contrato con quien llama: aparece en su"
            + " configuración y en la documentación. Con mayúsculas, guiones bajos o el"
            + " ambiente dentro, la misma integración tiene una dirección distinta en cada"
            + " ambiente y quien llama no puede cambiar solo el host.</p>",
        "<p>Use <code>/&lt;paquete&gt;/&lt;iflow&gt;[/&lt;recurso&gt;]</code>, en minúsculas y"
            + " con guiones, sin el ambiente, por ejemplo"
            + " <code>/pkg-erp-tienda-ventas/if-sync-erp-tienda-pedidos/estados</code>.</p>"
            + KEPT);
  }

  private static void defineParameters(NewRepository repository) {
    NewRule credential =
        rule(
            repository,
            CREDENTIAL_PARAMETER_NAME,
            "El parámetro de un alias debe llamarse cred… o jdbc…");
    format(credential, DEFAULT_CREDENTIAL_PARAMETER);
    credential
        .createParam(IflowRulesDefinition.CREDENTIAL_PROPERTIES)
        .setDefaultValue(IflowRulesDefinition.DEFAULT_CREDENTIAL_PROPERTIES)
        .setDescription(
            "Expresión regular de las propiedades que guardan el nombre de una credencial o de"
                + " un origen de datos.");
    RuleTexts.describe(
        credential,
        "<p>Al configurar el iFlow en un ambiente, el nombre del parámetro es lo único que dice"
            + " qué hay que escribir en él. Un parámetro llamado <code>credTiendaPedidos</code>"
            + " pide el alias de una credencial; uno llamado <code>USER</code> no dice si pide"
            + " un usuario, un alias o un nombre.</p>",
        "<p>Nombre el parámetro <code>cred&lt;Sistema&gt;&lt;Uso&gt;</code> si guarda el alias"
            + " de una credencial y <code>jdbc&lt;Base&gt;</code> si guarda el de un origen de"
            + " datos, por ejemplo <code>credTiendaPedidos</code> y"
            + " <code>jdbcVentas</code>.</p>"
            + KEPT);
    NewRule parameter =
        rule(repository, PARAMETER_NAME, "Los parámetros externalizados van en camelCase");
    format(parameter, CAMEL_CASE);
    RuleTexts.describe(
        parameter,
        "<p>Los parámetros externalizados de todos los iFlows se configuran en la misma"
            + " pantalla, uno debajo de otro. Con un solo estilo de nombre se leen y se"
            + " comparan entre ambientes sin errores de tipeo.</p>"
            + "<p>No se reporta aquí el parámetro de un alias, que tiene su propia regla.</p>",
        "<p>Nombre el parámetro en camelCase, por ejemplo <code>urlDestino</code>.</p>" + KEPT);
  }

  private static void defineRoleAndQueue(NewRepository repository) {
    NewRule role =
        rule(repository, SENDER_ROLE_NAME, "El rol del canal emisor debe llamarse <SISTEMA>.send");
    format(role, DEFAULT_SENDER_ROLE);
    RuleTexts.describe(
        role,
        "<p>El rol es lo que se le concede al sistema que llama. Con el nombre del sistema"
            + " dentro, la lista de roles del tenant dice a quién autoriza cada uno.</p>",
        "<p>Nombre el rol <code>&lt;SISTEMA&gt;.send</code>, solo con letras, números, guion"
            + " bajo y punto, por ejemplo <code>TIENDA.send</code>.</p>"
            + KEPT);
    NewRule queue = rule(repository, JMS_QUEUE_NAME, "La cola JMS debe llamarse JMS_…");
    format(queue, DEFAULT_JMS_QUEUE);
    queue
        .createParam(MAXIMUM_LENGTH)
        .setDefaultValue(String.valueOf(DEFAULT_JMS_QUEUE_LENGTH))
        .setDescription("Cantidad máxima de caracteres del nombre.");
    RuleTexts.describe(
        queue,
        "<p>Las colas de todos los iFlows están juntas en el monitor de colas. Con el"
            + " identificador del iFlow que escribe en ella, el nombre dice de quién son los"
            + " mensajes que se acumulan.</p>",
        "<p>Nombre la cola <code>JMS_&lt;ID del iFlow que envía el mensaje&gt;</code>, solo con"
            + " letras, números y guion bajo.</p>"
            + KEPT);
  }

  private static void defineDesignElements(NewRepository repository) {
    String notDefault =
        "<p>Esta regla no está en el perfil por defecto: es una convención recomendada para"
            + " los elementos internos del diseño.</p>";
    NewRule channel =
        rule(repository, CHANNEL_NAME, "El canal debería llamarse <Protocolo>_<SND o RCV>_…");
    format(channel, DEFAULT_CHANNEL_NAME);
    RuleTexts.describe(
        channel,
        "<p>El nombre del canal aparece en el monitor y en los errores. Con el protocolo, el"
            + " sentido y la operación dentro, el error dice qué llamada falló.</p>"
            + notDefault,
        "<p>Nombre el canal <code>&lt;Protocolo&gt;_&lt;SND o RCV&gt;_&lt;Operación&gt;</code>,"
            + " por ejemplo <code>HTTP_RCV_PurchaseOrderCreate</code>.</p>");
    NewRule participant =
        rule(repository, PARTICIPANT_NAME, "El participante debería llamarse OP_, B2B_ o CP_…");
    format(participant, DEFAULT_PARTICIPANT_NAME);
    RuleTexts.describe(
        participant,
        "<p>El nombre del participante dice qué sistema hay en cada extremo del diseño. Con el"
            + " nombre que pone el editor (<code>Sender</code>, <code>Receiver1</code>) hay que"
            + " abrir el canal para saberlo.</p>"
            + notDefault,
        "<p>Nombre el participante <code>&lt;OP, B2B o CP&gt;_&lt;APLICACION&gt;</code>, por"
            + " ejemplo <code>OP_ERP</code>.</p>");
    NewRule mapping = rule(repository, MAPPING_NAME, "El mapeo debería llamarse MM_ o XSL_…");
    format(mapping, DEFAULT_MAPPING_NAME);
    RuleTexts.describe(
        mapping,
        "<p>El nombre del mapeo dice de qué formato a qué formato convierte sin abrirlo.</p>"
            + notDefault,
        "<p>Nombre el mapeo <code>&lt;MM o XSL&gt;_&lt;Origen&gt;_to_&lt;Destino&gt;</code>.</p>");
    NewRule header =
        rule(
            repository,
            HEADER_OR_PROPERTY_NAME,
            "Las cabeceras y propiedades propias deberían ir en camelCase");
    format(header, CAMEL_CASE);
    header
        .createParam(IGNORED_NAMES)
        .setDefaultValue(DEFAULT_IGNORED_NAMES)
        .setDescription(
            "Expresión regular de los nombres que no son propios: los de la plataforma y las"
                + " cabeceras de HTTP.");
    RuleTexts.describe(
        header,
        "<p>Las cabeceras y propiedades que crea el iFlow se leen por su nombre en otros pasos"
            + " y en los scripts. Con un solo estilo no hay que recordar cómo se escribió cada"
            + " una.</p>"
            + notDefault,
        "<p>Nombre la cabecera o la propiedad en camelCase, por ejemplo"
            + " <code>messageID</code>.</p>");
  }
}
