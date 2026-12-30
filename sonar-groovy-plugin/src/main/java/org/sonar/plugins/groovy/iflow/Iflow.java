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

import java.util.Arrays;
import java.util.List;
import org.sonar.api.config.Configuration;
import org.sonar.api.config.PropertyDefinition;
import org.sonar.api.resources.AbstractLanguage;

/**
 * The design of an integration flow of SAP Cloud Integration: the {@code .iflw} file. A project
 * that has one is an integration flow, and only then the design rules run; that is why the WSDL
 * files, that many other projects have, are not files of this language.
 */
public class Iflow extends AbstractLanguage {

  public static final String KEY = "iflow";
  public static final String NAME = "iFlow";

  /**
   * The scanner looks for the file suffixes of a language in the property {@code sonar.[language
   * key].file.suffixes}, so this name has to follow {@link #KEY}.
   */
  public static final String FILE_SUFFIXES_KEY = "sonar." + KEY + ".file.suffixes";

  static final String DEFAULT_FILE_SUFFIXES = ".iflw";

  private final Configuration settings;

  public Iflow(Configuration settings) {
    super(KEY, NAME);
    this.settings = settings;
  }

  @Override
  public String[] getFileSuffixes() {
    String[] suffixes =
        Arrays.stream(settings.getStringArray(FILE_SUFFIXES_KEY))
            .map(String::trim)
            .filter(suffix -> !suffix.isEmpty())
            .map(suffix -> suffix.startsWith(".") ? suffix : "." + suffix)
            .toArray(String[]::new);
    return suffixes.length == 0 ? new String[] {DEFAULT_FILE_SUFFIXES} : suffixes;
  }

  public static List<Object> getExtensions() {
    return Arrays.asList(
        Iflow.class,
        IflowRulesDefinition.class,
        IflowSonarWayProfile.class,
        IflowSensor.class,
        PropertyDefinition.builder(FILE_SUFFIXES_KEY)
            .name("File suffixes")
            .description(
                "Comma-separated list of suffixes of the design file of an integration flow. With"
                    + " an empty list, the default suffix ("
                    + DEFAULT_FILE_SUFFIXES
                    + ") is used.")
            .category(NAME)
            .subCategory("Base")
            .onConfigScopes(PropertyDefinition.ConfigScope.PROJECT)
            .defaultValue(DEFAULT_FILE_SUFFIXES)
            .multiValues(true)
            .build());
  }
}
