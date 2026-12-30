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

import com.google.auto.value.AutoValue;
import java.util.Comparator;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;

@AutoValue
public abstract class RuleParameter implements Comparable<RuleParameter> {

  private static final Comparator<RuleParameter> ORDER =
      Comparator.comparing(RuleParameter::key)
          .thenComparing(RuleParameter::description)
          .thenComparing(RuleParameter::defaultValue);

  public abstract String key();

  public abstract String description();

  public abstract String defaultValue();

  public static RuleParameter createEmpty() {
    return create("", "", "");
  }

  public static RuleParameter create(String key, String defaultValue) {
    return create(key, "", defaultValue);
  }

  public static RuleParameter create(String key, String description, String defaultValue) {
    return new AutoValue_RuleParameter(key, description, defaultValue);
  }

  public boolean isEmpty() {
    return StringUtils.isBlank(key())
        && StringUtils.isBlank(defaultValue())
        && StringUtils.isBlank(description());
  }

  public boolean hasDefaultValue() {
    return StringUtils.isNotBlank(defaultValue());
  }

  public RuleParameter withExpandedKey(String keyAdd) {
    return create(key() + keyAdd, description(), defaultValue());
  }

  public RuleParameter withNewDefaultValue(String newDefaultValue) {
    return create(key(), description(), newDefaultValue);
  }

  public RuleParameter withExpandedDescription(String descAdd) {
    String newDesc = description();
    newDesc += (newDesc.isEmpty() ? "" : " ") + descAdd;
    return create(key(), newDesc, defaultValue());
  }

  @Override
  public String toString() {
    return "RuleParameter [key="
        + key()
        + ", defaultValue="
        + defaultValue()
        + ", description="
        + StringUtils.abbreviate(description(), 30)
        + "]";
  }

  /** By key, and then by the other values, so that it only gives 0 for equal parameters. */
  @Override
  public int compareTo(RuleParameter o) {
    return ORDER.compare(this, o);
  }

  /** Equal parameters are the ones that {@link #compareTo} does not tell apart. */
  @Override
  public final boolean equals(Object o) {
    return o instanceof RuleParameter other && compareTo(other) == 0;
  }

  @Override
  public final int hashCode() {
    return Objects.hash(key(), description(), defaultValue());
  }
}
