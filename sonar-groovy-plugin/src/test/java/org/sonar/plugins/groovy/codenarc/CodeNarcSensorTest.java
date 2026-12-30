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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.fs.InputFile.Type;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.batch.sensor.internal.DefaultSensorDescriptor;
import org.sonar.api.batch.sensor.internal.SensorContextTester;
import org.sonar.api.config.internal.MapSettings;
import org.sonar.plugins.groovy.foundation.Groovy;
import org.sonar.plugins.groovy.foundation.GroovyFileSystem;
import org.sonar.plugins.groovy.iflow.script.HardCodedAddressRule;
import org.sonar.plugins.groovy.iflow.script.HardCodedCatalogRule;

public class CodeNarcSensorTest {
  @Rule public TemporaryFolder temp = new TemporaryFolder();

  private SensorContextTester sensorContextTester;
  private MapSettings settings = new MapSettings();

  @Before
  public void setUp() throws Exception {
    sensorContextTester = SensorContextTester.create(temp.newFolder());
    sensorContextTester.fileSystem().setWorkDir(temp.newFolder().toPath());

    sensorContextTester.setSettings(settings);
  }

  @Test
  public void test_description() {
    CodeNarcSensor sensor =
        new CodeNarcSensor(null, new GroovyFileSystem(sensorContextTester.fileSystem()));
    DefaultSensorDescriptor defaultSensorDescriptor = new DefaultSensorDescriptor();
    sensor.describe(defaultSensorDescriptor);
    assertThat(defaultSensorDescriptor.languages()).containsOnly(Groovy.KEY);
  }

  @Test
  public void should_parse() throws Exception {

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper()
            .addRule("BooleanInstantiation")
            .addRule("DuplicateImport")
            .addRule("EmptyCatchBlock")
            .addRule("EmptyElseBlock")
            .addRule("EmptyFinallyBlock")
            .addRule("EmptyForStatement")
            .addRule("EmptyIfStatement")
            .addRule("EmptyTryBlock")
            .addRule("EmptyWhileStatement")
            .addRule("ImportFromSamePackage")
            .addRule("ReturnFromFinallyBlock")
            .addRule("StringInstantiation")
            .addRule("ThrowExceptionFromFinallyBlock")
            .addRule("UnnecessaryGroovyImport")
            .addRule("UnusedImport");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    Path reportUpdated = getReportWithUpdatedSourceDir();
    settings.setProperty(
        CodeNarcSensor.CODENARC_REPORT_PATHS, reportUpdated.toAbsolutePath().toString());

    addFileWithFakeContent("src/org/codenarc/sample/domain/SampleDomain.groovy");
    addFileWithFakeContent("src/org/codenarc/sample/service/NewService.groovy");
    addFileWithFakeContent("src/org/codenarc/sample/service/OtherService.groovy");
    addFileWithFakeContent("src/org/codenarc/sample/service/SampleService.groovy");

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).hasSize(17);
  }

  @Test
  public void should_parse_but_not_add_issue_if_rule_not_found() throws Exception {

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper().addRule("UnknownRule");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    Path reportUpdated = getReportWithUpdatedSourceDir();
    settings.setProperty(
        CodeNarcSensor.CODENARC_REPORT_PATHS, reportUpdated.toAbsolutePath().toString());

    addFileWithFakeContent("src/org/codenarc/sample/domain/SampleDomain.groovy");
    addFileWithFakeContent("src/org/codenarc/sample/service/NewService.groovy");
    addFileWithFakeContent("src/org/codenarc/sample/service/OtherService.groovy");
    addFileWithFakeContent("src/org/codenarc/sample/service/SampleService.groovy");

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).isEmpty();
  }

  @Test
  public void should_parse_but_not_add_issue_if_inputFile_not_found() throws Exception {

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper().addRule("BooleanInstantiation");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    Path reportUpdated = getReportWithUpdatedSourceDir();
    settings.setProperty(
        CodeNarcSensor.CODENARC_REPORT_PATHS, reportUpdated.toAbsolutePath().toString());

    addFileWithFakeContent("src/org/codenarc/sample/domain/Unknown.groovy");

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).isEmpty();
  }

  @Test
  public void should_run_code_narc() throws IOException {

    addFileWithContent("src/sample.groovy", "package source\nclass SourceFile1 {\n}");

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper()
            .addRule("org.codenarc.rule.basic.EmptyClassRule")
            .setInternalKey("EmptyClass");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).hasSize(1);
  }

  @Test
  public void should_do_nothing_when_can_not_find_report_path() throws Exception {

    settings.setProperty(CodeNarcSensor.CODENARC_REPORT_PATHS, "../missing_file.xml");

    addFileWithFakeContent("src/org/codenarc/sample/domain/Unknown.groovy");

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper().addRule("org.codenarc.rule.basic.EmptyClassRule");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).isEmpty();
  }

  @Test
  public void should_run_code_narc_with_multiple_files() throws IOException {

    addFileWithContent("src/sample.groovy", "package source\nclass SourceFile1 {\n}");
    addFileWithContent("src/foo/bar/qix/sample.groovy", "package source\nclass SourceFile1 {\n}");

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper()
            .addRule("org.codenarc.rule.basic.EmptyClassRule")
            .setInternalKey("EmptyClass");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).hasSize(2);
  }

  @Test
  public void should_give_the_name_of_the_file_to_code_narc() throws IOException {

    addFileWithContent("src/sample.groovy", "package source\nclass SourceFile1 {\n}");

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper()
            .addRule("org.codenarc.rule.naming.ClassNameSameAsFilenameRule")
            .setInternalKey("ClassNameSameAsFilename");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues())
        .extracting(issue -> issue.primaryLocation().message())
        .containsExactly(
            "Class `SourceFile1` is the only class in `sample.groovy`. In such a case the file and"
                + " the class should have the same name.");
  }

  @Test
  public void should_give_code_narc_the_parameters_as_they_are() throws IOException {

    addFileWithContent(
        "src/sample.groovy", "package source\nclass SourceFile1 {\n  def text = 'a\u00f1o'\n}");

    // CodeNarc reads the profile from a file: a character that is not ASCII has to survive
    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper()
            .addRule("org.codenarc.rule.generic.IllegalStringRule.fixed")
            .setInternalKey("IllegalString")
            .addParam("string", "a\u00f1o");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues()).hasSize(1);
  }

  /**
   * The rules that are not of CodeNarc go through it like the others: class, name and parameters.
   */
  @Test
  public void should_run_the_rules_for_the_scripts_of_an_integration_flow() {

    addFileWithContent(
        "src/script1.groovy",
        "def url = 'https://api.proveedor.test/v1'\ndef paises = ['EC', 'PE', 'CO']\n");

    ActiveRulesBuilderWrapper activeRulesBuilder =
        new ActiveRulesBuilderWrapper()
            .addRule(HardCodedAddressRule.class.getName())
            .setInternalKey(HardCodedAddressRule.NAME)
            .addRule(HardCodedCatalogRule.class.getName())
            .setInternalKey(HardCodedCatalogRule.NAME)
            .addParam("minimumEntries", "3");
    sensorContextTester.setActiveRules(activeRulesBuilder.build());

    CodeNarcSensor sensor =
        new CodeNarcSensor(
            sensorContextTester.activeRules(),
            new GroovyFileSystem(sensorContextTester.fileSystem()));
    sensor.execute(sensorContextTester);

    assertThat(sensorContextTester.allIssues())
        .extracting(
            issue ->
                issue.ruleKey().rule() + ":" + issue.primaryLocation().textRange().start().line())
        .containsExactlyInAnyOrder(
            HardCodedAddressRule.class.getName() + ":1",
            HardCodedCatalogRule.class.getName() + ":2");
  }

  private Path getReportWithUpdatedSourceDir() throws IOException {
    Path reportUpdated = temp.newFile().toPath();
    String newSourceDir =
        sensorContextTester
            .fileSystem()
            .baseDirPath()
            .resolve("src")
            .toAbsolutePath()
            .toString()
            .replaceAll("\\\\", "/");
    try (InputStream report = getClass().getResourceAsStream("parsing/sample.xml");
        Writer reportWriter = Files.newBufferedWriter(reportUpdated)) {
      IOUtils.write(
          IOUtils.toString(report, StandardCharsets.UTF_8)
              .replaceAll(Pattern.quote("[sourcedir]"), newSourceDir),
          reportWriter);
    }
    return reportUpdated;
  }

  private void addFileWithFakeContent(String path) throws IOException {
    File sampleFile = FileUtils.toFile(getClass().getResource("parsing/Sample.groovy"));
    sensorContextTester
        .fileSystem()
        .add(
            TestInputFileBuilder.create(sensorContextTester.module().key(), path)
                .setLanguage(Groovy.KEY)
                .setType(Type.MAIN)
                .setContents(new String(Files.readAllBytes(sampleFile.toPath()), "UTF-8"))
                .build());
  }

  private void addFileWithContent(String path, String content) {
    InputFile inputFile =
        TestInputFileBuilder.create(sensorContextTester.module().key(), path)
            .setLanguage(Groovy.KEY)
            .setType(Type.MAIN)
            .setContents(content)
            .build();
    sensorContextTester.fileSystem().add(inputFile);
  }
}
