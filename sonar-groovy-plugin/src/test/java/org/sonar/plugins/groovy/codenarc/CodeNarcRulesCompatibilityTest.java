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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codenarc.ruleset.XmlReaderRuleSet;
import org.junit.Test;
import org.sonar.api.server.rule.RulesDefinition;

/**
 * Checks the rules of rules.xml against the CodeNarc the plugin is built with: the catalog is a
 * generated file, and nothing else tells that it no longer matches the library.
 */
public class CodeNarcRulesCompatibilityTest {

  @Test
  public void everyRuleIsLoadedByCodeNarcWithItsDefaultParameters() {
    RulesDefinition.Context context = new RulesDefinition.Context();
    new CodeNarcRulesDefinition().define(context);

    List<String> problems = new ArrayList<>();
    for (RulesDefinition.Rule rule :
        context.repository(CodeNarcRulesDefinition.REPOSITORY_KEY).rules()) {
      try {
        check(rule, problems);
      } catch (Exception e) {
        problems.add(rule.key() + ": " + e);
      }
    }

    assertThat(problems).isEmpty();
  }

  private static void check(RulesDefinition.Rule rule, List<String> problems) throws Exception {
    // SONARGROOV-40 : key of rule having null parameters have been suffixed with ".fixed"
    String ruleClass = StringUtils.removeEnd(rule.key(), ".fixed");
    Object untouchedRule = Class.forName(ruleClass).getDeclaredConstructor().newInstance();

    // What the plugin gives to CodeNarc when the rule is active and no parameter was changed
    ActiveRulesBuilderWrapper activeRules = new ActiveRulesBuilderWrapper().addRule(rule.key());
    for (RulesDefinition.Param param : rule.params()) {
      if (param.defaultValue() != null) {
        activeRules.addParam(param.key(), param.defaultValue());
      }
    }
    StringWriter ruleSet = new StringWriter();
    new CodeNarcProfileExporter(ruleSet).exportProfile(activeRules.build());
    List<?> loadedRules = new XmlReaderRuleSet(new StringReader(ruleSet.toString())).getRules();
    if (loadedRules.size() != 1) {
      problems.add(rule.key() + ": " + loadedRules.size() + " rules loaded");
      return;
    }

    for (RulesDefinition.Param param : rule.params()) {
      if (InvokerHelper.getMetaClass(untouchedRule).getMetaProperty(param.key()) == null) {
        problems.add(rule.key() + ": the rule has no property '" + param.key() + "'");
      } else if (param.defaultValue() != null) {
        Object expected = InvokerHelper.getProperty(untouchedRule, param.key());
        Object actual = InvokerHelper.getProperty(loadedRules.get(0), param.key());
        if (!Objects.deepEquals(expected, actual)) {
          problems.add(
              rule.key()
                  + ": the default value of '"
                  + param.key()
                  + "' sets the property to ["
                  + InvokerHelper.toString(actual)
                  + "], the rule has ["
                  + InvokerHelper.toString(expected)
                  + "]");
        }
      }
    }
  }
}
