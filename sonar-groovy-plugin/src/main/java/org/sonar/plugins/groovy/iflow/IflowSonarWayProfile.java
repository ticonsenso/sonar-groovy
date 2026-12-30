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

import org.sonar.api.server.profile.BuiltInQualityProfilesDefinition;

/** The profile of the design of an integration flow, with the rules that apply to any flow. */
public class IflowSonarWayProfile implements BuiltInQualityProfilesDefinition {

  public static final String NAME = "Sonar way";

  @Override
  public void define(Context context) {
    NewBuiltInQualityProfile profile = context.createBuiltInQualityProfile(NAME, Iflow.KEY);
    profile.setDefault(true);
    IflowRulesDefinition.defaultProfileKeys()
        .forEach(key -> profile.activateRule(IflowRulesDefinition.REPOSITORY_KEY, key));
    profile.done();
  }
}
