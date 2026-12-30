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

/** Checks the names of a flow and of the elements of its design against their formats. */
final class NamingChecks {

  private static final String PATH = "urlPath";
  private static final String ROLE = "userRole";
  private static final String MAPPING = "mappingname";
  private static final String CREATE = "Create";
  private static final Pattern QUEUE = Pattern.compile("(?i)queuename.*");
  private static final Pattern PATH_PARTS = Pattern.compile("[/_.-]");
  private static final Pattern ONE_PARAMETER = Pattern.compile("\\{\\{([^{}]+)}}");
  private static final Set<String> SYSTEMS = Set.of("EndpointSender", "EndpointRecevier");

  private final DesignModel design;
  private final Artifact artifact;
  private final Findings findings;

  NamingChecks(DesignModel design, Artifact artifact, Findings findings) {
    this.design = design;
    this.artifact = artifact;
    this.findings = findings;
  }

  void run() {
    checkIflowName();
    Set<String> aliases = checkCredentialParameters();
    checkParameters(aliases);
    for (Node channel : design.nodes(DesignModel.CHANNEL)) {
      checkEndpointPath(channel);
      checkSenderRole(channel);
      checkQueue(channel);
      checkName(
          channel,
          NamingRules.CHANNEL_NAME,
          NamingRules.DEFAULT_CHANNEL_NAME,
          "el nombre del canal no sigue el formato <Protocolo>_<SND o RCV>_<Operación>.");
    }
    for (Node participant : design.nodes(DesignModel.PARTICIPANT)) {
      if (SYSTEMS.contains(participant.attribute("type"))) {
        checkName(
            participant,
            NamingRules.PARTICIPANT_NAME,
            NamingRules.DEFAULT_PARTICIPANT_NAME,
            "el nombre del participante no sigue el formato <OP, B2B o CP>_<APLICACION>.");
      }
    }
    for (Node node : design.nodes()) {
      checkMapping(node);
      checkHeadersAndProperties(node);
    }
  }

  private static Set<String> list(String values, boolean upperCase) {
    return Arrays.stream(values.split(","))
        .map(String::trim)
        .filter(value -> !value.isEmpty())
        .map(value -> upperCase ? value.toUpperCase(Locale.ROOT) : value.toLowerCase(Locale.ROOT))
        .collect(Collectors.toSet());
  }

  private void checkIflowName() {
    String name = artifact.name();
    if (name == null || name.isEmpty()) {
      return;
    }
    Pattern format =
        findings.pattern(
            NamingRules.IFLOW_NAME, NamingRules.FORMAT, NamingRules.DEFAULT_IFLOW_NAME);
    int maximum =
        findings.number(
            NamingRules.IFLOW_NAME,
            NamingRules.MAXIMUM_LENGTH,
            NamingRules.DEFAULT_IFLOW_NAME_LENGTH);
    if (!format.matcher(name).matches()) {
      findings.add(
          NamingRules.IFLOW_NAME,
          0,
          "El nombre del iFlow no sigue el formato IF_<SYNC o ASYNC>_<ORIGEN>_<DESTINO>_<PROCESO>,"
              + " en mayúsculas.");
    } else if (name.length() > maximum) {
      findings.add(
          NamingRules.IFLOW_NAME,
          0,
          "El nombre del iFlow tiene "
              + name.length()
              + " caracteres; el máximo es "
              + maximum
              + ".");
    }
    String upper = name.toUpperCase(Locale.ROOT);
    for (String environment :
        list(
            findings.parameter(
                NamingRules.ENVIRONMENT_IN_IFLOW_NAME,
                NamingRules.ENVIRONMENTS,
                NamingRules.DEFAULT_NAME_ENVIRONMENTS),
            true)) {
      if (upper.endsWith("_" + environment)) {
        findings.add(
            NamingRules.ENVIRONMENT_IN_IFLOW_NAME,
            0,
            "El nombre del iFlow termina en _"
                + environment
                + ". El mismo iFlow se transporta a todos los ambientes: quite el ambiente del"
                + " nombre.");
      }
    }
  }

  /** Checks the parameters that hold an alias, and returns the names of all of them. */
  private Set<String> checkCredentialParameters() {
    Set<String> aliases = new HashSet<>();
    if (!findings.isActive(NamingRules.CREDENTIAL_PARAMETER_NAME)) {
      return aliases;
    }
    Pattern properties =
        findings.pattern(
            NamingRules.CREDENTIAL_PARAMETER_NAME,
            IflowRulesDefinition.CREDENTIAL_PROPERTIES,
            IflowRulesDefinition.DEFAULT_CREDENTIAL_PROPERTIES);
    Pattern format =
        findings.pattern(
            NamingRules.CREDENTIAL_PARAMETER_NAME,
            NamingRules.FORMAT,
            NamingRules.DEFAULT_CREDENTIAL_PARAMETER);
    for (Node node : design.nodes()) {
      for (Map.Entry<String, Value> property : node.properties().entrySet()) {
        Matcher parameter = ONE_PARAMETER.matcher(property.getValue().text().trim());
        if (properties.matcher(property.getKey()).matches() && parameter.matches()) {
          String name = parameter.group(1).trim();
          if (aliases.add(name) && !format.matcher(name).matches()) {
            findings.add(
                NamingRules.CREDENTIAL_PARAMETER_NAME,
                node,
                property.getValue().line(),
                "el parámetro "
                    + name
                    + " guarda el alias de una credencial o de un origen de datos y no se"
                    + " llama cred<Sistema><Uso> ni jdbc<Base>.");
          }
        }
      }
    }
    return aliases;
  }

  private void checkParameters(Set<String> aliases) {
    if (!findings.isActive(NamingRules.PARAMETER_NAME)) {
      return;
    }
    Pattern format =
        findings.pattern(NamingRules.PARAMETER_NAME, NamingRules.FORMAT, NamingRules.CAMEL_CASE);
    Set<String> seen = new HashSet<>(aliases);
    for (Node node : design.nodes()) {
      for (Value value : node.properties().values()) {
        Matcher parameter = DesignChecks.PARAMETER.matcher(value.text());
        while (parameter.find()) {
          String name = parameter.group(1).trim();
          if (seen.add(name) && !format.matcher(name).matches()) {
            findings.add(
                NamingRules.PARAMETER_NAME,
                node,
                value.line(),
                "el parámetro externalizado " + name + " no está en camelCase.");
          }
        }
      }
    }
  }

  private void checkEndpointPath(Node channel) {
    String path = channel.property(PATH);
    if (!findings.isActive(NamingRules.ENDPOINT_PATH)
        || !DesignChecks.SENDER.equals(channel.property(DesignChecks.DIRECTION))
        || !IflowSensor.isFixed(path)) {
      return;
    }
    Set<String> environments =
        list(
            findings.parameter(
                NamingRules.ENDPOINT_PATH,
                NamingRules.ENVIRONMENTS,
                NamingRules.DEFAULT_PATH_ENVIRONMENTS),
            false);
    Pattern format =
        findings.pattern(
            NamingRules.ENDPOINT_PATH, NamingRules.FORMAT, NamingRules.DEFAULT_ENDPOINT_PATH);
    List<String> parts = List.of(PATH_PARTS.split(path.toLowerCase(Locale.ROOT)));
    if (parts.stream().anyMatch(environments::contains)) {
      findings.add(
          NamingRules.ENDPOINT_PATH,
          channel,
          channel.lineOf(PATH),
          "la dirección de entrada nombra un ambiente. La misma dirección debe servir en todos:"
              + " el ambiente lo dice el host.");
    } else if (!format.matcher(path).matches()) {
      findings.add(
          NamingRules.ENDPOINT_PATH,
          channel,
          channel.lineOf(PATH),
          "la dirección de entrada no sigue el formato /<paquete>/<iflow>[/<recurso>], en"
              + " minúsculas y con guiones.");
    }
  }

  private void checkSenderRole(Node channel) {
    String role = channel.property(ROLE);
    if (DesignChecks.SENDER.equals(channel.property(DesignChecks.DIRECTION))
        && IflowSensor.isFixed(role)
        && !IflowSensor.DEFAULT_ROLE.equals(role)
        && !findings
            .pattern(
                NamingRules.SENDER_ROLE_NAME, NamingRules.FORMAT, NamingRules.DEFAULT_SENDER_ROLE)
            .matcher(role)
            .matches()) {
      findings.add(
          NamingRules.SENDER_ROLE_NAME,
          channel,
          channel.lineOf(ROLE),
          "el rol que exige el canal emisor no sigue el formato <SISTEMA>.send.");
    }
  }

  private void checkQueue(Node channel) {
    if (!findings.isActive(NamingRules.JMS_QUEUE_NAME)
        || !"JMS".equals(channel.property(DesignChecks.COMPONENT))) {
      return;
    }
    Pattern format =
        findings.pattern(
            NamingRules.JMS_QUEUE_NAME, NamingRules.FORMAT, NamingRules.DEFAULT_JMS_QUEUE);
    int maximum =
        findings.number(
            NamingRules.JMS_QUEUE_NAME,
            NamingRules.MAXIMUM_LENGTH,
            NamingRules.DEFAULT_JMS_QUEUE_LENGTH);
    for (Map.Entry<String, Value> property : channel.properties().entrySet()) {
      String queue = property.getValue().text().trim();
      if (QUEUE.matcher(property.getKey()).matches()
          && IflowSensor.isFixed(queue)
          && (!format.matcher(queue).matches() || queue.length() > maximum)) {
        findings.add(
            NamingRules.JMS_QUEUE_NAME,
            channel,
            property.getValue().line(),
            "el nombre de la cola no sigue el formato JMS_<ID del iFlow que envía el mensaje>,"
                + " con letras, números y guion bajo, hasta "
                + maximum
                + " caracteres.");
      }
    }
  }

  private void checkName(Node node, String rule, String defaultFormat, String message) {
    if (findings.isActive(rule)
        && !findings
            .pattern(rule, NamingRules.FORMAT, defaultFormat)
            .matcher(node.name())
            .matches()) {
      findings.add(rule, node, node.line(), message);
    }
  }

  private void checkMapping(Node node) {
    String name = node.property(MAPPING);
    if (DesignChecks.isStep(node, "Mapping")
        && IflowSensor.isFixed(name)
        && !findings
            .pattern(NamingRules.MAPPING_NAME, NamingRules.FORMAT, NamingRules.DEFAULT_MAPPING_NAME)
            .matcher(name)
            .matches()) {
      findings.add(
          NamingRules.MAPPING_NAME,
          node,
          node.lineOf(MAPPING),
          "el nombre del mapeo no sigue el formato <MM o XSL>_<Origen>_to_<Destino>.");
    }
  }

  private void checkHeadersAndProperties(Node node) {
    if (!findings.isActive(NamingRules.HEADER_OR_PROPERTY_NAME)) {
      return;
    }
    Pattern format =
        findings.pattern(
            NamingRules.HEADER_OR_PROPERTY_NAME, NamingRules.FORMAT, NamingRules.CAMEL_CASE);
    Pattern ignored =
        findings.pattern(
            NamingRules.HEADER_OR_PROPERTY_NAME,
            NamingRules.IGNORED_NAMES,
            NamingRules.DEFAULT_IGNORED_NAMES);
    for (String table : List.of(Tables.HEADERS, Tables.PROPERTIES)) {
      for (Map<String, String> row : Tables.rows(node.property(table))) {
        String name = Tables.name(row);
        if (CREATE.equalsIgnoreCase(row.get("Action"))
            && !name.isEmpty()
            && !ignored.matcher(name).matches()
            && !format.matcher(name).matches()) {
          findings.add(
              NamingRules.HEADER_OR_PROPERTY_NAME,
              node,
              node.lineOf(table),
              (Tables.HEADERS.equals(table) ? "la cabecera " : "la propiedad ")
                  + name
                  + " no está en camelCase.");
        }
      }
    }
  }
}
