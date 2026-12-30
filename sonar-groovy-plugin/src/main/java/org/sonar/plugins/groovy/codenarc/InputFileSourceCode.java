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

import org.codenarc.source.SourceString;

/**
 * The text of a file with its path and its name, for CodeNarc. Some rules need them: the ones that
 * compare with the name of the file and the ones that only apply to the files whose path matches a
 * pattern.
 */
class InputFileSourceCode extends SourceString {

  InputFileSourceCode(String text, String path, String name) {
    super(text, path, name);
  }

  /**
   * CodeNarc writes this in its log when it can not compile the file. The parent class returns the
   * whole text of the file, which has no place in a log.
   */
  @Override
  public String toString() {
    return "InputFileSourceCode[" + getPath() + "]";
  }
}
