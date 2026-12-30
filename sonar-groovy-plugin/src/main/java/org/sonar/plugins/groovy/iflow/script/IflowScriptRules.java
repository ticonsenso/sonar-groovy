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
package org.sonar.plugins.groovy.iflow.script;

import java.util.List;
import org.sonar.api.rule.Severity;
import org.sonar.api.rules.RuleType;
import org.sonar.api.server.rule.RulesDefinition.NewRepository;
import org.sonar.api.server.rule.RulesDefinition.NewRule;
import org.sonar.plugins.groovy.iflow.Addresses;
import org.sonar.plugins.groovy.iflow.RuleTexts;
import org.sonar.plugins.groovy.iflow.SecretNames;

/**
 * The rules for the scripts of an integration flow, added to the CodeNarc repository. The key of
 * each one is its class, which is what the plugin writes in the rule set it gives to CodeNarc; the
 * internal key is the name CodeNarc reports its violations with.
 */
public final class IflowScriptRules {

  static final String TAG = "iflow";
  private static final String EFFORT = "20min";

  private IflowScriptRules() {}

  /** Keys of the rules that the default profile activates. */
  public static List<String> defaultProfileKeys() {
    return List.of(
        HardCodedAddressRule.class.getName(),
        HardCodedCatalogRule.class.getName(),
        HardCodedCredentialRule.class.getName(),
        AuthorizationHeaderInScriptRule.class.getName(),
        ScriptBindingVariableRule.class.getName());
  }

  public static void define(NewRepository repository) {
    defineAddress(repository);
    defineCatalog(repository);
    defineCredential(repository);
    defineAuthorization(repository);
    defineBinding(repository);
    defineMagicNumber(repository);
  }

  private static void defineAddress(NewRepository repository) {
    NewRule rule =
        rule(repository, HardCodedAddressRule.class, HardCodedAddressRule.NAME)
            .setName("Un script no debe traer escrita la dirección de un sistema")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.CRITICAL);
    rule.createParam("ignoredHosts")
        .setDefaultValue(Addresses.DEFAULT_IGNORED_HOSTS)
        .setDescription(
            "Hosts que no nombran un sistema (espacios de nombres XML, opciones del analizador"
                + " XML, máquina local), separados por comas.");
    RuleTexts.describe(
        rule,
        "<p>El script es el mismo en todos los ambientes: al transportar el iFlow solo cambian"
            + " sus parámetros externalizados. Una URL con su host o una dirección IP escrita en"
            + " el código llega igual a producción, y el iFlow de un ambiente termina llamando"
            + " al sistema de otro.</p>"
            + "<p>Los espacios de nombres XML tienen forma de URL y no cuentan: no se revisan"
            + " los hosts del parámetro <code>ignoredHosts</code> ni las variables, claves y"
            + " llamadas cuyo nombre dice <code>namespace</code>, <code>xmlns</code> o"
            + " <code>ns</code>.</p>",
        "<p>Cree un parámetro externalizado en el iFlow, páselo al script como propiedad del"
            + " intercambio y léalo ahí:</p>"
            + "<pre>def url = message.getProperty('urlDestino')</pre>"
            + "<p>Si la llamada la puede hacer un adaptador, use el adaptador con su dirección"
            + " externalizada en lugar de llamar desde el script.</p>");
  }

  private static void defineCatalog(NewRepository repository) {
    NewRule rule =
        rule(repository, HardCodedCatalogRule.class, HardCodedCatalogRule.NAME)
            .setName("Un script no debe traer escrito un catálogo de valores")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR);
    rule.createParam("minimumEntries")
        .setDefaultValue(String.valueOf(HardCodedCatalogRule.DEFAULT_MINIMUM_ENTRIES))
        .setDescription("Cantidad de valores fijos desde la que se reporta.");
    RuleTexts.describe(
        rule,
        "<p>Un mapa o una lista de valores fijos, o un <code>switch</code> sobre valores fijos,"
            + " es una tabla de datos guardada dentro del código. Cada cambio de un valor obliga"
            + " a editar el script y a desplegar el iFlow otra vez, y si la tabla difiere entre"
            + " ambientes no hay forma de darle un valor distinto a cada uno.</p>",
        "<p>Si son equivalencias entre códigos de dos sistemas, use un Value Mapping. Si son"
            + " valores de configuración, use parámetros externalizados. Si la tabla es parte de"
            + " la lógica y no cambia, puede quedarse: marque el issue como aceptado con el"
            + " motivo.</p>");
  }

  private static void defineCredential(NewRepository repository) {
    NewRule rule =
        rule(repository, HardCodedCredentialRule.class, HardCodedCredentialRule.NAME)
            .setName("Un script no debe traer escrito un secreto")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.BLOCKER);
    rule.createParam("credentialWords")
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(
            "Palabras que señalan un secreto en el nombre de una variable, como alternativas de"
                + " una expresión regular separadas por <code>|</code>.");
    RuleTexts.describe(
        rule,
        "<p>Una contraseña, un secreto o un token escrito en el script queda a la vista de"
            + " cualquiera que abra o exporte el iFlow, viaja a todos los ambientes y no se puede"
            + " cambiar sin editar el código.</p>"
            + "<p>Se reporta la variable, el campo o la clave de un mapa cuyo nombre dice que"
            + " guarda un secreto y que recibe un texto escrito en el código.</p>",
        "<p>Guarde el secreto como credencial en el material de seguridad del tenant y use su"
            + " alias en el adaptador. Después cambie el secreto que estuvo escrito: ya quedó"
            + " expuesto en las versiones anteriores del iFlow.</p>");
  }

  private static void defineAuthorization(NewRepository repository) {
    NewRule rule =
        rule(
                repository,
                AuthorizationHeaderInScriptRule.class,
                AuthorizationHeaderInScriptRule.NAME)
            .setName("Un script no debe escribir la cabecera Authorization")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.CRITICAL);
    RuleTexts.describe(
        rule,
        "<p>Cuando el script arma la cabecera <code>Authorization</code>, la credencial pasa por"
            + " el código y queda en una cabecera del mensaje, donde el trazado puede mostrarla"
            + " en claro.</p>",
        "<p>Configure la autenticación en el adaptador, con una credencial de usuario o de"
            + " OAuth2 del tenant, y quite del script la lectura de la credencial y la"
            + " cabecera.</p>");
  }

  private static void defineBinding(NewRepository repository) {
    NewRule rule =
        rule(repository, ScriptBindingVariableRule.class, ScriptBindingVariableRule.NAME)
            .setName("Un script no debe usar variables de binding")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR);
    RuleTexts.describe(
        rule,
        "<p>Una variable que se asigna sin declararla (<code>body = '123'</code>) no es local:"
            + " queda en el binding del script. Las variables de binding permanecen en memoria"
            + " hasta que el iFlow se repliega o se vuelve a desplegar, se comparten entre"
            + " ejecuciones y no son seguras entre hilos: un mensaje puede leer el valor que"
            + " dejó otro.</p>"
            + "<p>Se reporta la asignación a un nombre que el método no declara ni recibe como"
            + " parámetro. Una variable declarada en el cuerpo del script no existe dentro de"
            + " sus métodos: asignarla ahí también crea una variable de binding. No se revisa"
            + " lo que se asigna dentro de un closure que puede resolver el nombre contra otro"
            + " objeto, como el de <code>with</code>.</p>",
        "<p>Declare la variable con su tipo o con <code>def</code>:</p>"
            + "<pre>def body = message.getBody(String)</pre>"
            + "<p>Si el valor debe compartirse entre los métodos del script, páselo como"
            + " parámetro o devuélvalo como resultado.</p>");
  }

  private static void defineMagicNumber(NewRepository repository) {
    NewRule rule =
        rule(repository, MagicNumberRule.class, MagicNumberRule.NAME)
            .setName("Un número no debe quedar escrito sin nombre en el código")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR);
    rule.createParam("ignoredNumbers")
        .setDefaultValue(MagicNumberRule.DEFAULT_IGNORED_NUMBERS)
        .setDescription("Números que se aceptan sin nombre, separados por comas.");
    RuleTexts.describe(
        rule,
        "<p>Un número suelto en una condición, un cálculo o una llamada no dice qué representa,"
            + " y si se repite hay que cambiarlo en cada lugar. No se reporta el número que es"
            + " el valor de una variable, de un campo o de una entrada de un mapa, porque ahí"
            + " ya tiene nombre.</p>",
        "<p>Declare una constante con un nombre que diga qué es y use la constante:</p>"
            + "<pre>@Field static final int MAX_REINTENTOS = 3</pre>"
            + "<p>Si el valor puede cambiar entre ambientes o lo decide el negocio, recíbalo de"
            + " un parámetro externalizado.</p>");
  }

  private static NewRule rule(NewRepository repository, Class<?> ruleClass, String internalKey) {
    NewRule rule = repository.createRule(ruleClass.getName()).setInternalKey(internalKey);
    rule.setDebtRemediationFunction(rule.debtRemediationFunctions().constantPerIssue(EFFORT));
    return rule.addTags(TAG);
  }
}
