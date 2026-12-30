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
import org.sonar.api.server.rule.RulesDefinition.OwaspTop10;
import org.sonar.api.server.rule.RulesDefinition.OwaspTop10Version;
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
  private static final int SQL_INJECTION = 89;
  private static final String CREDENTIAL_WORDS = "credentialWords";
  private static final String CREDENTIAL_WORDS_DESCRIPTION =
      "Palabras que señalan un secreto en el nombre de una variable, como alternativas de una"
          + " expresión regular separadas por <code>|</code>.";

  private IflowScriptRules() {}

  /** Keys of the rules that the default profile activates. */
  public static List<String> defaultProfileKeys() {
    return List.of(
        HardCodedAddressRule.class.getName(),
        HardCodedCatalogRule.class.getName(),
        HardCodedCredentialRule.class.getName(),
        AuthorizationHeaderInScriptRule.class.getName(),
        ScriptBindingVariableRule.class.getName(),
        DynamicSqlRule.class.getName(),
        SecretInLogRule.class.getName(),
        SecretInUrlRule.class.getName(),
        HardCodedEmailAddressRule.class.getName(),
        UnconditionalLogAttachmentRule.class.getName(),
        UnapprovedImportRule.class.getName(),
        ScriptWithoutCommentsRule.class.getName(),
        DocumentationTooLongRule.class.getName());
  }

  public static void define(NewRepository repository) {
    defineAddress(repository);
    defineCatalog(repository);
    defineCredential(repository);
    defineAuthorization(repository);
    defineBinding(repository);
    defineMagicNumber(repository);
    defineSql(repository);
    defineSecrets(repository);
    defineEmailAddress(repository);
    defineLogAttachment(repository);
    defineImport(repository);
    defineDocumentation(repository);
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
    rule.createParam(CREDENTIAL_WORDS)
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(CREDENTIAL_WORDS_DESCRIPTION);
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

  private static void defineSql(NewRepository repository) {
    NewRule rule =
        rule(repository, DynamicSqlRule.class, DynamicSqlRule.NAME)
            .setName("Armar una sentencia SQL con datos en un script es sensible")
            .setType(RuleType.SECURITY_HOTSPOT)
            .setSeverity(Severity.MAJOR)
            .addCwe(SQL_INJECTION)
            .addOwaspTop10(OwaspTop10Version.Y2021, OwaspTop10.A3);
    RuleTexts.describe(
        rule,
        "<p>Una sentencia SQL armada pegando datos en su texto ejecuta lo que esos datos"
            + " traigan. Si un dato llega de fuera, en el mensaje, en una cabecera o en una"
            + " propiedad, y trae una comilla o un fragmento de SQL, cambia la sentencia:"
            + " puede leer, modificar o borrar lo que no debía.</p>"
            + "<p>Se reporta la sentencia que recibe, con <code>+</code> o dentro de un"
            + " GString, un dato en el lugar de un valor, o un trozo armado aparte en el lugar"
            + " de una condición o de una asignación (tras <code>where</code>,"
            + " <code>and</code>, <code>or</code>, <code>on</code>, <code>having</code> o"
            + " <code>set</code>). El nombre de una tabla, de un esquema o de una columna"
            + " armado así no se reporta. La regla no prueba que haya una inyección: señala el"
            + " lugar que hay que revisar.</p>",
        "<p>Compruebe de dónde viene cada dato. Si puede venir de fuera del iFlow, valídelo"
            + " antes de usarlo: tipo, longitud y caracteres admitidos; un número se convierte"
            + " a número y una fecha a fecha. Duplicar la comilla no protege un valor que va"
            + " sin comillas.</p>"
            + "<p>Cuando la revisión concluya que los datos son seguros, marque el hotspot"
            + " como seguro con el motivo.</p>");
  }

  private static void defineEmailAddress(NewRepository repository) {
    RuleTexts.describe(
        rule(repository, HardCodedEmailAddressRule.class, HardCodedEmailAddressRule.NAME)
            .setName("Un script no debe traer escrita una dirección de correo")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR),
        "<p>Una dirección de correo escrita en el script llega igual a todos los ambientes:"
            + " las pruebas avisan a los destinatarios reales, y cambiar un destinatario"
            + " obliga a editar el script y a desplegar el iFlow.</p>",
        "<p>Cree un parámetro externalizado en el iFlow, páselo al script como propiedad del"
            + " intercambio y léalo ahí:</p>"
            + "<pre>def destinatarios = message.getProperty('correoAlertas')</pre>");
  }

  private static void defineLogAttachment(NewRepository repository) {
    RuleTexts.describe(
        rule(repository, UnconditionalLogAttachmentRule.class, UnconditionalLogAttachmentRule.NAME)
            .setName("Un script no debería adjuntar datos al registro de cada mensaje")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR),
        "<p>Un adjunto del registro guarda una copia del contenido en cada mensaje procesado:"
            + " el contenido queda a la vista de quien consulta el monitor, y el registro"
            + " crece con cada ejecución.</p>"
            + "<p>Se reporta la llamada a <code>addAttachmentAs…</code> que no depende de"
            + " ninguna condición ni está dentro de un <code>catch</code>. Preguntar si el"
            + " registro existe (<code>messageLog != null</code>) no cuenta como condición."
            + " Tampoco se reporta el adjunto de un método que el script llama solo bajo una"
            + " condición.</p>",
        "<p>Adjunte solo cuando el mensaje falla, o cuando un parámetro externalizado lo"
            + " pide:</p>"
            + "<pre>if (message.getProperty('registrarPayload') == 'true') {\n"
            + "  messageLog.addAttachmentAsString('Payload', body, 'text/plain')\n"
            + "}</pre>");
  }

  private static void defineImport(NewRepository repository) {
    NewRule rule =
        rule(repository, UnapprovedImportRule.class, UnapprovedImportRule.NAME)
            .setName("Un script solo debería importar clases del lenguaje y de la plataforma")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR);
    rule.createParam("allowedPackages")
        .setDefaultValue(UnapprovedImportRule.DEFAULT_ALLOWED_PACKAGES)
        .setDescription("Paquetes que un script puede importar, separados por comas.");
    RuleTexts.describe(
        rule,
        "<p>Un script puede contar con las clases del lenguaje y con las interfaces que la"
            + " plataforma publica para scripts. Cualquier otra clase, sea una librería de"
            + " código abierto o una clase interna de la plataforma, está en el runtime sin"
            + " que nada asegure que siga ahí después de una actualización del tenant.</p>"
            + "<p>Se reporta el <code>import</code> cuyo paquete no está en el parámetro"
            + " <code>allowedPackages</code>. Una clase nombrada en el código con su paquete"
            + " completo, sin <code>import</code>, no se revisa.</p>",
        "<p>Use las clases del lenguaje (<code>groovy.json</code>, <code>groovy.xml</code>,"
            + " <code>java.*</code>) y las interfaces de la plataforma para scripts. Si la"
            + " librería es necesaria y está aprobada, agregue su paquete al parámetro"
            + " <code>allowedPackages</code>.</p>");
  }

  private static void defineDocumentation(NewRepository repository) {
    RuleTexts.describe(
        rule(repository, ScriptWithoutCommentsRule.class, ScriptWithoutCommentsRule.NAME)
            .setName("Un script debe tener comentarios propios")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR),
        "<p>Quien abre el script tiene que saber qué hace y por qué sin leerlo línea por línea"
            + " ni preguntar a quien lo escribió.</p>"
            + "<p>El comentario que el editor pone en cada script nuevo, con los enlaces a la"
            + " documentación, no explica nada del script y no cuenta.</p>",
        "<p>Agregue al inicio un bloque que diga qué hace el script y para qué, y comente los"
            + " pasos que no sean evidentes.</p>");
    NewRule method =
        rule(repository, UndocumentedMethodRule.class, UndocumentedMethodRule.NAME)
            .setName("Un método largo debe estar documentado")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR);
    method
        .createParam("maximumLines")
        .setDefaultValue(String.valueOf(UndocumentedMethodRule.DEFAULT_MAXIMUM_LINES))
        .setDescription("Cantidad de líneas hasta la que un método puede ir sin documentar.");
    RuleTexts.describe(
        method,
        "<p>Un método corto puede explicarse solo; en uno largo hay que leer todo el cuerpo"
            + " para saber qué hace y por qué.</p>"
            + "<p>Se reporta el método con más líneas que <code>maximumLines</code> que no"
            + " tiene un comentario justo antes de su declaración.</p>",
        "<p>Documente el método con un bloque <code>/** */</code> antes de su declaración: en"
            + " la primera frase, qué hace y por qué. O divídalo en métodos más cortos.</p>");
    NewRule length =
        rule(repository, DocumentationTooLongRule.class, DocumentationTooLongRule.NAME)
            .setName("Un bloque de documentación no debe pasar del máximo de palabras")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR);
    length
        .createParam("maximumWords")
        .setDefaultValue(String.valueOf(DocumentationTooLongRule.DEFAULT_MAXIMUM_WORDS))
        .setDescription("Cantidad máxima de palabras de un bloque de documentación.");
    RuleTexts.describe(
        length,
        "<p>Un bloque de documentación largo no se lee, y repite lo que el código ya dice"
            + " hasta que deja de coincidir con él.</p>",
        "<p>Deje en la primera frase qué hace y por qué, y quite la descripción paso a paso de"
            + " lo que el código ya muestra.</p>");
    RuleTexts.describe(
        rule(repository, ScriptDocumentationTagsRule.class, ScriptDocumentationTagsRule.NAME)
            .setName("La documentación del script debería indicar autor y fecha")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR),
        "<p>Las etiquetas <code>@author</code> y <code>@since</code> de Groovydoc dicen a quién"
            + " preguntar por un script y desde cuándo existe, sin buscar en el historial.</p>"
            + "<p>Esta regla no está en el perfil por defecto.</p>",
        "<p>Agregue al inicio del script un bloque con las dos etiquetas:</p>"
            + "<pre>/**\n"
            + " * Arma la consulta de los pedidos pendientes.\n"
            + " *\n"
            + " * @author Equipo de integraciones\n"
            + " * @since 2026-01-15\n"
            + " */</pre>");
  }

  private static void defineSecrets(NewRepository repository) {
    NewRule log =
        rule(repository, SecretInLogRule.class, SecretInLogRule.NAME)
            .setName("Un script no debe registrar secretos")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.MAJOR);
    log.createParam(CREDENTIAL_WORDS)
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(CREDENTIAL_WORDS_DESCRIPTION);
    RuleTexts.describe(
        log,
        "<p>Lo que un script escribe en el registro del mensaje, en un adjunto o en el log"
            + " queda guardado y lo lee quien tenga acceso al monitor. Un token, una"
            + " contraseña o la cabecera <code>Authorization</code> escritos ahí quedan"
            + " expuestos aunque el iFlow los haya recibido de forma segura.</p>"
            + "<p>Se reporta lo que se registra cuando es una variable o una propiedad cuyo"
            + " nombre dice que guarda un secreto, la cabecera <code>Authorization</code>, o"
            + " todas las cabeceras del mensaje juntas.</p>",
        "<p>Quite el secreto de lo que se registra. Para registrar cabeceras, escriba solo las"
            + " de una lista de cabeceras permitidas, en lugar de todas menos las"
            + " sensibles.</p>");
    NewRule url =
        rule(repository, SecretInUrlRule.class, SecretInUrlRule.NAME)
            .setName("Un script no debe poner un secreto en la dirección")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.MAJOR);
    url.createParam(CREDENTIAL_WORDS)
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(CREDENTIAL_WORDS_DESCRIPTION);
    RuleTexts.describe(
        url,
        "<p>La dirección de una llamada queda escrita en registros, trazas y en los sistemas"
            + " intermedios. Un token, una clave o una contraseña que el script pone como"
            + " parámetro de la dirección, o como usuario y contraseña antes del host, queda a"
            + " la vista de quien lea esos registros.</p>"
            + "<p>No se reporta el cuerpo de un formulario"
            + " (<code>grant_type=…&amp;client_secret=…</code>), que tiene la misma forma y"
            + " no viaja en la dirección.</p>",
        "<p>Envíe el secreto en una cabecera, o deje la autenticación al adaptador con una"
            + " credencial del tenant. Si el sistema destino solo lo recibe en la dirección,"
            + " acepte el issue con el motivo.</p>");
  }

  private static NewRule rule(NewRepository repository, Class<?> ruleClass, String internalKey) {
    NewRule rule = repository.createRule(ruleClass.getName()).setInternalKey(internalKey);
    rule.setDebtRemediationFunction(rule.debtRemediationFunctions().constantPerIssue(EFFORT));
    return rule.addTags(TAG);
  }
}
