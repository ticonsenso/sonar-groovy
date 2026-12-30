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

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.Sets;
import groovy.lang.GroovyRuntimeException;
import java.util.*;
import org.apache.commons.lang3.StringUtils;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codenarc.rule.AbstractRule;
import org.codenarc.util.PropertyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Rule {

  private static final Logger log = LoggerFactory.getLogger(Rule.class);

  public final AbstractRule ruleInstance;
  public final String key;
  public final String internalKey;
  public final String name;
  public final String description;
  public final String severity;
  public final String type;
  public final String version;
  public final Set<String> tags;
  public final Set<RuleParameter> parameters;

  /**
   * SONARGROOV-40: the key of these rules, which had parameters with a null default value, has the
   * suffix ".fixed". The suffix is kept whatever the parameters of the rule look like now, because
   * quality profiles refer to rules by key.
   */
  private static final String[] FIXED_RULES_WITH_NULL_PARAMETERS = {
    "org.codenarc.rule.design.PrivateFieldCouldBeFinalRule",
    "org.codenarc.rule.generic.IllegalRegexRule",
    "org.codenarc.rule.generic.RequiredRegexRule",
    "org.codenarc.rule.generic.RequiredStringRule",
    "org.codenarc.rule.generic.StatelessClassRule",
    "org.codenarc.rule.generic.IllegalPackageReferenceRule",
    "org.codenarc.rule.generic.IllegalClassReferenceRule",
    "org.codenarc.rule.generic.IllegalClassMemberRule",
    "org.codenarc.rule.generic.IllegalStringRule",
    "org.codenarc.rule.generic.IllegalSubclassRule",
    "org.codenarc.rule.grails.GrailsPublicControllerMethodRule",
    "org.codenarc.rule.junit.SpockIgnoreRestUsedRule",
    "org.codenarc.rule.junit.JUnitPublicPropertyRule",
    "org.codenarc.rule.naming.AbstractClassNameRule",
    "org.codenarc.rule.naming.FieldNameRule",
    "org.codenarc.rule.naming.InterfaceNameRule",
    "org.codenarc.rule.naming.MethodNameRule",
    "org.codenarc.rule.naming.ParameterNameRule",
    "org.codenarc.rule.naming.PropertyNameRule",
    "org.codenarc.rule.naming.VariableNameRule",
    "org.codenarc.rule.naming.PackageNameMatchesFilePathRule",
    "org.codenarc.rule.size.CyclomaticComplexityRule",
    "org.codenarc.rule.size.MethodSizeRule",
    "org.codenarc.rule.size.CrapMetricRule",
    "org.codenarc.rule.size.AbcMetricRule",
    "org.codenarc.rule.unused.UnusedVariableRule"
  };

  public Rule(
      Class<? extends AbstractRule> ruleClass,
      String since,
      Properties props,
      Map<String, ? extends ParseResult> parametersByRule)
      throws ReflectiveOperationException {
    ruleInstance = ruleClass.newInstance();
    key = ruleClass.getCanonicalName();
    internalKey = StringUtils.removeEnd(ruleClass.getSimpleName(), "Rule");
    name = cleanName(internalKey);
    severity = severity(ruleInstance.getPriority());
    tags = getTags(key, internalKey);
    type = type(key, tags);
    version = since;

    ParseResult dataFromAptFile = parametersByRule.get(internalKey);
    String descriptionFromProperty = props.getProperty(internalKey + ".description.html");
    description = extractDescription(dataFromAptFile, descriptionFromProperty);
    parameters = extractParameters(dataFromAptFile, descriptionFromProperty);
  }

  private static String cleanName(String internalKey) {
    String result = StringUtils.join(StringUtils.splitByCharacterTypeCamelCase(internalKey), ' ');
    return result.replace("J Unit", "JUnit");
  }

  private Set<RuleParameter> extractParameters(ParseResult results, String description)
      throws ReflectiveOperationException {
    Map<String, RuleParameter> documentedParameters = Maps.newHashMap();
    addParameters(results, documentedParameters);

    String[] params1 = StringUtils.substringsBetween(description, "<em>", "</em> property");
    if (params1 != null) {
      for (int i = 0; i < params1.length; i++) {
        String paramName = params1[i];
        if (paramName.contains("<em>")) {
          params1[i] = paramName.substring(paramName.lastIndexOf("<em>") + 4);
        }
      }
      addParameters(params1, documentedParameters);
    }
    String[] params2 = StringUtils.substringsBetween(description, "configured in <em>", "</em>");
    if (params2 != null) {
      addParameters(params2, documentedParameters);
    }
    if (StringUtils.contains(description, "length property")) {
      addParameter("length", documentedParameters);
    }
    if (StringUtils.contains(description, "sameLine property")) {
      addParameter("sameLine", documentedParameters);
    }

    Set<RuleParameter> result = Sets.newHashSet();
    for (RuleParameter documented : documentedParameters.values()) {
      if (!hasProperty(documented.key())) {
        // CodeNarc refuses a ruleset that sets a property the rule does not have
        log.warn("{}: no property '{}', the parameter is left out", key, documented.key());
        continue;
      }
      String defaultValue = defaultValue(documented.key());
      if (isAnotherValue(documented.defaultValue(), defaultValue)) {
        log.info(
            "{}: the default value of '{}' is [{}], the documentation says [{}]",
            key,
            documented.key(),
            defaultValue,
            documented.defaultValue());
      }
      result.add(documented.withNewDefaultValue(defaultValue));
    }
    return result;
  }

  private static void addParameters(ParseResult results, Map<String, RuleParameter> parameters) {
    if (results.hasParameters()) {
      for (RuleParameter param : results.getParameters()) {
        parameters.put(param.key(), param);
      }
    }
  }

  private static void addParameters(
      String[] parameterNames, Map<String, RuleParameter> parameters) {
    for (String parameterName : parameterNames) {
      addParameter(parameterName, parameters);
    }
  }

  private static void addParameter(String parameterName, Map<String, RuleParameter> parameters) {
    parameters.putIfAbsent(parameterName, RuleParameter.create(parameterName, ""));
  }

  /** The documentation writes "null" for a property that has no value. */
  private static boolean isAnotherValue(String documented, String actual) {
    String expected = "null".equals(documented) ? "" : StringUtils.trimToEmpty(documented);
    return !expected.isEmpty() && !expected.equals(actual);
  }

  private boolean hasProperty(String parameterName) {
    return InvokerHelper.getMetaClass(ruleInstance).getMetaProperty(parameterName) != null;
  }

  /**
   * The default value of a parameter is the value its property has in a new instance of the rule.
   * The text found in the documentation is not used because it is written for a reader: it may be
   * quoted, explained or outdated, and CodeNarc would take it literally.
   *
   * <p>The plugin sends the parameters to CodeNarc as text, in a ruleset file. So the value is only
   * given when CodeNarc, reading that text, sets the property to the very same value. Otherwise the
   * parameter has no default value, which makes the plugin leave the property untouched.
   */
  private String defaultValue(String parameterName) throws ReflectiveOperationException {
    Object value;
    try {
      value = InvokerHelper.getProperty(ruleInstance, parameterName);
    } catch (GroovyRuntimeException e) {
      // the property can be set but not read
      return "";
    }
    String text = asText(value);
    if (StringUtils.isBlank(text)) {
      return "";
    }
    AbstractRule otherInstance = ruleInstance.getClass().getDeclaredConstructor().newInstance();
    try {
      PropertyUtil.setPropertyFromString(otherInstance, parameterName, text);
      if (Objects.deepEquals(value, InvokerHelper.getProperty(otherInstance, parameterName))) {
        return text;
      }
    } catch (Exception e) {
      // CodeNarc can not set the property from this text
    }
    log.warn(
        "{}: the value of '{}' can not be given as text, the parameter gets no default value",
        key,
        parameterName);
    return "";
  }

  private static String asText(Object value) {
    if (value == null) {
      return "";
    }
    if (value instanceof Object[] array) {
      return StringUtils.join(array, ',');
    }
    if (value instanceof Collection<?> collection) {
      return StringUtils.join(collection, ',');
    }
    return String.valueOf(value);
  }

  private String extractDescription(ParseResult dataFromAptFile, String property) {
    String result = property;
    if (dataFromAptFile != null && StringUtils.isNotBlank(dataFromAptFile.getDescription())) {
      result = dataFromAptFile.getDescription();
    }
    return cleanDescription(result);
  }

  /** In CodeNarc the priority 1 is the highest and 3 the lowest. */
  static String severity(int priority) {
    switch (priority) {
      case 1:
        return "CRITICAL";
      case 2:
        return "MAJOR";
      case 3:
        return "MINOR";
      default:
        throw new IllegalStateException("Should never happen");
    }
  }

  /** The category of a rule is the last package of its class, such as "imports". */
  private static String codeNarcCategory(String key) {
    String[] split = key.split("\\.");
    return split[split.length - 2];
  }

  /**
   * The type is written in the catalog. Without it, SonarQube takes any rule with the tag "bug" as
   * a bug, and no rule should be a bug just because its category has no tag of its own.
   */
  private static String type(String key, Set<String> tags) {
    if (tags.contains("bug")) {
      return "BUG";
    }
    if ("security".equals(codeNarcCategory(key))) {
      return "VULNERABILITY";
    }
    return "CODE_SMELL";
  }

  private static Set<String> getTags(String key, String internalKey) {
    String codeNarcCategory = codeNarcCategory(key);
    Set<String> results = Sets.newHashSet();

    switch (codeNarcCategory) {
      case "unnecessary":
        results.add("clumsy");
        break;
      case "formatting", "naming":
        results.add("convention");
        break;
      case "concurrency":
        results.add("multi-threading");
        break;
      case "exceptions":
        results.add("error-handling");
        break;
      case "basic":
        results.addAll(handleBasicCategory(internalKey));
        break;
      case "security":
        // no tag: "security" is reserved by SonarQube, which removes it from the rule
        break;
      default:
        results.add(codeNarcCategory);
        break;
    }
    return results;
  }

  private static Set<String> handleBasicCategory(String internalKey) {
    Set<String> results = Sets.newHashSet();
    if (internalKey.startsWith("Empty")) {
      results.add("unused");
    } else if (internalKey.startsWith("Broken")) {
      results.add("bug");
    } else if (internalKey.startsWith("Equals")) {
      results.add("pitfall");
    } else if (internalKey.contains("Get") && !internalKey.startsWith("Get")) {
      results.add("bug");
    } else if (internalKey.endsWith("FinallyBlock")) {
      results.add("error-handling");
    } else {
      results.addAll(handleParticularCases(internalKey));
    }
    return results;
  }

  private static Set<String> handleParticularCases(String internalKey) {
    Set<String> results = Sets.newHashSet();
    if ("DeadCode".equals(internalKey)) {
      results.add("unused");
    } else if ("ExplicitGarbageCollection".equals(internalKey)) {
      results.add("unpredictable");
    } else if ("HardCodedWindowsFileSeparator".equals(internalKey)
        || "HardCodedWindowsRootDirectory".equals(internalKey)) {
      results.add("pitfall");
    } else if ("ForLoopShouldBeWhileLoop".equals(internalKey)) {
      results.add("clumsy");
    } else if ("ClassForName".equals(internalKey)) {
      results.add("leak");
      results.add("owasp-a1");
    } else {
      results.add("bug");
    }
    return results;
  }

  private String cleanDescription(String description) {
    String copy = description;
    String[] refToParams = StringUtils.substringsBetween(description, " (${rule.", "})");
    if (refToParams != null) {
      for (String ref : refToParams) {
        String paramRef = " (${rule." + ref + "})";
        copy = copy.replace(paramRef, "");
      }
    }
    return handleUrls(copy);
  }

  /**
   * Covers URLs such as:
   * {{http://blog.bjhargrave.com/2007/09/classforname-caches-defined-class-in.html}} <--- direct
   * link {{{http://en.wikipedia.org/wiki/Double-checked_locking}}} <--- direct link
   * {{{http://jira.codehaus.org/browse/JETTY-352}JETTY-352}} <--- renamed link
   */
  private String handleUrls(String description) {
    String result = description;
    for (String url : extractUrls(description)) {
      boolean trailingAcc = url.startsWith("{http") && isFollowedByBrace(result, url);
      result =
          result.replace("{{" + url + "}}" + (trailingAcc ? "}" : ""), asLink(url, trailingAcc));
    }
    return result;
  }

  /** Tells a direct link in three braces from a renamed link, where the name follows the URL. */
  private static boolean isFollowedByBrace(String text, String url) {
    return '}' == text.charAt(text.indexOf(url) + url.length() + 2);
  }

  private static String asLink(String url, boolean trailingAcc) {
    if (!url.startsWith("{")) {
      return "<a>" + url + "</a>";
    }
    if (url.startsWith("{http")) {
      return trailingAcc
          ? "<a>" + url.substring(1) + "</a>"
          : "<a href=\"" + url.replace("{", "").replace("}", "\">") + "</a>";
    }
    if (url.startsWith("{./")) {
      return "<a href=\"http://codenarc.sourceforge.net/"
          + url.replace("{./", "").replace("}", "\">")
          + "</a>";
    }
    return url;
  }

  private static String[] extractUrls(String description) {
    List<String> urls = Lists.newArrayList();
    int start = description.indexOf("{{");
    while (start != -1) {
      int end = description.indexOf("}}", start);
      if (end == -1) {
        break;
      }
      urls.add(description.substring(start + 2, end));
      start = description.indexOf("{{", end);
    }
    if (urls.isEmpty()) {
      return new String[] {};
    }
    return urls.toArray(new String[urls.size()]);
  }

  public String fixedRuleKey() {
    if (isPartOfFixedRules()) {
      return key + ".fixed";
    }
    return key;
  }

  private boolean isPartOfFixedRules() {
    return Arrays.stream(FIXED_RULES_WITH_NULL_PARAMETERS).anyMatch(key::equals);
  }
}
