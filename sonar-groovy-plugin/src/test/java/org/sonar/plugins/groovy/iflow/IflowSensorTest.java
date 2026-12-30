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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.batch.rule.internal.ActiveRulesBuilder;
import org.sonar.api.batch.rule.internal.NewActiveRule;
import org.sonar.api.batch.sensor.internal.DefaultSensorDescriptor;
import org.sonar.api.batch.sensor.internal.SensorContextTester;
import org.sonar.api.batch.sensor.issue.Issue;
import org.sonar.api.rule.RuleKey;

public class IflowSensorTest {

  private static final String DESIGN =
      "src/main/resources/scenarioflows/integrationflow/Pedidos.iflw";
  private static final String WSDL = "src/main/resources/wsdl/Pedidos.wsdl";

  /** The rules about what a design carries of one environment. */
  private static final List<String> PORTABILITY =
      List.of(
          IflowRulesDefinition.WSDL_FIXED_ADDRESS,
          IflowRulesDefinition.FIXED_ADDRESS,
          IflowRulesDefinition.FIXED_CREDENTIAL_NAME,
          IflowRulesDefinition.FIXED_LOCATION_ID,
          IflowRulesDefinition.DEFAULT_SENDER_ROLE,
          IflowRulesDefinition.FIXED_SECRET);

  @Rule public TemporaryFolder temp = new TemporaryFolder();

  private SensorContextTester context;
  private String design;
  private String wsdl;

  @Before
  public void setUp() throws IOException {
    context = SensorContextTester.create(temp.newFolder());
    design = resource("Pedidos.iflw");
    wsdl = resource("Pedidos.wsdl");
  }

  @Test
  public void runsOnlyInAProjectThatHasADesign() {
    DefaultSensorDescriptor descriptor = new DefaultSensorDescriptor();
    new IflowSensor().describe(descriptor);

    assertThat(descriptor.languages()).containsOnly(Iflow.KEY);
    assertThat(descriptor.name()).isEqualTo("iFlow design");
  }

  @Test
  public void reportsWhatTheDesignCarriesOfOneEnvironment() {
    add(DESIGN, Iflow.KEY, design);
    activate(PORTABILITY);

    new IflowSensor().execute(context);

    assertThat(found())
        .containsExactlyInAnyOrder(
            issue("DefaultSenderRole", DESIGN, lineOf(design, "<value>ESBMessaging.send</value>")),
            issue("FixedAddress", DESIGN, lineOf(design, "<value>https://erp-qas.empresa.test")),
            issue("FixedAddress", DESIGN, lineOf(design, "<value>smtp.empresa.test:587</value>")),
            issue("FixedCredentialName", DESIGN, lineOf(design, "<value>ERP_PEDIDOS</value>")),
            issue("FixedCredentialName", DESIGN, lineOf(design, "<value>VENTAS_QAS</value>")),
            issue("FixedLocationId", DESIGN, lineOf(design, "<value>QAS01</value>")),
            issue("FixedSecret", DESIGN, lineOf(design, "<key>headerTable</key>") + 1),
            issue("FixedSecret", DESIGN, lineOf(design, "<key>propertyTable</key>") + 1));
    assertThat(messages())
        .contains(
            "«Cabeceras»: la cabecera Authorization recibe un valor escrito en el diseño. Un"
                + " secreto se guarda como credencial del tenant y lo usa el adaptador.",
            "«Cabeceras»: la propiedad clientSecret recibe un valor escrito en el diseño. Un"
                + " secreto se guarda como credencial del tenant y lo usa el adaptador.",
            "«ERP»: la propiedad httpAddressWithoutQuery tiene escrita la dirección"
                + " https://erp-qas.empresa.test. Use un parámetro externalizado.",
            "«Correo»: la propiedad server tiene escrito el servidor. Use un parámetro"
                + " externalizado.");
    assertThat(messages())
        .noneMatch(
            message ->
                message.contains("ERP_PEDIDOS")
                    || message.contains("QAS01")
                    || message.contains("dmFsb3I6")
                    || message.contains("valor-de-prueba"));
  }

  @Test
  public void reportsTheAddressOfASystemWrittenInAWsdl() {
    add(DESIGN, Iflow.KEY, "<definitions/>");
    add(WSDL, null, wsdl);
    activate(IflowRulesDefinition.keys());

    new IflowSensor().execute(context);

    assertThat(found())
        .containsExactly(
            issue("WsdlFixedAddress", WSDL, lineOf(wsdl, "http://erp-qas.empresa.test:8000")));
    assertThat(messages().get(0))
        .startsWith("El WSDL trae escrita la dirección http://erp-qas.empresa.test en location.");
  }

  @Test
  public void aRuleThatIsNotActiveReportsNothing() {
    add(DESIGN, Iflow.KEY, design);
    add(WSDL, null, wsdl);
    activate(List.of(IflowRulesDefinition.FIXED_LOCATION_ID));

    new IflowSensor().execute(context);

    assertThat(found())
        .containsExactly(issue("FixedLocationId", DESIGN, lineOf(design, "<value>QAS01</value>")));
  }

  @Test
  public void theParametersOfTheRulesAreUsed() {
    add(DESIGN, Iflow.KEY, design);
    add(WSDL, null, wsdl);
    ActiveRulesBuilder rules = new ActiveRulesBuilder();
    rules.addRule(
        rule(IflowRulesDefinition.WSDL_FIXED_ADDRESS)
            .setParam(IflowRulesDefinition.IGNORED_HOSTS, "erp-qas.empresa.test")
            .build());
    rules.addRule(
        rule(IflowRulesDefinition.FIXED_ADDRESS)
            .setParam(IflowRulesDefinition.IGNORED_HOSTS, "erp-qas.empresa.test")
            .setParam(IflowRulesDefinition.HOST_PROPERTIES, "")
            .build());
    rules.addRule(
        rule(IflowRulesDefinition.FIXED_CREDENTIAL_NAME)
            .setParam(IflowRulesDefinition.CREDENTIAL_PROPERTIES, "alias")
            .build());
    context.setActiveRules(rules.build());

    new IflowSensor().execute(context);

    assertThat(found())
        .containsExactlyInAnyOrder(
            issue("WsdlFixedAddress", WSDL, lineOf(wsdl, "http://localhost/pedidos")),
            issue("FixedCredentialName", DESIGN, lineOf(design, "<value>VENTAS_QAS</value>")));
  }

  @Test
  public void aParameterThatIsNotARegularExpressionFallsBackToItsDefault() {
    add(DESIGN, Iflow.KEY, design);
    ActiveRulesBuilder rules = new ActiveRulesBuilder();
    rules.addRule(
        rule(IflowRulesDefinition.FIXED_CREDENTIAL_NAME)
            .setParam(IflowRulesDefinition.CREDENTIAL_PROPERTIES, "alias(")
            .build());
    context.setActiveRules(rules.build());

    new IflowSensor().execute(context);

    assertThat(found()).hasSize(2);
  }

  @Test
  public void theWordsThatNameASecretAreAParameter() {
    add(DESIGN, Iflow.KEY, design);
    ActiveRulesBuilder rules = new ActiveRulesBuilder();
    rules.addRule(
        rule(IflowRulesDefinition.FIXED_SECRET)
            .setParam(IflowRulesDefinition.SECRET_WORDS, "pais")
            .build());
    context.setActiveRules(rules.build());

    new IflowSensor().execute(context);

    assertThat(messages())
        .extracting(message -> message.substring(0, message.indexOf(" recibe")))
        .containsExactlyInAnyOrder(
            "«Cabeceras»: la cabecera Authorization", "«Cabeceras»: la propiedad pais");
  }

  @Test
  public void aFileThatCannotBeReadDoesNotStopTheAnalysis() {
    add(DESIGN, Iflow.KEY, "<a><b></a>");
    add(WSDL, null, "no es xml");
    add("src/main/resources/wsdl/Otro.wsdl", null, wsdl);
    activate(IflowRulesDefinition.keys());

    new IflowSensor().execute(context);

    assertThat(found()).hasSize(1);
  }

  @Test
  public void aValueIsFixedWhenItIsNeitherEmptyNorAParameterNorBuiltWhileRunning() {
    assertThat(IflowSensor.isFixed("QAS01")).isTrue();
    assertThat(IflowSensor.isFixed("")).isFalse();
    assertThat(IflowSensor.isFixed("  ")).isFalse();
    assertThat(IflowSensor.isFixed("{{locationId}}")).isFalse();
    assertThat(IflowSensor.isFixed("${property.locationId}")).isFalse();
  }

  private void add(String path, String language, String contents) {
    context
        .fileSystem()
        .add(
            TestInputFileBuilder.create(context.module().key(), path)
                .setLanguage(language)
                .setCharset(StandardCharsets.UTF_8)
                .setContents(contents)
                .build());
  }

  private void activate(List<String> keys) {
    ActiveRulesBuilder rules = new ActiveRulesBuilder();
    keys.forEach(key -> rules.addRule(rule(key).build()));
    context.setActiveRules(rules.build());
  }

  private static NewActiveRule.Builder rule(String key) {
    return new NewActiveRule.Builder()
        .setRuleKey(RuleKey.of(IflowRulesDefinition.REPOSITORY_KEY, key));
  }

  private List<String> found() {
    return context.allIssues().stream()
        .map(
            issue ->
                issue(
                    issue.ruleKey().rule(),
                    issue.primaryLocation().inputComponent().key(),
                    issue.primaryLocation().textRange().start().line()))
        .toList();
  }

  private List<String> messages() {
    return context.allIssues().stream().map(Issue::primaryLocation).map(l -> l.message()).toList();
  }

  private String issue(String rule, String file, int line) {
    String path = file.contains(":") ? file.substring(file.indexOf(':') + 1) : file;
    return rule + " " + path + ":" + line;
  }

  private static int lineOf(String contents, String text) {
    int position = contents.indexOf(text);
    assertThat(position).as(text).isNotNegative();
    return (int) contents.substring(0, position).chars().filter(c -> c == '\n').count() + 1;
  }

  private String resource(String name) throws IOException {
    try (InputStream input = getClass().getResourceAsStream(name)) {
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
