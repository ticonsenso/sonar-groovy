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
import java.util.stream.Stream;
import org.sonar.api.rule.Severity;
import org.sonar.api.rules.RuleType;
import org.sonar.api.server.rule.RulesDefinition;

/**
 * The rules for the design of an integration flow: what its {@code .iflw} file and its WSDL files
 * carry written that belongs to one environment, how the flow behaves and how its parts are named.
 */
public class IflowRulesDefinition implements RulesDefinition {

  public static final String REPOSITORY_KEY = Iflow.KEY;
  public static final String REPOSITORY_NAME = "iFlow";

  public static final String WSDL_FIXED_ADDRESS = "WsdlFixedAddress";
  public static final String FIXED_ADDRESS = "FixedAddress";
  public static final String FIXED_CREDENTIAL_NAME = "FixedCredentialName";
  public static final String FIXED_LOCATION_ID = "FixedLocationId";
  public static final String DEFAULT_SENDER_ROLE = "DefaultSenderRole";
  public static final String FIXED_SECRET = "FixedSecret";

  public static final String IGNORED_HOSTS = "ignoredHosts";
  public static final String HOST_PROPERTIES = "hostProperties";
  public static final String CREDENTIAL_PROPERTIES = "credentialProperties";
  public static final String SECRET_WORDS = "secretWords";

  /** Properties whose value is a host with no scheme: the server of the mail adapter. */
  public static final String DEFAULT_HOST_PROPERTIES = "server";

  /** Properties that hold the name of a credential or of a data source. */
  public static final String DEFAULT_CREDENTIAL_PROPERTIES = "alias|.*[cC]redential.*[nN]ame";

  private static final String TAG = "iflow";
  private static final String EFFORT = "10min";
  private static final String IGNORED_HOSTS_DESCRIPTION =
      "Hosts que no nombran un sistema, separados por comas.";

  /** Keys of the rules about what belongs to one environment. */
  private static final List<String> PORTABILITY =
      List.of(
          WSDL_FIXED_ADDRESS,
          FIXED_ADDRESS,
          FIXED_CREDENTIAL_NAME,
          FIXED_LOCATION_ID,
          DEFAULT_SENDER_ROLE,
          FIXED_SECRET);

  /** Keys of the rules, in the order they are defined. */
  public static List<String> keys() {
    return Stream.of(PORTABILITY, DesignRules.keys(), NamingRules.keys())
        .flatMap(List::stream)
        .toList();
  }

  /** Keys of the rules that the default profile activates. */
  public static List<String> defaultProfileKeys() {
    return Stream.of(
            PORTABILITY, DesignRules.defaultProfileKeys(), NamingRules.defaultProfileKeys())
        .flatMap(List::stream)
        .toList();
  }

  @Override
  public void define(Context context) {
    NewRepository repository =
        context.createRepository(REPOSITORY_KEY, Iflow.KEY).setName(REPOSITORY_NAME);
    defineWsdlFixedAddress(repository);
    defineFixedAddress(repository);
    defineFixedCredentialName(repository);
    defineFixedLocationId(repository);
    defineDefaultSenderRole(repository);
    defineFixedSecret(repository);
    DesignRules.define(repository);
    NamingRules.define(repository);
    repository.done();
  }

  private static void defineWsdlFixedAddress(NewRepository repository) {
    NewRule rule =
        rule(repository, WSDL_FIXED_ADDRESS)
            .setName("Un WSDL no debe traer escrita la dirección de un sistema")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR);
    rule.createParam(IGNORED_HOSTS)
        .setDefaultValue(Addresses.DEFAULT_IGNORED_HOSTS)
        .setDescription(IGNORED_HOSTS_DESCRIPTION);
    RuleTexts.describe(
        rule,
        "<p>El WSDL viaja dentro del iFlow y llega igual a todos los ambientes. La dirección de"
            + " un sistema en el atributo <code>location</code> de un elemento"
            + " <code>address</code> es un dato de un solo ambiente guardado en el diseño: quien"
            + " configure un canal o genere un cliente a partir de ese WSDL apunta al sistema"
            + " de ese ambiente.</p>",
        "<p>Deje en <code>location</code> un valor que no nombre ningún sistema, por ejemplo"
            + " <code>http://localhost</code>, y ponga la dirección real en el adaptador con un"
            + " parámetro externalizado. Los hosts que se aceptan están en el parámetro"
            + " <code>ignoredHosts</code>.</p>");
  }

  private static void defineFixedAddress(NewRepository repository) {
    NewRule rule =
        rule(repository, FIXED_ADDRESS)
            .setName("El diseño no debe traer escrita la dirección de un sistema")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.CRITICAL);
    rule.createParam(IGNORED_HOSTS)
        .setDefaultValue(Addresses.DEFAULT_IGNORED_HOSTS)
        .setDescription(IGNORED_HOSTS_DESCRIPTION);
    rule.createParam(HOST_PROPERTIES)
        .setDefaultValue(DEFAULT_HOST_PROPERTIES)
        .setDescription(
            "Propiedades cuyo valor es un host sin esquema, separadas por comas. Con un valor"
                + " fijo se reportan aunque no tengan forma de URL.");
    RuleTexts.describe(
        rule,
        "<p>Al transportar un iFlow a otro tenant solo cambian sus parámetros externalizados; lo"
            + " demás llega tal cual. Una dirección escrita en un adaptador o en un paso hace que"
            + " el iFlow de un ambiente llame al sistema de otro.</p>"
            + "<p>No se revisan las propiedades de espacios de nombres ni las direcciones que se"
            + " arman en ejecución con <code>${...}</code>.</p>",
        "<p>Reemplace el valor por un parámetro externalizado, por ejemplo"
            + " <code>{{urlDestino}}</code>, y configure su valor en cada tenant.</p>");
  }

  private static void defineFixedCredentialName(NewRepository repository) {
    NewRule rule =
        rule(repository, FIXED_CREDENTIAL_NAME)
            .setName("El diseño no debe traer escrito el nombre de una credencial")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR);
    rule.createParam(CREDENTIAL_PROPERTIES)
        .setDefaultValue(DEFAULT_CREDENTIAL_PROPERTIES)
        .setDescription(
            "Expresión regular con los nombres de las propiedades que guardan el nombre de una"
                + " credencial o de un origen de datos.");
    RuleTexts.describe(
        rule,
        "<p>El nombre de la credencial o del origen de datos JDBC está escrito en el adaptador."
            + " Si en otro ambiente el nombre es distinto, hay que editar el iFlow en el tenant"
            + " destino; con un parámetro externalizado basta con configurarlo.</p>",
        "<p>Use un parámetro externalizado que guarde el nombre, por ejemplo"
            + " <code>{{credSistemaUso}}</code> para una credencial o <code>{{jdbcBase}}</code>"
            + " para un origen de datos.</p>");
  }

  private static void defineFixedLocationId(NewRepository repository) {
    NewRule rule =
        rule(repository, FIXED_LOCATION_ID)
            .setName("El diseño no debe traer escrito el Location ID")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR);
    RuleTexts.describe(
        rule,
        "<p>El Location ID dice por cuál Cloud Connector llega el iFlow a un sistema de la red"
            + " interna y depende del ambiente. Escrito en el adaptador, viaja igual a todos los"
            + " tenants.</p>",
        "<p>Reemplace el valor por un parámetro externalizado, por ejemplo"
            + " <code>{{locationId}}</code>, y configure su valor en cada tenant.</p>");
  }

  private static void defineDefaultSenderRole(NewRepository repository) {
    NewRule rule =
        rule(repository, DEFAULT_SENDER_ROLE)
            .setName("Un canal emisor no debe exigir el rol ESBMessaging.send")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.MAJOR);
    RuleTexts.describe(
        rule,
        "<p><code>ESBMessaging.send</code> es el rol que SAP pone por defecto en el canal emisor"
            + " de todos los iFlows. Autoriza a procesar mensajes en todo el tenant: un sistema"
            + " que lo tenga puede llamar a cualquier iFlow que conserve ese rol.</p>",
        "<p>Cree un rol propio para el sistema que llama y exíjalo en el canal emisor en lugar"
            + " del rol por defecto.</p>");
  }

  private static void defineFixedSecret(NewRepository repository) {
    NewRule rule =
        rule(repository, FIXED_SECRET)
            .setName("El diseño no debe traer escrito un secreto")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.BLOCKER);
    rule.createParam(SECRET_WORDS)
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(
            "Palabras que señalan un secreto en el nombre de una cabecera o de una propiedad,"
                + " como alternativas de una expresión regular separadas por <code>|</code>.");
    RuleTexts.describe(
        rule,
        "<p>Un Content Modifier pone un valor fijo en la cabecera <code>Authorization</code>, o"
            + " en una cabecera o propiedad cuyo nombre dice que guarda un secreto. El valor queda"
            + " a la vista de quien abra o exporte el iFlow, viaja igual a todos los ambientes y"
            + " el trazado del mensaje puede mostrarlo en claro.</p>",
        "<p>Quite la fila del Content Modifier. Guarde el secreto como credencial en el material"
            + " de seguridad del tenant y configure la autenticación en el adaptador con su"
            + " alias. Después cambie el secreto que estuvo escrito: ya quedó expuesto en las"
            + " versiones anteriores del iFlow.</p>");
  }

  static NewRule rule(NewRepository repository, String key) {
    NewRule rule = repository.createRule(key).setInternalKey(key);
    rule.setDebtRemediationFunction(rule.debtRemediationFunctions().constantPerIssue(EFFORT));
    return rule.addTags(TAG);
  }
}
