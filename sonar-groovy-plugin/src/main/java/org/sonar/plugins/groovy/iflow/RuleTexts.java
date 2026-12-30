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

import org.sonar.api.server.rule.RuleDescriptionSection;
import org.sonar.api.server.rule.RuleDescriptionSection.RuleDescriptionSectionKeys;
import org.sonar.api.server.rule.RulesDefinition.NewRule;

/**
 * Description of a rule in two parts, why it is a problem and how to fix it. Both go as sections,
 * that SonarQube shows apart, and together as the description for the places that show only one.
 */
public final class RuleTexts {

  static final String WHY_TITLE = "<h2>Por qué es un problema</h2>";
  static final String HOW_TITLE = "<h2>Cómo corregirlo</h2>";

  private RuleTexts() {}

  public static void describe(NewRule rule, String why, String how) {
    rule.setHtmlDescription(WHY_TITLE + why + HOW_TITLE + how);
    rule.addDescriptionSection(section(RuleDescriptionSectionKeys.ROOT_CAUSE_SECTION_KEY, why));
    rule.addDescriptionSection(section(RuleDescriptionSectionKeys.HOW_TO_FIX_SECTION_KEY, how));
  }

  private static RuleDescriptionSection section(String key, String html) {
    return RuleDescriptionSection.builder().sectionKey(key).htmlContent(html).build();
  }
}
