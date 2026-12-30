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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The tables of a Content Modifier: the headers and the properties it writes, one per row. Each row
 * says what it does (Action), the name it writes (Name), where the value comes from (Type) and the
 * value (Value).
 */
final class Tables {

  static final String HEADERS = "headerTable";
  static final String PROPERTIES = "propertyTable";
  static final String CONSTANT = "constant";

  private static final Pattern ROW = Pattern.compile("<row>(.*?)</row>", Pattern.DOTALL);
  private static final Pattern CELL =
      Pattern.compile("<cell id='([^']*)'>(.*?)</cell>", Pattern.DOTALL);

  private Tables() {}

  static boolean isTable(String property) {
    return HEADERS.equals(property) || PROPERTIES.equals(property);
  }

  /** The rows of the value of a table, each one as its cells by name. */
  static List<Map<String, String>> rows(String table) {
    List<Map<String, String>> rows = new ArrayList<>();
    Matcher row = ROW.matcher(table);
    while (row.find()) {
      Map<String, String> cells = new HashMap<>();
      Matcher cell = CELL.matcher(row.group(1));
      while (cell.find()) {
        cells.put(cell.group(1), cell.group(2).trim());
      }
      rows.add(cells);
    }
    return rows;
  }

  static boolean isConstant(Map<String, String> row) {
    return CONSTANT.equalsIgnoreCase(row.get("Type"));
  }

  static String name(Map<String, String> row) {
    return row.getOrDefault("Name", "");
  }

  static String value(Map<String, String> row) {
    return row.getOrDefault("Value", "");
  }
}
