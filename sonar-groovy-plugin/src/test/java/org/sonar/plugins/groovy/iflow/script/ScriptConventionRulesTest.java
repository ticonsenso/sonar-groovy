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

import static org.assertj.core.api.Assertions.assertThat;
import static org.sonar.plugins.groovy.iflow.script.ScriptRules.lines;
import static org.sonar.plugins.groovy.iflow.script.ScriptRules.messages;
import static org.sonar.plugins.groovy.iflow.script.ScriptRules.violations;

import java.util.List;
import org.codenarc.rule.Violation;
import org.junit.Test;

public class ScriptConventionRulesTest {

  @Test
  public void anEmailAddressIsNotWrittenInAScript() throws Throwable {
    List<Violation> violations =
        violations(
            new HardCodedEmailAddressRule(),
            "def processData(message) {",
            "  def para = 'soporte@empresa.test'",
            "  def varios = \"ana@empresa.test;${otro}\"",
            "  def url = 'https://usuario:clave@api.empresa.test'",
            "  def xpath = \"//pedido[@tipo='a.b']\"",
            "  def dinamico = message.getProperty('correoAlertas')",
            "  return message",
            "}");

    assertThat(lines(violations)).containsExactly(2, 3);
    assertThat(messages(violations))
        .allMatch(message -> message.startsWith("El script trae escrita una dirección de correo"))
        .noneMatch(message -> message.contains("empresa.test"));
  }

  @Test
  public void anAttachmentThatNothingDecidesIsReported() throws Throwable {
    List<Violation> violations =
        violations(
            new UnconditionalLogAttachmentRule(),
            "def Message processData(Message message) {",
            "  def messageLog = messageLogFactory.getMessageLog(message)",
            "  def body = message.getBody(String)",
            "  if (messageLog != null) {",
            "    messageLog.addAttachmentAsString('Entrada', body, 'text/plain')",
            "  }",
            "  if (message.getProperty('registrar') == 'true') {",
            "    messageLog.addAttachmentAsString('Con condición', body, 'text/plain')",
            "  }",
            "  try {",
            "    procesar(message)",
            "  } catch (Exception e) {",
            "    messageLog?.addAttachmentAsString('Error', body, 'text/plain')",
            "  }",
            "  if (messageLog) messageLog.addAttachmentAsString('Otra', body, 'text/plain')",
            "  if (messageLog != null && body != null) {",
            "    messageLog.addAttachmentAsString('Con cuerpo', body, 'text/plain')",
            "  }",
            "  switch (message.getProperty('nivel')) {",
            "    case 'detalle': messageLog.addAttachmentAsString('Nivel', body, 'text/plain')",
            "  }",
            "  return message",
            "}");

    assertThat(lines(violations)).containsExactly(5, 15);
    assertThat(violations.get(0).getMessage())
        .startsWith("El script adjunta datos al registro de cada mensaje que procesa.");
  }

  @Test
  public void whatFollowsAConditionThatLeavesTheMethodIsDecidedByIt() throws Throwable {
    List<Violation> violations =
        violations(
            new UnconditionalLogAttachmentRule(),
            "def Message processData(Message message) {",
            "  def messageLog = messageLogFactory.getMessageLog(message)",
            "  if (messageLog == null) return message",
            "  messageLog.addAttachmentAsString('Antes', 'a', 'text/plain')",
            "  if (message.getProperty('registrar') != 'true') {",
            "    return message",
            "  }",
            "  messageLog.addAttachmentAsString('Después', 'b', 'text/plain')",
            "  return message",
            "}");

    assertThat(lines(violations)).containsExactly(4);
  }

  @Test
  public void anAttachmentInAMethodCalledUnderAConditionIsDecidedToo() throws Throwable {
    List<Violation> violations =
        violations(
            new UnconditionalLogAttachmentRule(),
            "def Message processData(Message message) {",
            "  if (message.getProperty('registrar') == 'true') {",
            "    registrar(message, 'a')",
            "  }",
            "  siempre(message)",
            "  return message",
            "}",
            "def registrar(message, texto) {",
            "  messageLogFactory.getMessageLog(message).addAttachmentAsString('D', texto, 't')",
            "}",
            "def siempre(message) {",
            "  messageLogFactory.getMessageLog(message).addAttachmentAsString('D', 'x', 't')",
            "}",
            "def nadieLaLlama(message) {",
            "  messageLogFactory.getMessageLog(message).addAttachmentAsString('D', 'y', 't')",
            "}");

    assertThat(lines(violations)).containsExactly(12, 15);
  }

  @Test
  public void aScriptImportsOnlyWhatThePlatformOffers() throws Throwable {
    String[] script = {
      "import com.sap.gateway.ip.core.customdev.util.Message",
      "import groovy.json.JsonSlurper",
      "import java.util.*",
      "import org.apache.commons.lang3.StringUtils",
      "import com.google.gson.*",
      "import static org.joda.time.DateTime.now",
      "import com.sap.it.api.ITApiFactory",
      "import javax.xml.parsers.DocumentBuilderFactory",
      "import org.slf4j.LoggerFactory",
      "def processData(message) { return message }"
    };

    List<Violation> violations = violations(new UnapprovedImportRule(), script);

    assertThat(lines(violations)).containsExactly(4, 5, 6);
    assertThat(violations.get(0).getMessage())
        .startsWith("El script importa org.apache.commons.lang3.StringUtils, que no es");

    UnapprovedImportRule open = new UnapprovedImportRule();
    open.setAllowedPackages("java, javax,groovy,com.sap,org.slf4j,org.apache.commons,org.joda.");
    assertThat(lines(violations(open, script))).containsExactly(5);
  }

  @Test
  public void aScriptWithoutImportsHasNothingToReport() throws Throwable {
    assertThat(violations(new UnapprovedImportRule(), "def processData(m) { m }")).isEmpty();
    assertThat(violations(new UnapprovedImportRule(), "")).isEmpty();
  }
}
