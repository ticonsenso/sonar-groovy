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

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.sonar.plugins.groovy.iflow.DesignModel.Node;
import org.sonar.plugins.groovy.iflow.DesignModel.Value;

/**
 * Checks how a flow behaves, as far as its design tells: how it ends when it fails, how it retries,
 * how it authenticates, and what it carries written that is data of one environment or a secret.
 */
final class DesignChecks {

  static final String ACTIVITY = "activityType";
  static final String COMPONENT = "ComponentType";
  static final String DIRECTION = "direction";
  static final String SENDER = "Sender";
  static final String RECEIVER = "Receiver";
  static final String SCRIPT = "Script";

  /** The property of the exchange that gives a message a status of its own in the monitor. */
  static final String CUSTOM_STATUS = "SAP_MessageProcessingLogCustomStatus";

  /** The header where the JMS adapter counts how many times a message was retried. */
  static final String JMS_RETRIES = "SAPJMSRetries";

  static final Pattern PARAMETER = Pattern.compile("\\{\\{([^{}]+)}}");

  private static final String MAIN_PROCESS = "cname::IntegrationProcess";
  private static final String VARIANT = "cmdVariantUri";
  private static final String SCHEDULE = "scheduleKey";
  private static final String GROUPING = "grouping";
  private static final String SCRIPT_FILE = "script";
  private static final List<String> MAIL_ADDRESSES = List.of("from", "to", "cc", "bcc");
  private static final Pattern AUTHENTICATION = Pattern.compile("(?i)(?!.*author).*auth.*");
  private static final Pattern BASIC = Pattern.compile("(?i).*basic.*");
  private static final Pattern SUCCESSFACTORS = Pattern.compile("(?i).*successfactors.*");
  private static final Pattern QUERY = Pattern.compile("(?i).*query.*");
  private static final String EXPRESSION = "${";

  private final DesignModel design;
  private final Artifact artifact;
  private final Findings findings;

  DesignChecks(DesignModel design, Artifact artifact, Findings findings) {
    this.design = design;
    this.artifact = artifact;
    this.findings = findings;
  }

  void run() {
    checkExceptionSubprocesses();
    checkJmsRetries();
    checkAuthentication();
    checkEmailAddresses();
    checkTimers();
    checkSplitters();
    checkSql();
    checkSecretsInAddresses();
    checkSecretsInParameters();
    checkScriptLanguage();
    checkDescription();
  }

  static boolean isStep(Node node, String activity) {
    return activity.equals(node.property(ACTIVITY));
  }

  private void checkExceptionSubprocesses() {
    for (Node process : design.nodes(DesignModel.PROCESS)) {
      List<Node> handlers =
          process.children(DesignModel.SUB_PROCESS).stream()
              .filter(DesignChecks::isExceptionSubprocess)
              .toList();
      if (handlers.isEmpty() && isMain(process)) {
        findings.add(
            DesignRules.MISSING_EXCEPTION_SUBPROCESS,
            process,
            process.line(),
            "el proceso no tiene un subproceso de excepción. Un error que no se captura no deja"
                + " registro propio ni aviso.");
      }
      for (Node handler : handlers) {
        if (endsAsCompleted(handler) && knowsTheScripts() && !mentions(CUSTOM_STATUS)) {
          findings.add(
              DesignRules.EXCEPTION_SUBPROCESS_STATUS,
              handler,
              handler.line(),
              "el subproceso de excepción termina con un fin normal y nada le da al mensaje un"
                  + " estado propio: el mensaje que falla queda como Completed. Termine con"
                  + " Error End o defina "
                  + CUSTOM_STATUS
                  + ".");
        }
      }
    }
  }

  /** A process that starts the flow, and not one that another process calls. */
  private static boolean isMain(Node process) {
    String variant = process.property(VARIANT);
    if (!variant.isEmpty()) {
      return variant.contains(MAIN_PROCESS);
    }
    return process.children(DesignModel.START_EVENT).stream()
        .anyMatch(
            start ->
                start.hasChild(DesignModel.MESSAGE_DEFINITION)
                    || start.hasChild(DesignModel.TIMER_DEFINITION));
  }

  private static boolean isExceptionSubprocess(Node subprocess) {
    return subprocess.children(DesignModel.START_EVENT).stream()
        .anyMatch(start -> start.hasChild(DesignModel.ERROR_DEFINITION));
  }

  /** An end that is neither an error nor an escalation leaves the message as completed. */
  private static boolean endsAsCompleted(Node subprocess) {
    return subprocess.children(DesignModel.END_EVENT).stream()
        .anyMatch(
            end ->
                !end.hasChild(DesignModel.ERROR_DEFINITION)
                    && !end.hasChild(DesignModel.ESCALATION_DEFINITION));
  }

  /** What a script does is known when the scripts were read or the flow has no script step. */
  private boolean knowsTheScripts() {
    return artifact.hasScripts() || design.nodes().stream().noneMatch(node -> isStep(node, SCRIPT));
  }

  private boolean mentions(String text) {
    return design.mentions(text) || artifact.scriptsMention(text);
  }

  private void checkJmsRetries() {
    for (Node channel : design.nodes(DesignModel.CHANNEL)) {
      if ("JMS".equals(channel.property(COMPONENT))
          && SENDER.equals(channel.property(DIRECTION))
          && knowsTheScripts()
          && !mentions(JMS_RETRIES)) {
        findings.add(
            DesignRules.JMS_RETRY_WITHOUT_LIMIT,
            channel,
            channel.line(),
            "el iFlow lee de una cola JMS y no consulta "
                + JMS_RETRIES
                + ": nada pone tope a los reintentos de un mensaje que falla. Corte el"
                + " reintento al llegar a un máximo.");
      }
    }
  }

  private void checkAuthentication() {
    for (Node channel : design.nodes(DesignModel.CHANNEL)) {
      if (!RECEIVER.equals(channel.property(DIRECTION))) {
        continue;
      }
      for (Map.Entry<String, Value> property : channel.properties().entrySet()) {
        if (AUTHENTICATION.matcher(property.getKey()).matches()
            && BASIC.matcher(property.getValue().text()).matches()) {
          reportBasic(channel, property.getValue().line());
        }
      }
    }
  }

  private void reportBasic(Node channel, int line) {
    if (SUCCESSFACTORS.matcher(channel.property(COMPONENT)).matches()) {
      findings.add(
          DesignRules.SUCCESSFACTORS_BASIC,
          channel,
          line,
          "el canal llama a SuccessFactors con autenticación Basic, que SAP retira de sus APIs."
              + " Use OAuth2 con una credencial del tenant.");
    }
    findings.add(
        DesignRules.BASIC_AUTHENTICATION,
        channel,
        line,
        "el canal se autentica con usuario y contraseña (Basic). Entre sistemas se usa OAuth 2.0"
            + " con credenciales de cliente cuando el sistema destino lo admite.");
  }

  private void checkEmailAddresses() {
    String message =
        " tiene escrita una dirección de correo. Use un parámetro externalizado: los"
            + " destinatarios cambian con el ambiente y con las personas.";
    for (Node node : design.nodes()) {
      if ("Mail".equals(node.property(COMPONENT))) {
        for (String key : MAIL_ADDRESSES) {
          String value = node.property(key);
          if (IflowSensor.isFixed(value) && EmailAddresses.isIn(value)) {
            findings.add(
                DesignRules.FIXED_EMAIL_ADDRESS,
                node,
                node.lineOf(key),
                "la propiedad " + key + message);
          }
        }
      }
      for (String table : List.of(Tables.HEADERS, Tables.PROPERTIES)) {
        for (Map<String, String> row : Tables.rows(node.property(table))) {
          if (Tables.isConstant(row) && EmailAddresses.isIn(Tables.value(row))) {
            findings.add(
                DesignRules.FIXED_EMAIL_ADDRESS,
                node,
                node.lineOf(table),
                (Tables.HEADERS.equals(table) ? "la cabecera " : "la propiedad ")
                    + Tables.name(row)
                    + message);
          }
        }
      }
    }
  }

  private void checkTimers() {
    for (Node start : design.nodes(DesignModel.START_EVENT)) {
      for (Node timer : start.children(DesignModel.TIMER_DEFINITION)) {
        if (IflowSensor.isFixed(timer.property(SCHEDULE))) {
          findings.add(
              DesignRules.FIXED_TIMER_SCHEDULE,
              start,
              timer.lineOf(SCHEDULE),
              "el horario del temporizador está escrito en el diseño. Use un parámetro"
                  + " externalizado para poder cambiarlo o apagarlo en un ambiente sin editar"
                  + " el iFlow.");
        }
      }
    }
  }

  private void checkSplitters() {
    for (Node node : design.nodes()) {
      String grouping = node.property(GROUPING);
      if (node.property(ACTIVITY).contains("Splitter")
          && (grouping.isEmpty() || "1".equals(grouping))) {
        findings.add(
            DesignRules.SPLITTER_ONE_BY_ONE,
            node,
            node.lineOf(GROUPING),
            "el Splitter divide registro por registro. Si el receptor admite lotes, agrupe; si"
                + " no los admite, acepte este issue con el motivo.");
      }
    }
  }

  private void checkSql() {
    for (Node node : design.nodes()) {
      for (Map.Entry<String, Value> property : node.properties().entrySet()) {
        String text = property.getValue().text();
        if (text.contains(EXPRESSION) && SqlText.isStatement(text)) {
          int values = valuesPutIntoTheText(text);
          if (values > 0) {
            findings.add(
                DesignRules.SQL_BUILT_WITH_DATA,
                node,
                property.getValue().line(),
                "la sentencia SQL de la propiedad "
                    + property.getKey()
                    + " recibe "
                    + values
                    + (values == 1 ? " dato pegado" : " datos pegados")
                    + " en el texto. Compruebe que cada dato se valida antes de llegar aquí.");
          }
        }
      }
    }
  }

  /** How many expressions of the text stand where a value of the statement goes. */
  private static int valuesPutIntoTheText(String text) {
    int values = 0;
    for (int at = text.indexOf(EXPRESSION); at >= 0; at = text.indexOf(EXPRESSION, at + 1)) {
      if (SqlText.endsWhereAValueGoes(text.substring(0, at))) {
        values++;
      }
    }
    return values;
  }

  private void checkSecretsInAddresses() {
    if (!findings.isActive(DesignRules.SECRET_IN_ADDRESS)) {
      return;
    }
    Pattern words =
        SecretNames.words(
            findings.parameter(
                DesignRules.SECRET_IN_ADDRESS,
                IflowRulesDefinition.SECRET_WORDS,
                SecretNames.DEFAULT_WORDS));
    for (Node node : design.nodes()) {
      for (Map.Entry<String, Value> property : node.properties().entrySet()) {
        String text = property.getValue().text();
        String parameter =
            AddressSecrets.parameter(text, words, QUERY.matcher(property.getKey()).matches());
        if (parameter != null) {
          findings.add(
              DesignRules.SECRET_IN_ADDRESS,
              node,
              property.getValue().line(),
              "la propiedad "
                  + property.getKey()
                  + " pasa el secreto "
                  + parameter
                  + " como parámetro de la dirección, donde queda en registros y trazas."
                  + " Envíelo en una cabecera, con una credencial del tenant.");
        } else if (AddressSecrets.hasPassword(text)) {
          findings.add(
              DesignRules.SECRET_IN_ADDRESS,
              node,
              property.getValue().line(),
              "la propiedad "
                  + property.getKey()
                  + " lleva un usuario y una contraseña dentro de la dirección. Use una"
                  + " credencial del tenant en el adaptador.");
        }
      }
    }
  }

  private void checkSecretsInParameters() {
    if (!findings.isActive(DesignRules.SECRET_IN_PARAMETER)) {
      return;
    }
    Pattern words =
        SecretNames.words(
            findings.parameter(
                DesignRules.SECRET_IN_PARAMETER,
                IflowRulesDefinition.SECRET_WORDS,
                SecretNames.DEFAULT_WORDS));
    Set<String> reported = new HashSet<>();
    for (Node node : design.nodes()) {
      for (Map.Entry<String, Value> property : node.properties().entrySet()) {
        Value value = property.getValue();
        Matcher parameter = PARAMETER.matcher(value.text());
        while (parameter.find()) {
          String name = parameter.group(1).trim();
          if (SecretNames.isSecret(name, words) && reported.add(name)) {
            reportSecretParameter(node, value.line(), "el parámetro externalizado " + name);
          }
        }
        if (Tables.isTable(property.getKey())) {
          checkSecretRows(node, property.getKey(), value, words, reported);
        }
      }
    }
  }

  private void checkSecretRows(
      Node node, String table, Value value, Pattern words, Set<String> reported) {
    for (Map<String, String> row : Tables.rows(value.text())) {
      String name = Tables.name(row);
      Matcher parameter = PARAMETER.matcher(Tables.value(row));
      if (Tables.isConstant(row)
          && parameter.find()
          && ("Authorization".equalsIgnoreCase(name) || SecretNames.isSecret(name, words))
          && reported.add(parameter.group(1).trim())) {
        reportSecretParameter(
            node,
            value.line(),
            (Tables.HEADERS.equals(table) ? "la cabecera " : "la propiedad ")
                + name
                + " recibe el parámetro externalizado "
                + parameter.group(1).trim()
                + ", que");
      }
    }
  }

  private void reportSecretParameter(Node node, int line, String what) {
    findings.add(
        DesignRules.SECRET_IN_PARAMETER,
        node,
        line,
        what
            + " guarda un secreto: el valor de un parámetro externalizado queda en texto claro"
            + " en la configuración del iFlow. Guárdelo como credencial del tenant.");
  }

  private void checkScriptLanguage() {
    if (!findings.isActive(DesignRules.SCRIPT_LANGUAGE)) {
      return;
    }
    Set<String> allowed =
        Arrays.stream(
                findings
                    .parameter(
                        DesignRules.SCRIPT_LANGUAGE,
                        DesignRules.ALLOWED_EXTENSIONS,
                        DesignRules.DEFAULT_ALLOWED_EXTENSIONS)
                    .split(","))
            .map(extension -> extension.trim().toLowerCase(Locale.ROOT))
            .collect(Collectors.toSet());
    for (Node node : design.nodes()) {
      String file = node.property(SCRIPT_FILE);
      int dot = file.lastIndexOf('.');
      if (isStep(node, SCRIPT)
          && IflowSensor.isFixed(file)
          && dot >= 0
          && !allowed.contains(file.substring(dot + 1).toLowerCase(Locale.ROOT))) {
        findings.add(
            DesignRules.SCRIPT_LANGUAGE,
            node,
            node.lineOf(SCRIPT_FILE),
            "el paso usa un script que no es Groovy. Las reglas de scripts de este análisis"
                + " solo revisan Groovy: ese script queda sin revisar.");
      }
    }
  }

  private void checkDescription() {
    String description = artifact.description();
    if (description != null && description.isEmpty()) {
      findings.add(
          DesignRules.MISSING_DESCRIPTION,
          0,
          "El iFlow no tiene descripción. Describa qué hace y cuál es su alcance en la"
              + " Description del iFlow.");
    }
  }
}
