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
import org.sonar.api.server.rule.RulesDefinition.OwaspTop10;
import org.sonar.api.server.rule.RulesDefinition.OwaspTop10Version;

/**
 * The rules about how a flow behaves: how it ends when it fails, how it retries, how it
 * authenticates, and what its design carries written that is a secret or data of one environment.
 */
final class DesignRules {

  static final String EXCEPTION_SUBPROCESS_STATUS = "ExceptionSubprocessWithoutStatus";
  static final String MISSING_EXCEPTION_SUBPROCESS = "MissingExceptionSubprocess";
  static final String JMS_RETRY_WITHOUT_LIMIT = "JmsRetryWithoutLimit";
  static final String SUCCESSFACTORS_BASIC = "SuccessFactorsBasicAuthentication";
  static final String BASIC_AUTHENTICATION = "BasicAuthentication";
  static final String FIXED_EMAIL_ADDRESS = "FixedEmailAddress";
  static final String FIXED_TIMER_SCHEDULE = "FixedTimerSchedule";
  static final String SPLITTER_ONE_BY_ONE = "SplitterOneByOne";
  static final String SQL_BUILT_WITH_DATA = "SqlBuiltWithData";
  static final String SECRET_IN_ADDRESS = "SecretInAddress";
  static final String SECRET_IN_PARAMETER = "SecretInParameter";
  static final String SCRIPT_LANGUAGE = "ScriptLanguage";
  static final String MISSING_DESCRIPTION = "MissingDescription";

  static final String ALLOWED_EXTENSIONS = "allowedExtensions";
  static final String DEFAULT_ALLOWED_EXTENSIONS = "groovy";

  private static final int SQL_INJECTION = 89;
  private static final String SECRET_WORDS_DESCRIPTION =
      "Palabras que señalan un secreto en un nombre, como alternativas de una expresión regular"
          + " separadas por <code>|</code>.";

  private DesignRules() {}

  static List<String> keys() {
    return List.of(
        EXCEPTION_SUBPROCESS_STATUS,
        MISSING_EXCEPTION_SUBPROCESS,
        JMS_RETRY_WITHOUT_LIMIT,
        SUCCESSFACTORS_BASIC,
        BASIC_AUTHENTICATION,
        FIXED_EMAIL_ADDRESS,
        FIXED_TIMER_SCHEDULE,
        SPLITTER_ONE_BY_ONE,
        SQL_BUILT_WITH_DATA,
        SECRET_IN_ADDRESS,
        SECRET_IN_PARAMETER,
        SCRIPT_LANGUAGE,
        MISSING_DESCRIPTION);
  }

  /** Every rule but the one that would report the usual way of calling an on-premise system. */
  static List<String> defaultProfileKeys() {
    return keys().stream().filter(key -> !BASIC_AUTHENTICATION.equals(key)).toList();
  }

  static void define(NewRepository repository) {
    defineErrorHandling(repository);
    defineRetries(repository);
    defineAuthentication(repository);
    defineFixedData(repository);
    defineSplitter(repository);
    defineSql(repository);
    defineSecrets(repository);
    defineScriptLanguage(repository);
    defineDescription(repository);
  }

  private static void defineErrorHandling(NewRepository repository) {
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, EXCEPTION_SUBPROCESS_STATUS)
            .setName("Un subproceso de excepción no debe dejar como Completed el mensaje que falló")
            .setType(RuleType.BUG)
            .setSeverity(Severity.MAJOR),
        "<p>Un subproceso de excepción que termina con un fin normal (End Message) deja el"
            + " mensaje en estado <code>Completed</code> aunque el procesamiento haya fallado."
            + " En el monitor el error se ve igual que un mensaje correcto: nadie se entera y"
            + " no hay qué reprocesar.</p>"
            + "<p>Se reporta el subproceso de excepción que tiene un fin que no es Error End ni"
            + " Escalation End, cuando ni el diseño ni los scripts del iFlow escriben la"
            + " propiedad <code>SAP_MessageProcessingLogCustomStatus</code>.</p>",
        "<p>Termine el subproceso con <strong>Error End</strong> (el mensaje queda"
            + " <code>Failed</code>) o con <strong>Escalation End</strong> (queda"
            + " <code>Escalated</code>).</p>"
            + "<p>Si el iFlow debe responder a quien llama con un mensaje de error propio,"
            + " conserve el End Message y defina antes la propiedad"
            + " <code>SAP_MessageProcessingLogCustomStatus</code> con un estado que distinga"
            + " el fallo de un procesamiento correcto.</p>");
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, MISSING_EXCEPTION_SUBPROCESS)
            .setName("El proceso principal debe tener un subproceso de excepción")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR),
        "<p>Sin un subproceso de excepción el iFlow no decide qué pasa cuando falla: no"
            + " registra los datos del error, no avisa y no devuelve una respuesta propia a"
            + " quien llama.</p>"
            + "<p>Se reporta el proceso principal del iFlow, no los procesos locales que este"
            + " llama.</p>",
        "<p>Agregue al proceso un Exception Subprocess que inicie con el evento Error Start,"
            + " registre el error y termine con Error End.</p>"
            + "<p>Un iFlow síncrono que solo devuelve a quien llama un error HTTP controlado"
            + " puede no necesitarlo: en ese caso acepte el issue con el motivo.</p>");
  }

  private static void defineRetries(NewRepository repository) {
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, JMS_RETRY_WITHOUT_LIMIT)
            .setName("Un iFlow que lee de una cola JMS debe poner tope a los reintentos")
            .setType(RuleType.BUG)
            .setSeverity(Severity.MAJOR),
        "<p>El adaptador JMS reintenta el mensaje que falla, y su configuración no tiene un"
            + " número máximo de reintentos: el tope lo pone el iFlow. Sin él, un mensaje que"
            + " nunca va a pasar sigue ocupando la cola y repitiendo las llamadas a los"
            + " sistemas destino.</p>"
            + "<p>Se reporta el canal emisor JMS cuando ni el diseño ni los scripts del iFlow"
            + " leen la cabecera <code>SAPJMSRetries</code>, donde viene la cuenta de"
            + " reintentos del mensaje.</p>",
        "<p>Lea <code>SAPJMSRetries</code> al inicio del proceso o en el subproceso de"
            + " excepción y, al llegar al máximo, deje de reintentar: registre el mensaje,"
            + " avise y termine sin devolverlo a la cola. El máximo va en un parámetro"
            + " externalizado.</p>");
  }

  private static void defineAuthentication(NewRepository repository) {
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, SUCCESSFACTORS_BASIC)
            .setName("Un canal hacia SuccessFactors no debe usar autenticación Basic")
            .setType(RuleType.BUG)
            .setSeverity(Severity.MAJOR),
        "<p>SAP retira la autenticación Basic de las APIs de SuccessFactors (nota KBA 3796078"
            + " de SAP, que fija el retiro para el 12 de noviembre de 2027). Un canal que la"
            + " usa deja de funcionar ese día.</p>",
        "<p>Configure el canal con OAuth2 y una credencial OAuth2 del tenant, con su alias en"
            + " un parámetro externalizado.</p>");
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, BASIC_AUTHENTICATION)
            .setName("Un canal receptor no debería autenticarse con usuario y contraseña")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.MINOR),
        "<p>Con autenticación Basic el usuario y la contraseña viajan en cada llamada y valen"
            + " hasta que alguien los cambia. Entre sistemas se prefiere OAuth 2.0 con"
            + " credenciales de cliente, que entrega un token de vida corta.</p>"
            + "<p>Esta regla no está en el perfil por defecto: marcaría también las conexiones"
            + " que hoy solo se pueden hacer con usuario y contraseña.</p>",
        "<p>Si el sistema destino admite OAuth 2.0, cree en el tenant una credencial OAuth2"
            + " Client Credentials y úsela en el canal. Si solo admite Basic, acepte el issue"
            + " con el motivo.</p>");
  }

  private static void defineFixedData(NewRepository repository) {
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, FIXED_EMAIL_ADDRESS)
            .setName("El diseño no debe traer escrita una dirección de correo")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR),
        "<p>Una dirección de correo escrita en el canal Mail o en un Content Modifier llega"
            + " igual a todos los ambientes: las pruebas avisan a los destinatarios reales, y"
            + " cambiar un destinatario obliga a editar y desplegar el iFlow.</p>",
        "<p>Ponga la dirección en un parámetro externalizado y dele su valor en la"
            + " configuración de cada ambiente.</p>");
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, FIXED_TIMER_SCHEDULE)
            .setName("El horario de un temporizador no debe estar escrito en el diseño")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR),
        "<p>Con el horario escrito en el diseño, el iFlow corre con la misma frecuencia en"
            + " todos los ambientes, y bajarla o apagarla en uno de ellos obliga a editar el"
            + " diseño y a desplegar una versión distinta de la que se probó.</p>",
        "<p>En el evento Timer, externalice el horario y dele en cada ambiente el valor que le"
            + " corresponde.</p>");
  }

  private static void defineSplitter(NewRepository repository) {
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, SPLITTER_ONE_BY_ONE)
            .setName("Un Splitter no debería dividir registro por registro")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR),
        "<p>Un Splitter con agrupación 1 convierte un mensaje de mil registros en mil mensajes"
            + " y mil llamadas al receptor, con la carga que eso pone en el sistema"
            + " destino.</p>",
        "<p>Si el receptor admite lotes, ponga en <em>Grouping</em> el tamaño del lote. Si"
            + " solo admite un registro por llamada, acepte el issue con ese motivo.</p>");
  }

  private static void defineSql(NewRepository repository) {
    NewRule rule =
        IflowRulesDefinition.rule(repository, SQL_BUILT_WITH_DATA)
            .setName("Armar una sentencia SQL con datos del mensaje es sensible")
            .setType(RuleType.SECURITY_HOTSPOT)
            .setSeverity(Severity.MAJOR)
            .addCwe(SQL_INJECTION)
            .addOwaspTop10(OwaspTop10Version.Y2021, OwaspTop10.A3);
    RuleTexts.describe(
        rule,
        "<p>Una sentencia SQL que recibe un dato del mensaje pegado en su texto ejecuta lo que"
            + " ese dato traiga. Si el dato llega de fuera y trae una comilla o un fragmento"
            + " de SQL, cambia la sentencia: puede leer, modificar o borrar lo que no"
            + " debía.</p>"
            + "<p>Se reporta la sentencia que tiene una expresión <code>${...}</code> en el"
            + " lugar de un valor, o en el de una condición o una asignación (tras"
            + " <code>where</code>, <code>and</code>, <code>or</code>, <code>on</code>,"
            + " <code>having</code> o <code>set</code>). El nombre de una tabla, de un esquema"
            + " o de una columna puesto así no se reporta. No prueba que haya una inyección:"
            + " señala el lugar que hay que revisar.</p>",
        "<p>Compruebe de dónde viene cada dato. Si puede venir de fuera del iFlow, valídelo"
            + " antes de usarlo: tipo, longitud y caracteres admitidos; un número se convierte"
            + " a número y una fecha a fecha. Duplicar la comilla no protege un valor que va"
            + " sin comillas.</p>"
            + "<p>Cuando la revisión concluya que el dato es seguro, marque el hotspot como"
            + " seguro con el motivo.</p>");
  }

  private static void defineSecrets(NewRepository repository) {
    NewRule address =
        IflowRulesDefinition.rule(repository, SECRET_IN_ADDRESS)
            .setName("Un secreto no debe viajar en la dirección")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.MAJOR);
    address
        .createParam(IflowRulesDefinition.SECRET_WORDS)
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(SECRET_WORDS_DESCRIPTION);
    RuleTexts.describe(
        address,
        "<p>La dirección de una llamada queda escrita en registros, trazas y en los sistemas"
            + " intermedios. Un token, una clave o una contraseña que viaja como parámetro de"
            + " la dirección, o como usuario y contraseña antes del host, queda a la vista de"
            + " quien lea esos registros.</p>",
        "<p>Envíe el secreto en una cabecera y configure la autenticación en el adaptador con"
            + " una credencial del tenant. Si el sistema destino solo lo recibe en la"
            + " dirección, acepte el issue con el motivo.</p>");
    NewRule parameter =
        IflowRulesDefinition.rule(repository, SECRET_IN_PARAMETER)
            .setName("Un secreto no debe guardarse en un parámetro externalizado")
            .setType(RuleType.VULNERABILITY)
            .setSeverity(Severity.MAJOR);
    parameter
        .createParam(IflowRulesDefinition.SECRET_WORDS)
        .setDefaultValue(SecretNames.DEFAULT_WORDS)
        .setDescription(SECRET_WORDS_DESCRIPTION);
    RuleTexts.describe(
        parameter,
        "<p>El valor de un parámetro externalizado se guarda en texto claro en la configuración"
            + " del iFlow: lo ve quien abre la configuración, viaja en la exportación y queda"
            + " en el repositorio si el iFlow se versiona.</p>"
            + "<p>Se reporta el parámetro cuyo nombre dice que guarda un secreto, y la"
            + " cabecera o propiedad con nombre de secreto que recibe un parámetro.</p>",
        "<p>Guarde el secreto como credencial en el material de seguridad del tenant y"
            + " externalice solo el alias de esa credencial.</p>");
  }

  private static void defineScriptLanguage(NewRepository repository) {
    NewRule rule =
        IflowRulesDefinition.rule(repository, SCRIPT_LANGUAGE)
            .setName("Los scripts del iFlow deben ser Groovy")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MAJOR);
    rule.createParam(ALLOWED_EXTENSIONS)
        .setDefaultValue(DEFAULT_ALLOWED_EXTENSIONS)
        .setDescription("Extensiones de script admitidas, separadas por comas.");
    RuleTexts.describe(
        rule,
        "<p>Las reglas de scripts de este análisis revisan solo Groovy. Un script en otro"
            + " lenguaje, como JavaScript, queda fuera: sus direcciones, secretos y sentencias"
            + " SQL no los revisa nadie.</p>",
        "<p>Escriba el script en Groovy, o reemplácelo por pasos estándar del iFlow.</p>");
  }

  private static void defineDescription(NewRepository repository) {
    RuleTexts.describe(
        IflowRulesDefinition.rule(repository, MISSING_DESCRIPTION)
            .setName("El iFlow debe tener descripción")
            .setType(RuleType.CODE_SMELL)
            .setSeverity(Severity.MINOR),
        "<p>La descripción es lo que ve quien abre el paquete o busca el iFlow en el tenant."
            + " Sin ella hay que abrir el diseño para saber qué hace y a qué sistemas"
            + " toca.</p>"
            + "<p>Se reporta el iFlow cuyo archivo <code>metainfo.prop</code> trae la"
            + " descripción vacía.</p>",
        "<p>En el editor del iFlow, escriba en <em>Description</em> qué hace el iFlow y cuál"
            + " es su alcance.</p>");
  }
}
