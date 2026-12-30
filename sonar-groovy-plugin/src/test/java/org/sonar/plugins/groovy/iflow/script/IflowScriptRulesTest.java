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

import java.util.List;
import org.codenarc.rule.Rule;
import org.codenarc.rule.Violation;
import org.codenarc.source.SourceString;
import org.junit.Test;

public class IflowScriptRulesTest {

  @Test
  public void anAddressWrittenInAScriptIsReported() throws Throwable {
    String[] script = {
      "def processData(message) {",
      "  def url = 'https://api.proveedor.test/v1/pedidos'",
      "  def ns = 'http://empresa.test/esquemas/pedido'",
      "  def soap = new groovy.xml.Namespace('http://empresa.test/soap', 's')",
      "  def xml = '<p:a xmlns:p=\"http://empresa.test/p\"/>'",
      "  def esquema = 'http://www.w3.org/2001/XMLSchema'",
      "  def destino = message.getProperty('urlDestino')",
      "  def servidor = '10.20.30.40'",
      "  def armada = \"https://${host}/api\"",
      "  def fija = \"https://api.proveedor.test/${ruta}\"",
      "  raiz.declareNamespace(p: 'http://empresa.test/p')",
      "  def atributos = ['xmlns:p': 'http://empresa.test/p', destino: 'http://otro.test/x']",
      "  return message",
      "}"
    };

    List<Violation> violations = violations(new HardCodedAddressRule(), script);

    assertThat(lines(violations)).containsExactly(2, 8, 10, 12);
    assertThat(violations.get(0).getMessage())
        .startsWith("La dirección https://api.proveedor.test está escrita en el script");
    assertThat(violations.get(3).getMessage()).contains("http://otro.test");
  }

  @Test
  public void theHostsThatAreNotAddressesAreAParameter() throws Throwable {
    HardCodedAddressRule rule = new HardCodedAddressRule();
    rule.setIgnoredHosts("api.proveedor.test");

    assertThat(lines(violations(rule, "def url = 'https://api.proveedor.test/v1'"))).isEmpty();
    assertThat(lines(violations(rule, "def url = 'http://localhost/v1'"))).containsExactly(1);
  }

  @Test
  public void aTableOfFixedValuesIsReported() throws Throwable {
    String[] script = {
      "def estados = [A: 'Activo', I: 'Inactivo', B: 'Bloqueado', P: 'Pendiente', X: 'Anulado']",
      "def pocos = [A: 1, B: 2]",
      "def paises = ['EC', 'PE', 'CO', 'CL', 'MX', 'AR']",
      "def cuerpo = [id: pedido.id, total: pedido.total, cliente: c, fecha: f, estado: e]",
      "switch (codigo) {",
      "  case 'A': r = 1; break",
      "  case 'B': r = 2; break",
      "  case 'C': r = 3; break",
      "  case 'D': r = 4; break",
      "  case 'E': r = 5; break",
      "}",
      "def anidado = [uno: [1, 2, 3, 4, 5], dos: valor]",
      "def matriz = [a: [1, 2, 3, 4, 5], b: [1, 2], c: 3, d: 4, e: 5]"
    };

    List<Violation> violations = violations(new HardCodedCatalogRule(), script);

    assertThat(lines(violations)).containsExactly(1, 3, 5, 12, 13);
    assertThat(violations.get(0).getMessage()).startsWith("Mapa con 5 valores fijos");
    assertThat(violations.get(1).getMessage()).startsWith("Lista con 6 valores fijos");
    assertThat(violations.get(2).getMessage()).startsWith("Switch con 5 casos de valores fijos");

    HardCodedCatalogRule larger = new HardCodedCatalogRule();
    larger.setMinimumEntries(6);
    assertThat(lines(violations(larger, script))).containsExactly(3);
  }

  @Test
  public void aSecretWrittenInAScriptIsReported() throws Throwable {
    String[] script = {
      "def password = 'valor-de-prueba-1'",
      "def passwordField = 'clave'",
      "def token = ''",
      "def tokenUrl = 'https://idp.empresa.test/token'",
      "def cuerpo = [grant_type: 'client_credentials', client_secret: 'valor-de-prueba-2']",
      "config.apiKey = 'valor-de-prueba-3'",
      "def secreto = message.getProperty('secreto')",
      "def cabeceras = ['x-csrf-token': 'fetch']",
      "def clave = \"${usuario}:${pwd}\"",
      "def pwd = '{{clave}}'",
      "def urlToken = 'https://idp.empresa.test/oauth/token'",
      "def token = 'https://idp.empresa.test/oauth/token'",
      "class Cliente {",
      "  String clientSecret = 'valor-de-prueba-4'",
      "  String nombre = 'tienda'",
      "}"
    };

    List<Violation> violations = violations(new HardCodedCredentialRule(), script);

    assertThat(lines(violations)).containsExactlyInAnyOrder(1, 5, 6, 14);
    assertThat(violations)
        .allSatisfy(violation -> assertThat(violation.getMessage()).doesNotContain("valor-de"));
    assertThat(violations)
        .extracting(Violation::getMessage)
        .anySatisfy(message -> assertThat(message).startsWith("«password» recibe un valor"));
  }

  @Test
  public void theWordsThatNameASecretAreAParameter() throws Throwable {
    HardCodedCredentialRule rule = new HardCodedCredentialRule();
    rule.setCredentialWords("llave");

    assertThat(lines(violations(rule, "def password = 'x'", "def llaveMaestra = 'y'")))
        .containsExactly(2);
  }

  @Test
  public void aScriptThatWritesTheAuthorizationHeaderIsReported() throws Throwable {
    String[] script = {
      "message.setHeader('Authorization', 'Basic ' + credencial)",
      "message.setHeader('Content-Type', 'application/json')",
      "def cabeceras = [Authorization: \"Bearer ${token}\", Accept: 'application/json']",
      "cabeceras['authorization'] = valor",
      "cabeceras.Authorization = valor",
      "def recibida = message.getHeader('Authorization', String)",
      "conexion.setRequestProperty('Authorization', valor)",
      "cabeceras['Accept'] = 'text/xml'"
    };

    List<Violation> violations = violations(new AuthorizationHeaderInScriptRule(), script);

    assertThat(lines(violations)).containsExactly(1, 3, 4, 5, 7);
  }

  @Test
  public void aNumberWithNoNameIsReported() throws Throwable {
    String[] script = {
      "def reintentos = 3",
      "if (intento > 5) { println 'fin' }",
      "Thread.sleep(5000)",
      "def suma = lista[0] + lista[1]",
      "def opciones = [tiempo: 30000]",
      "llamar(tiempo: 30000)",
      "def sinDato = -1",
      "if (codigo == -7) { println 'error' }",
      "if (codigo == 200) { println 'ok' }",
      "espera = 60000",
      "def tasa = precio * 0.12"
    };

    List<Violation> violations = violations(new MagicNumberRule(), script);

    assertThat(lines(violations)).containsExactly(2, 3, 8, 9, 11);
    assertThat(violations.get(1).getMessage()).startsWith("El número 5000 está escrito sin nombre");
    assertThat(violations.get(2).getMessage()).startsWith("El número -7 ");
    assertThat(violations.get(4).getMessage()).startsWith("El número 0.12 ");

    MagicNumberRule rule = new MagicNumberRule();
    rule.setIgnoredNumbers("-1, 0, 1, 2, 200, 5000");
    assertThat(lines(violations(rule, script))).containsExactly(2, 8, 11);
  }

  @Test
  public void aVariableAssignedWithoutDeclaringItIsReported() throws Throwable {
    String[] script = {
      "import groovy.transform.Field",
      "@Field String prefijo = 'A'",
      "def contador = 0",
      "def processData(message) {",
      "  body = message.getBody(String)",
      "  def total = 0",
      "  total = total + 1",
      "  String nombre",
      "  nombre = 'x'",
      "  prefijo = 'B'",
      "  contador = 5",
      "  lineas.each { linea -> ultima = linea; total = total + 1 }",
      "  pedido.with { estado = 'N' }",
      "  def armar = { resultado = 1 }",
      "  for (item in lineas) { item = item.trim() }",
      "  try { enviar() } catch (Exception e) { e = null }",
      "  def (a, b) = [1, 2]",
      "  a = b",
      "  pedido.with { lineas.each { linea -> estado = linea } }",
      "  message = null",
      "  return message",
      "}",
      "suelta = 1",
      "contador = 2",
      "class Dato { def valor; void poner(v) { valor = v; otro = v } }"
    };

    List<Violation> violations = violations(new ScriptBindingVariableRule(), script);

    assertThat(lines(violations)).containsExactlyInAnyOrder(5, 11, 12, 23);
    assertThat(violations)
        .extracting(Violation::getMessage)
        .anyMatch(message -> message.startsWith("La variable body se asigna sin declararla"))
        .anyMatch(message -> message.startsWith("La variable ultima "));
  }

  /**
   * A rule that fails stops the analysis of the script, so none may fail on code it does not
   * expect.
   */
  @Test
  public void theRulesReadAnyScript() throws Throwable {
    String[] script = {
      "def nombre = 'setHeader'",
      "message.\"$nombre\"('Authorization', valor)",
      "objeto.\"${metodo}\"()",
      "def suma = { a, b = 5 -> a + b }",
      "def limpios = lista*.trim()",
      "pedido?.cliente?.nombre = 'x'",
      "def (p, q) = [1, 2]",
      "(p, q) = [q, p]",
      "switch (valor) { case ~/a.*/: break; case 1..5: break; default: break }",
      "mapa[clave] = mapa.\"$otra\" ?: [:]",
      "def vacio",
      "@Deprecated def viejo(int n = 7) { return n }",
      "class Dato { static final int MAXIMO = 9; def valor; Dato() { valor = [] } }"
    };

    for (Rule rule :
        List.of(
            new HardCodedAddressRule(),
            new HardCodedCatalogRule(),
            new HardCodedCredentialRule(),
            new AuthorizationHeaderInScriptRule(),
            new ScriptBindingVariableRule(),
            new DynamicSqlRule(),
            new SecretInLogRule(),
            new SecretInUrlRule(),
            new HardCodedEmailAddressRule(),
            new UnconditionalLogAttachmentRule(),
            new UnapprovedImportRule(),
            new UndocumentedMethodRule(),
            new DocumentationTooLongRule())) {
      assertThat(violations(rule, script)).as(rule.getName()).isEmpty();
    }
    // The script has no comment at all
    assertThat(lines(violations(new ScriptWithoutCommentsRule(), script))).containsExactly(1);
    assertThat(lines(violations(new ScriptDocumentationTagsRule(), script))).containsExactly(1);
    assertThat(lines(violations(new MagicNumberRule(), script))).containsExactly(9);
  }

  private static List<Violation> violations(Rule rule, String... script) throws Throwable {
    return rule.applyTo(new SourceString(String.join("\n", script)));
  }

  private static List<Integer> lines(List<Violation> violations) {
    return violations.stream().map(Violation::getLineNumber).toList();
  }
}
