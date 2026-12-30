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

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Tells whether a name says that it holds a secret: a password, a secret or a token. A name that
 * talks about the secret without holding it, such as its URL or the name of its header, does not.
 */
public final class SecretNames {

  /** Words that name a secret, as the alternatives of a regular expression. */
  public static final String DEFAULT_WORDS =
      "password|passwd|pwd|passphrase|secret|token|api[-_]?key|contrasena";

  /** Names that say where the secret is or how it is called, and the tokens that are not one. */
  private static final Pattern NOT_THE_SECRET =
      Pattern.compile(
          "(?i).*csrf.*"
              + "|(url|uri|endpoint|path|ruta|header|cabecera|name|nombre|alias|type|tipo).*"
              + "|.*(url|uri|endpoint|path|header|name|alias|field|param|parameter|property|prop"
              + "|type|prefix|suffix|format|length|expir\\w*|timeout|ttl|scope|file|label|id)");

  private static final Pattern ADDRESS = Pattern.compile("\\s*[a-zA-Z][a-zA-Z0-9+.-]*://.*");

  private SecretNames() {}

  /** The pattern of a list of words; the default one when the list is not a valid expression. */
  public static Pattern words(String list) {
    try {
      return Pattern.compile("(?i)(" + list + ")");
    } catch (PatternSyntaxException e) {
      return Pattern.compile("(?i)(" + DEFAULT_WORDS + ")");
    }
  }

  public static boolean isSecret(String name, Pattern words) {
    return name != null && words.matcher(name).find() && !NOT_THE_SECRET.matcher(name).matches();
  }

  /** A value written as it is: not empty, not a placeholder and not the address of a system. */
  public static boolean isWritten(String value) {
    String text = value.trim();
    return !text.isEmpty()
        && !text.contains("{{")
        && !text.contains("${")
        && !ADDRESS.matcher(text).matches();
  }
}
