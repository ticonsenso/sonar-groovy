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

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sonar.api.batch.fs.FileSystem;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.rule.ActiveRule;
import org.sonar.api.batch.sensor.Sensor;
import org.sonar.api.batch.sensor.SensorContext;
import org.sonar.api.batch.sensor.SensorDescriptor;
import org.sonar.api.batch.sensor.issue.NewIssue;
import org.sonar.api.batch.sensor.issue.NewIssueLocation;
import org.sonar.api.rule.RuleKey;
import org.sonar.plugins.groovy.iflow.DesignFiles.Address;
import org.sonar.plugins.groovy.iflow.DesignFiles.Property;

/**
 * Checks the design of an integration flow: the properties of its {@code .iflw} file and the
 * addresses of its WSDL files. It runs only in a project that has a design file; the WSDL files are
 * found by their extension because they belong to no language.
 */
public class IflowSensor implements Sensor {

  private static final Logger LOG = LoggerFactory.getLogger(IflowSensor.class);

  static final String WSDL_EXTENSION = "wsdl";
  static final String DEFAULT_ROLE = "ESBMessaging.send";

  private static final String ROLE_PROPERTY = "userRole";
  private static final String SENDER_AUTHENTICATION_PROPERTY = "senderAuthType";
  private static final String ROLE_BASED = "RoleBased";
  private static final String LOCATION_ID = "locationid";
  private static final String AUTHORIZATION = "Authorization";
  private static final String CONSTANT = "constant";

  /** Tables of a Content Modifier: the headers and the properties it writes, one per row. */
  private static final String HEADER_TABLE = "headerTable";

  private static final String PROPERTY_TABLE = "propertyTable";
  private static final Pattern ROW = Pattern.compile("<row>(.*?)</row>", Pattern.DOTALL);
  private static final Pattern CELL =
      Pattern.compile("<cell id='([^']*)'>(.*?)</cell>", Pattern.DOTALL);

  @Override
  public void describe(SensorDescriptor descriptor) {
    descriptor.onlyOnLanguage(Iflow.KEY).name("iFlow design");
  }

  @Override
  public void execute(SensorContext context) {
    FileSystem files = context.fileSystem();
    Run run = new Run(context);
    int designs = 0;
    for (InputFile design : files.inputFiles(files.predicates().hasLanguage(Iflow.KEY))) {
      designs++;
      run.checkDesign(design);
    }
    int wsdls = 0;
    for (InputFile wsdl : files.inputFiles(files.predicates().hasExtension(WSDL_EXTENSION))) {
      wsdls++;
      run.checkWsdl(wsdl);
    }
    LOG.info(
        "iFlow design: {} design file(s) and {} WSDL file(s) checked, {} issue(s)",
        designs,
        wsdls,
        run.issues);
  }

  @Override
  public String toString() {
    return "iFlow design";
  }

  /** A value written in the design: not empty, not a parameter and not built while running. */
  static boolean isFixed(String value) {
    return !value.isBlank() && !value.contains("{{") && !value.contains("${");
  }

  /** One execution of the sensor, with the active rules and their parameters. */
  private static final class Run {

    private final SensorContext context;
    private final ActiveRule wsdlAddress;
    private final ActiveRule address;
    private final ActiveRule credentialName;
    private final ActiveRule locationId;
    private final ActiveRule senderRole;
    private final ActiveRule secret;
    private final Set<String> wsdlIgnoredHosts;
    private final Set<String> ignoredHosts;
    private final Set<String> hostProperties;
    private final Pattern credentialProperties;
    private final Pattern secretWords;
    private int issues;

    Run(SensorContext context) {
      this.context = context;
      wsdlAddress = active(IflowRulesDefinition.WSDL_FIXED_ADDRESS);
      address = active(IflowRulesDefinition.FIXED_ADDRESS);
      credentialName = active(IflowRulesDefinition.FIXED_CREDENTIAL_NAME);
      locationId = active(IflowRulesDefinition.FIXED_LOCATION_ID);
      senderRole = active(IflowRulesDefinition.DEFAULT_SENDER_ROLE);
      secret = active(IflowRulesDefinition.FIXED_SECRET);
      wsdlIgnoredHosts =
          Addresses.hosts(
              param(
                  wsdlAddress,
                  IflowRulesDefinition.IGNORED_HOSTS,
                  Addresses.DEFAULT_IGNORED_HOSTS));
      ignoredHosts =
          Addresses.hosts(
              param(address, IflowRulesDefinition.IGNORED_HOSTS, Addresses.DEFAULT_IGNORED_HOSTS));
      hostProperties =
          Addresses.hosts(
              param(
                  address,
                  IflowRulesDefinition.HOST_PROPERTIES,
                  IflowRulesDefinition.DEFAULT_HOST_PROPERTIES));
      credentialProperties = credentialProperties();
      secretWords =
          SecretNames.words(
              param(secret, IflowRulesDefinition.SECRET_WORDS, SecretNames.DEFAULT_WORDS));
    }

    private ActiveRule active(String key) {
      return context.activeRules().find(RuleKey.of(IflowRulesDefinition.REPOSITORY_KEY, key));
    }

    private static String param(ActiveRule rule, String key, String defaultValue) {
      String value = rule == null ? null : rule.param(key);
      return value == null ? defaultValue : value;
    }

    private Pattern credentialProperties() {
      String expression =
          param(
              credentialName,
              IflowRulesDefinition.CREDENTIAL_PROPERTIES,
              IflowRulesDefinition.DEFAULT_CREDENTIAL_PROPERTIES);
      try {
        return Pattern.compile(expression);
      } catch (PatternSyntaxException e) {
        LOG.warn(
            "The parameter {} of the rule {} is not a regular expression; its default value is"
                + " used",
            IflowRulesDefinition.CREDENTIAL_PROPERTIES,
            IflowRulesDefinition.FIXED_CREDENTIAL_NAME);
        return Pattern.compile(IflowRulesDefinition.DEFAULT_CREDENTIAL_PROPERTIES);
      }
    }

    void checkDesign(InputFile design) {
      List<Property> properties;
      try (InputStream input = design.inputStream()) {
        properties = DesignFiles.properties(input);
      } catch (IOException e) {
        notRead(design);
        return;
      }
      Map<Integer, String> senderAuthentication = new HashMap<>();
      for (Property property : properties) {
        if (SENDER_AUTHENTICATION_PROPERTY.equals(property.key())) {
          senderAuthentication.put(property.group(), property.value().trim());
        }
      }
      for (Property property : properties) {
        checkAddress(design, property);
        checkCredentialName(design, property);
        checkLocationId(design, property);
        checkSenderRole(design, property, senderAuthentication.get(property.group()));
        checkSecret(design, property);
      }
    }

    private void checkAddress(InputFile design, Property property) {
      String key = property.key().toLowerCase(Locale.ROOT);
      if (address == null || key.contains("namespace")) {
        return;
      }
      String found = Addresses.find(property.value(), ignoredHosts);
      if (found != null) {
        report(
            design,
            address,
            property,
            "la propiedad "
                + property.key()
                + " tiene escrita la dirección "
                + found
                + ". Use un parámetro externalizado.");
      } else if (hostProperties.contains(key) && isFixed(property.value())) {
        report(
            design,
            address,
            property,
            "la propiedad "
                + property.key()
                + " tiene escrito el servidor. Use un parámetro externalizado.");
      }
    }

    private void checkCredentialName(InputFile design, Property property) {
      if (credentialName != null
          && credentialProperties.matcher(property.key()).matches()
          && isFixed(property.value())) {
        report(
            design,
            credentialName,
            property,
            "la propiedad "
                + property.key()
                + " tiene escrito el nombre de la credencial o del origen de datos. Use un"
                + " parámetro externalizado.");
      }
    }

    private void checkLocationId(InputFile design, Property property) {
      String key = property.key().replace("_", "").toLowerCase(Locale.ROOT);
      if (locationId != null && LOCATION_ID.equals(key) && isFixed(property.value())) {
        report(
            design,
            locationId,
            property,
            "el Location ID está escrito en el diseño. Use un parámetro externalizado.");
      }
    }

    private void checkSenderRole(InputFile design, Property property, String authentication) {
      if (senderRole != null
          && ROLE_PROPERTY.equals(property.key())
          && DEFAULT_ROLE.equals(property.value().trim())
          && (authentication == null || ROLE_BASED.equalsIgnoreCase(authentication))) {
        report(
            design,
            senderRole,
            property,
            "el canal emisor exige el rol "
                + DEFAULT_ROLE
                + ", que autoriza a llamar a cualquier iFlow del tenant. Exija un rol propio"
                + " del sistema que llama.");
      }
    }

    private void checkSecret(InputFile design, Property property) {
      boolean headers = HEADER_TABLE.equals(property.key());
      if (secret == null || !(headers || PROPERTY_TABLE.equals(property.key()))) {
        return;
      }
      Matcher row = ROW.matcher(property.value());
      while (row.find()) {
        Map<String, String> cells = new HashMap<>();
        Matcher cell = CELL.matcher(row.group(1));
        while (cell.find()) {
          cells.put(cell.group(1), cell.group(2).trim());
        }
        String name = cells.getOrDefault("Name", "");
        if (CONSTANT.equalsIgnoreCase(cells.get("Type"))
            && SecretNames.isWritten(cells.getOrDefault("Value", ""))
            && (AUTHORIZATION.equalsIgnoreCase(name) || SecretNames.isSecret(name, secretWords))) {
          report(
              design,
              secret,
              property,
              (headers ? "la cabecera " : "la propiedad ")
                  + name
                  + " recibe un valor escrito en el diseño. Un secreto se guarda como"
                  + " credencial del tenant y lo usa el adaptador.");
        }
      }
    }

    void checkWsdl(InputFile wsdl) {
      if (wsdlAddress == null) {
        return;
      }
      List<Address> addresses;
      try (InputStream input = wsdl.inputStream()) {
        addresses = DesignFiles.addresses(input);
      } catch (IOException e) {
        notRead(wsdl);
        return;
      }
      for (Address found : addresses) {
        String system = Addresses.find(found.location(), wsdlIgnoredHosts);
        if (system != null) {
          save(
              wsdl,
              wsdlAddress,
              found.line(),
              "El WSDL trae escrita la dirección "
                  + system
                  + " en location. Deje un valor que no nombre ningún sistema y ponga la"
                  + " dirección real en el adaptador, con un parámetro externalizado.");
        }
      }
    }

    private void report(InputFile design, ActiveRule rule, Property property, String message) {
      String owner = property.owner().isEmpty() ? "El diseño" : "«" + property.owner() + "»";
      save(design, rule, property.line(), owner + ": " + message);
    }

    private void save(InputFile file, ActiveRule rule, int line, String message) {
      NewIssue issue = context.newIssue().forRule(rule.ruleKey());
      NewIssueLocation location = issue.newLocation().on(file).message(message);
      if (line >= 1 && line <= file.lines()) {
        location.at(file.selectLine(line));
      }
      issue.at(location).save();
      issues++;
    }

    private static void notRead(InputFile file) {
      LOG.warn("{} could not be read as XML: its design rules were not checked", file);
    }
  }
}
