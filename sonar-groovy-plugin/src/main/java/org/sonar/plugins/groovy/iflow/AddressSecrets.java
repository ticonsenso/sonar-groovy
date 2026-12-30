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

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds a secret that travels inside an address: as the password before the host, or as a parameter
 * of its query. The text of a form sent as the body of a request has the same shape as a query and
 * is not one, so a parameter counts only after the question mark that opens the query.
 */
public final class AddressSecrets {

  private static final Pattern PASSWORD_BEFORE_HOST =
      Pattern.compile("[a-zA-Z][a-zA-Z0-9+.-]{1,15}://[^\\s/?#\"'<>@:]+:[^\\s/?#\"'<>@]+@");
  private static final Pattern PARAMETER = Pattern.compile("([?&])([A-Za-z_][\\w.-]*)=");

  private AddressSecrets() {}

  /** Whether the text has an address with a user and a password before its host. */
  public static boolean hasPassword(String text) {
    return PASSWORD_BEFORE_HOST.matcher(text).find();
  }

  /**
   * The name of the first parameter of a query whose name says it holds a secret, or null.
   *
   * @param isQuery whether the whole text is a query, with no question mark before it
   */
  public static String parameter(String text, Pattern words, boolean isQuery) {
    String whole = isQuery ? "?" + text : text;
    Matcher parameter = PARAMETER.matcher(whole);
    while (parameter.find()) {
      String before = whole.substring(0, parameter.start() + 1);
      if (SecretNames.isSecret(parameter.group(2), words) && insideAQuery(before)) {
        return parameter.group(2);
      }
    }
    return null;
  }

  /** The text ends inside a query when a question mark opens it with no blank after. */
  private static boolean insideAQuery(String before) {
    int question = before.lastIndexOf('?');
    return question >= 0 && before.substring(question).chars().noneMatch(Character::isWhitespace);
  }
}
