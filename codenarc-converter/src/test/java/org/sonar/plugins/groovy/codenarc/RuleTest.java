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
package org.sonar.plugins.groovy.codenarc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.codenarc.rule.AbstractRule;
import org.codenarc.rule.basic.BrokenNullCheckRule;
import org.codenarc.rule.convention.MethodParameterTypeRequired;
import org.codenarc.rule.convention.NoDefRule;
import org.codenarc.rule.dry.DuplicateStringLiteralRule;
import org.codenarc.rule.imports.UnusedImportRule;
import org.codenarc.rule.junit.JUnitPublicNonTestMethodRule;
import org.codenarc.rule.naming.ClassNameRule;
import org.codenarc.rule.security.InsecureRandomRule;
import org.codenarc.rule.size.MethodSizeRule;
import org.junit.jupiter.api.Test;

class RuleTest {

  @Test
  void severityFollowsThePriorityOfCodeNarc() {
    assertEquals("CRITICAL", Rule.severity(1));
    assertEquals("MAJOR", Rule.severity(2));
    assertEquals("MINOR", Rule.severity(3));
  }

  @Test
  void ruleOfACategoryWithoutTagOfItsOwnIsNotABug() throws Exception {
    Rule rule = rule(UnusedImportRule.class);

    assertEquals(3, rule.ruleInstance.getPriority());
    assertEquals("MINOR", rule.severity);
    assertEquals("CODE_SMELL", rule.type);
    assertEquals(Collections.singleton("imports"), rule.tags);
  }

  @Test
  void ruleTaggedAsBugIsABug() throws Exception {
    Rule rule = rule(BrokenNullCheckRule.class);

    assertEquals(2, rule.ruleInstance.getPriority());
    assertEquals("MAJOR", rule.severity);
    assertEquals("BUG", rule.type);
    assertEquals(Collections.singleton("bug"), rule.tags);
  }

  @Test
  void securityRuleIsAVulnerability() throws Exception {
    Rule rule = rule(InsecureRandomRule.class);

    assertEquals("VULNERABILITY", rule.type);
    assertTrue(rule.tags.isEmpty());
  }

  @Test
  void namingRuleIsAConvention() throws Exception {
    Rule rule = rule(ClassNameRule.class);

    assertEquals("CODE_SMELL", rule.type);
    assertEquals(Collections.singleton("convention"), rule.tags);
  }

  @Test
  void defaultValueIsTheValueOfThePropertyAndNotTheDocumentedText() throws Exception {
    Rule rule =
        rule(
            DuplicateStringLiteralRule.class,
            RuleParameter.create("ignoreStringsDelimiter", ", (comma)"),
            RuleParameter.create("ignoreStrings", "'' (empty string)"),
            RuleParameter.create("duplicateStringMinimumLength", "null"));

    Map<String, String> defaultValues = defaultValues(rule);
    assertEquals(",", defaultValues.get("ignoreStringsDelimiter"));
    assertEquals("", defaultValues.get("ignoreStrings"));
    assertEquals("", defaultValues.get("duplicateStringMinimumLength"));
  }

  @Test
  void defaultValueOfAListIsWrittenTheWayCodeNarcReadsIt() throws Exception {
    Rule rule =
        rule(
            JUnitPublicNonTestMethodRule.class,
            RuleParameter.create("ignoreMethodsWithAnnotations", "After,Before"));

    assertEquals(
        "After,AfterAll,AfterClass,AfterEach,Before,BeforeAll,BeforeClass,BeforeEach,Disabled,"
            + "Ignore,Override,Test,ParameterizedTest",
        defaultValues(rule).get("ignoreMethodsWithAnnotations"));
  }

  @Test
  void propertyThatCanNotBeReadHasNoDefaultValue() throws Exception {
    Rule rule = rule(NoDefRule.class, RuleParameter.create("excludeRegex", "''"));

    assertEquals(Collections.singletonMap("excludeRegex", ""), defaultValues(rule));
  }

  @Test
  void documentedParameterThatIsNotAPropertyIsLeftOut() throws Exception {
    Rule rule =
        rule(MethodParameterTypeRequired.class, RuleParameter.create("ignoreMethodNames", ""));

    assertTrue(rule.parameters.isEmpty());
  }

  @Test
  void keyOfTheRulesFixedBySonargroov40KeepsItsSuffix() throws Exception {
    assertEquals(
        "org.codenarc.rule.size.MethodSizeRule.fixed", rule(MethodSizeRule.class).fixedRuleKey());
    assertEquals(
        "org.codenarc.rule.imports.UnusedImportRule", rule(UnusedImportRule.class).fixedRuleKey());
  }

  private static Map<String, String> defaultValues(Rule rule) {
    return rule.parameters.stream()
        .collect(Collectors.toMap(RuleParameter::key, RuleParameter::defaultValue));
  }

  /** A rule as the converter builds it, with the given parameters as the documented ones. */
  private static Rule rule(Class<? extends AbstractRule> ruleClass, RuleParameter... documented)
      throws ReflectiveOperationException {
    Set<RuleParameter> parameters = new HashSet<>(Arrays.asList(documented));
    ParseResult documentation =
        new ParseResult() {
          @Override
          public boolean hasParameters() {
            return !parameters.isEmpty();
          }

          @Override
          public Set<RuleParameter> getParameters() {
            return parameters;
          }

          @Override
          public String getDescription() {
            return "<p>Description of the rule.</p>";
          }
        };
    String internalKey = StringUtils.removeEnd(ruleClass.getSimpleName(), "Rule");
    return new Rule(
        ruleClass, null, new Properties(), Collections.singletonMap(internalKey, documentation));
  }
}
