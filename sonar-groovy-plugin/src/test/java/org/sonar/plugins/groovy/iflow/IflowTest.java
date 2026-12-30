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

import java.util.List;
import org.junit.Test;
import org.sonar.api.config.PropertyDefinition;
import org.sonar.api.config.internal.MapSettings;
import org.sonar.api.rules.RuleType;
import org.sonar.api.server.profile.BuiltInQualityProfilesDefinition;
import org.sonar.api.server.profile.BuiltInQualityProfilesDefinition.BuiltInQualityProfile;
import org.sonar.api.server.rule.RuleDescriptionSection;
import org.sonar.api.server.rule.RulesDefinition;

public class IflowTest {

  @Test
  public void theDesignFileOfAnIntegrationFlowIsALanguage() {
    MapSettings settings = new MapSettings();
    Iflow language = new Iflow(settings.asConfig());

    assertThat(language.getKey()).isEqualTo("iflow");
    assertThat(language.getName()).isEqualTo("iFlow");
    assertThat(language.getFileSuffixes()).containsExactly(".iflw");

    settings.setProperty(Iflow.FILE_SUFFIXES_KEY, "");
    assertThat(language.getFileSuffixes()).containsExactly(".iflw");

    settings.setProperty(Iflow.FILE_SUFFIXES_KEY, ".iflw, bpmn");
    assertThat(language.getFileSuffixes()).containsExactly(".iflw", ".bpmn");
  }

  /**
   * The scanner reads the property "sonar.[language key].file.suffixes" to know which files belong
   * to a language. Declared under another name, no file is a design and the sensor does not run.
   */
  @Test
  public void fileSuffixesPropertyIsNamedAfterTheLanguageKey() {
    PropertyDefinition definition =
        Iflow.getExtensions().stream()
            .filter(PropertyDefinition.class::isInstance)
            .map(PropertyDefinition.class::cast)
            .findFirst()
            .orElseThrow();

    assertThat(definition.key()).isEqualTo("sonar.iflow.file.suffixes");
    assertThat(definition.defaultValue()).isEqualTo(".iflw");
  }

  @Test
  public void everyRuleSaysWhyItIsAProblemAndHowToFixIt() {
    RulesDefinition.Context context = new RulesDefinition.Context();
    new IflowRulesDefinition().define(context);
    RulesDefinition.Repository repository = context.repository(IflowRulesDefinition.REPOSITORY_KEY);

    assertThat(repository.language()).isEqualTo(Iflow.KEY);
    assertThat(repository.name()).isEqualTo("iFlow");
    assertThat(repository.rules())
        .extracting(RulesDefinition.Rule::key)
        .containsExactlyInAnyOrderElementsOf(IflowRulesDefinition.keys());
    for (RulesDefinition.Rule rule : repository.rules()) {
      assertThat(rule.name()).as(rule.key()).isNotBlank();
      assertThat(rule.debtRemediationFunction()).as(rule.key()).isNotNull();
      assertThat(rule.htmlDescription())
          .as(rule.key())
          .contains(RuleTexts.WHY_TITLE, RuleTexts.HOW_TITLE);
      assertThat(rule.ruleDescriptionSections())
          .as(rule.key())
          .extracting(RuleDescriptionSection::getKey)
          .containsExactly("root_cause", "how_to_fix");
    }
    assertThat(repository.rule(IflowRulesDefinition.FIXED_ADDRESS).params())
        .extracting(RulesDefinition.Param::key)
        .containsExactlyInAnyOrder("ignoredHosts", "hostProperties");
  }

  @Test
  public void aStatementBuiltWithDataIsAPlaceToReviewAndNotAnIssue() {
    RulesDefinition.Context context = new RulesDefinition.Context();
    new IflowRulesDefinition().define(context);
    RulesDefinition.Rule rule =
        context
            .repository(IflowRulesDefinition.REPOSITORY_KEY)
            .rule(DesignRules.SQL_BUILT_WITH_DATA);

    assertThat(rule.type()).isEqualTo(RuleType.SECURITY_HOTSPOT);
    assertThat(rule.securityStandards()).contains("cwe:89").anyMatch(s -> s.endsWith(":a3"));
  }

  @Test
  public void theRulesAboutNamesAreConventions() {
    RulesDefinition.Context context = new RulesDefinition.Context();
    new IflowRulesDefinition().define(context);
    RulesDefinition.Repository repository = context.repository(IflowRulesDefinition.REPOSITORY_KEY);

    assertThat(repository.rules()).hasSize(30);
    assertThat(repository.rules()).allMatch(rule -> rule.tags().contains("iflow"));
    assertThat(repository.rules().stream().filter(rule -> rule.tags().contains("convention")))
        .extracting(RulesDefinition.Rule::key)
        .containsExactlyInAnyOrderElementsOf(NamingRules.keys());
    assertThat(repository.rule(NamingRules.IFLOW_NAME).params())
        .extracting(RulesDefinition.Param::key)
        .containsExactlyInAnyOrder("format", "maximumLength");
  }

  @Test
  public void theProfileOfTheLanguageActivatesTheRulesThatAnyFlowCanFollow() {
    BuiltInQualityProfilesDefinition.Context context =
        new BuiltInQualityProfilesDefinition.Context();
    new IflowSonarWayProfile().define(context);
    BuiltInQualityProfile profile = context.profile(Iflow.KEY, "Sonar way");

    assertThat(profile.isDefault()).isTrue();
    assertThat(profile.rules())
        .extracting(rule -> rule.repoKey() + ":" + rule.ruleKey())
        .containsExactlyInAnyOrderElementsOf(
            IflowRulesDefinition.defaultProfileKeys().stream().map(key -> "iflow:" + key).toList());
    assertThat(IflowRulesDefinition.keys())
        .doesNotHaveDuplicates()
        .containsAll(IflowRulesDefinition.defaultProfileKeys());
    assertThat(IflowRulesDefinition.keys())
        .filteredOn(key -> !IflowRulesDefinition.defaultProfileKeys().contains(key))
        .containsExactlyInAnyOrder(
            DesignRules.BASIC_AUTHENTICATION,
            NamingRules.CHANNEL_NAME,
            NamingRules.PARTICIPANT_NAME,
            NamingRules.MAPPING_NAME,
            NamingRules.HEADER_OR_PROPERTY_NAME);
  }

  @Test
  public void thePluginDeclaresTheLanguageWithItsRulesItsProfileAndItsSensor() {
    List<Object> extensions = Iflow.getExtensions();

    assertThat(extensions)
        .contains(
            Iflow.class, IflowRulesDefinition.class, IflowSonarWayProfile.class, IflowSensor.class);
  }
}
