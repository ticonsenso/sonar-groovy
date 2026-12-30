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

public class ScriptSecurityRulesTest {

  @Test
  public void aStatementBuiltWithDataWhereAValueGoesIsReported() throws Throwable {
    String[] script = {
      "def processData(message) {",
      "  def id = message.getProperty('id')",
      "  def uno = \"select * from pedidos where id = '\" + id + \"'\"",
      "  def dos = \"select * from pedidos where id = ${id} and estado = '${estado}'\"",
      "  def tres = \"select * from \" + tabla + \" where estado = 'A'\"",
      "  def cuatro = 'select * from pedidos where estado = \\'A\\''",
      "  def cinco = \"Pedido \" + id + \" recibido\"",
      "  def seis = \"insert into pedidos (id, nombre) values (\" + id + \", '\" + nombre + \"')\"",
      "  def siete = \"select * from pedidos\"",
      "  siete += \" where estado = '\" + estado + \"'\"",
      "  def ocho = \"update pedidos set estado = 'B' where id = \" + id",
      "  def nueve = \"select * from pedidos where id = \" + (id + sufijo)",
      "  return message",
      "}"
    };

    List<Violation> violations = violations(new DynamicSqlRule(), script);

    assertThat(lines(violations)).containsExactly(3, 4, 8, 10, 11, 12);
    assertThat(messages(violations).get(0))
        .startsWith("La sentencia SQL se arma con 1 dato pegado en su texto.");
    assertThat(messages(violations).get(1))
        .startsWith("La sentencia SQL se arma con 2 datos pegados en su texto.");
    assertThat(messages(violations).get(5)).contains("con 1 dato pegado");
  }

  @Test
  public void aConditionBuiltApartAndPutIntoAStatementIsReported() throws Throwable {
    List<Violation> violations =
        violations(
            new DynamicSqlRule(),
            "def uno = \"select * from pedidos where \" + condicion",
            "def dos = \"update pedidos set ${cambios} where id = 1\"",
            "def tres = \"select * from pedidos p join lineas l on \" + union + \" and \" + filtro",
            "def cuatro = \"select * from pedidos order by \" + campo",
            "def cinco = \"select \" + columnas + \" from pedidos\"");

    assertThat(lines(violations)).containsExactly(1, 2, 3);
    assertThat(messages(violations).get(2)).contains("con 2 datos pegados");
  }

  @Test
  public void aPieceOfAConditionIsSqlOnlyInAScriptThatHasAStatement() throws Throwable {
    assertThat(
            violations(
                new DynamicSqlRule(),
                "def filtro = \" and estado = '\" + estado + \"'\"",
                "def texto = \"Pedido \" + id + \" recibido\""))
        .isEmpty();
    assertThat(
            lines(
                violations(
                    new DynamicSqlRule(),
                    "def sql = 'select * from pedidos where 1 = 1'",
                    "sql = sql + \" and estado = '\" + estado + \"'\"",
                    "sql = sql + ' order by fecha'")))
        .containsExactly(2);
  }

  @Test
  public void aSecretIsNotPutInAnAddress() throws Throwable {
    String[] script = {
      "def processData(message) {",
      "  def token = message.getProperty('token')",
      "  def uno = \"https://api.empresa.test/v1/pedidos?access_token=\" + token",
      "  def dos = \"https://api.empresa.test/v1/pedidos?pagina=${pagina}&api_key=${llave}\"",
      "  def tres = 'https://usuario:clave@api.empresa.test/v1'",
      "  def cuatro = \"grant_type=client_credentials&client_secret=\" + secreto",
      "  def cinco = \"https://api.empresa.test/v1/pedidos?pagina=\" + pagina",
      "  def seis = 'https://api.empresa.test/oauth/token'",
      "  def siete = base + '/pedidos?tokenUrl=' + otra",
      "  return message",
      "}"
    };

    List<Violation> violations = violations(new SecretInUrlRule(), script);

    assertThat(lines(violations)).containsExactly(3, 4, 5);
    assertThat(messages(violations).get(0))
        .startsWith("El script pasa el secreto access_token como parámetro de la dirección");
    assertThat(messages(violations).get(1)).contains("el secreto api_key");
    assertThat(messages(violations).get(2))
        .startsWith("El script pone un usuario y una contraseña dentro de la dirección.")
        .doesNotContain("clave");
  }

  @Test
  public void aSecretIsNotWrittenToALog() throws Throwable {
    String[] script = {
      "def processData(message) {",
      "  def messageLog = messageLogFactory.getMessageLog(message)",
      "  def token = message.getProperty('token')",
      "  def headers = message.getHeaders()",
      "  messageLog.setStringProperty('Acceso', token)",
      "  messageLog.addAttachmentAsString('Cabeceras', headers.toString(), 'text/plain')",
      "  messageLog.addAttachmentAsString('A', message.getHeader('Authorization', String), 't')",
      "  log.info(\"clave: ${config.password}\")",
      "  println 'Cabeceras: ' + message.getHeaders()",
      "  System.out.println(headers['Authorization'])",
      "  LOG.error('Fallo con ' + message.headers)",
      "  messageLog.setStringProperty('Pedido', message.getProperty('pedido'))",
      "  messageLog.setStringProperty('Tiene token', (token != null).toString())",
      "  messageLog.addCustomHeaderProperty('pais', headers.get('pais'))",
      "  messageLog.setStringProperty('Largo', token.length().toString())",
      "  log.debug('Nombres: ' + headers.keySet() + ' y ' + message.headers.pais)",
      "  writer.println(token)",
      "  guardar(token)",
      "  return message",
      "}"
    };

    List<Violation> violations = violations(new SecretInLogRule(), script);

    assertThat(lines(violations)).containsExactly(5, 6, 7, 8, 9, 10, 11);
    assertThat(messages(violations).get(0)).startsWith("El script registra «token».");
    assertThat(messages(violations).get(1))
        .startsWith("El script registra todas las cabeceras del mensaje");
    assertThat(messages(violations).get(2)).startsWith("El script registra la cabecera Auth");
    assertThat(messages(violations).get(3)).startsWith("El script registra «password».");
  }

  @Test
  public void theWordsThatNameASecretAreAParameterOfTheRules() throws Throwable {
    SecretInLogRule log = new SecretInLogRule();
    SecretInUrlRule url = new SecretInUrlRule();
    String[] script = {
      "log.info('Llave: ' + llave)", "def destino = 'https://api.empresa.test/v1?llave=' + llave"
    };

    assertThat(violations(log, script)).isEmpty();
    assertThat(violations(url, script)).isEmpty();

    log.setCredentialWords("llave");
    url.setCredentialWords("llave");
    assertThat(lines(violations(log, script))).containsExactly(1);
    assertThat(lines(violations(url, script))).containsExactly(2);
  }
}
