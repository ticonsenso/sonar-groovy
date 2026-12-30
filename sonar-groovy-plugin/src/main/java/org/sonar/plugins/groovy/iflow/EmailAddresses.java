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

/**
 * Tells whether a text has the address of a mailbox. The user and the password that an address of a
 * system carries before its host have the same shape and are not one.
 */
public final class EmailAddresses {

  private static final Pattern ADDRESS =
      Pattern.compile(
          "(?<![\\w.+:/@-])[\\w.+-]*[A-Za-z0-9_]@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");

  private EmailAddresses() {}

  public static boolean isIn(String text) {
    return ADDRESS.matcher(text).find();
  }
}
