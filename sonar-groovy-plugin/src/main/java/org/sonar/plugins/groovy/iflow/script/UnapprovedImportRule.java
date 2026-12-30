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
package org.sonar.plugins.groovy.iflow.script;

import java.util.Arrays;
import java.util.List;
import org.codehaus.groovy.ast.ImportNode;
import org.codenarc.rule.Violation;
import org.codenarc.source.SourceCode;
import org.codenarc.util.ImportUtil;

/**
 * A script that imports a class from outside the platform: one that is neither of the language, nor
 * of the script interfaces of the platform. Only the imports are read: a class named in the code
 * with its whole package is not seen.
 */
public class UnapprovedImportRule extends IflowScriptRule {

  public static final String NAME = "UnapprovedImport";

  /** The language and its libraries, the interfaces of the platform for scripts, and the log. */
  public static final String DEFAULT_ALLOWED_PACKAGES =
      "java.,javax.,groovy.,org.codehaus.groovy.,com.sap.gateway.ip.core.customdev.,"
          + "com.sap.it.api.,org.slf4j.,org.w3c.,org.xml.";

  private String allowedPackages = DEFAULT_ALLOWED_PACKAGES;

  public UnapprovedImportRule() {
    super(NAME, 3);
  }

  public String getAllowedPackages() {
    return allowedPackages;
  }

  public void setAllowedPackages(String allowedPackages) {
    this.allowedPackages = allowedPackages;
  }

  static List<String> packages(String list) {
    return Arrays.stream(list.split(","))
        .map(String::trim)
        .filter(name -> !name.isEmpty())
        .map(name -> name.endsWith(".") ? name : name + ".")
        .toList();
  }

  /** What an import brings: a class, or a package with its last dot when it brings all of it. */
  static String nameOf(ImportNode node) {
    return node.getType() == null ? node.getPackageName() : node.getType().getName();
  }

  @Override
  public void applyTo(SourceCode sourceCode, List<Violation> violations) {
    if (sourceCode.getAst() == null) {
      return;
    }
    List<String> allowed = packages(allowedPackages);
    for (ImportNode node : ImportUtil.getAllImports(sourceCode)) {
      String name = nameOf(node);
      if (name != null && allowed.stream().noneMatch((name + ".")::startsWith)) {
        violations.add(
            createViolationForImport(
                sourceCode,
                node,
                "El script importa "
                    + name
                    + ", que no es del lenguaje ni de las interfaces de la plataforma para"
                    + " scripts. Use una clase de la plataforma o un paso estándar del iFlow."));
      }
    }
  }
}
