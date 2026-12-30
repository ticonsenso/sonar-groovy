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

import org.codenarc.rule.AbstractAstVisitorRule;

/**
 * Base of the CodeNarc rules that this plugin adds for the scripts of an integration flow. CodeNarc
 * asks every rule for a name and a priority, and sets them as properties.
 */
public abstract class IflowScriptRule extends AbstractAstVisitorRule {

  private String name;
  private int priority;
  private final Class<?> visitorClass;

  protected IflowScriptRule(String name, int priority, Class<?> visitorClass) {
    this.name = name;
    this.priority = priority;
    this.visitorClass = visitorClass;
  }

  /** For a rule that reads the text of the script instead of visiting its tree. */
  protected IflowScriptRule(String name, int priority) {
    this(name, priority, null);
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public void setName(String name) {
    this.name = name;
  }

  @Override
  public int getPriority() {
    return priority;
  }

  @Override
  public void setPriority(int priority) {
    this.priority = priority;
  }

  @Override
  protected Class<?> getAstVisitorClass() {
    return visitorClass;
  }
}
