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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.codenarc.rule.Violation;
import org.codenarc.rule.dry.DuplicateNumberLiteralRule;
import org.codenarc.rule.formatting.FileEndsWithoutNewlineRule;
import org.codenarc.rule.grails.GrailsDomainHasEqualsRule;
import org.codenarc.rule.naming.ClassNameSameAsFilenameRule;
import org.codenarc.rule.naming.PackageNameMatchesFilePathRule;
import org.codenarc.ruleset.ListRuleSet;
import org.codenarc.source.SourceCode;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.fs.InputFile.Type;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.plugins.groovy.foundation.Groovy;

public class CodeNarcSourceAnalyzerTest {

  @Rule public TemporaryFolder temp = new TemporaryFolder();

  private File baseDir;
  private final List<InputFile> files = new ArrayList<>();

  @Before
  public void setUp() throws IOException {
    baseDir = temp.newFolder("project");
  }

  @Test
  public void should_give_the_rules_the_path_from_the_base_directory_and_the_name() {
    file("src/main/groovy/org/sample/Person.groovy", "class Person {\n}\n");
    file("src/with space/Other.groovy", "class Other {\n}\n");
    SourceProbe probe = new SourceProbe();

    analyze(probe);

    assertThat(probe.seen)
        .containsExactly(
            "src/main/groovy/org/sample/Person.groovy | Person.groovy",
            "src/with space/Other.groovy | Other.groovy");
  }

  @Test
  public void should_give_the_whole_path_of_a_file_out_of_the_base_directory() throws IOException {
    File otherDir = temp.newFolder("other");
    InputFile outside =
        new TestInputFileBuilder("moduleKey", "src/Outside.groovy")
            .setModuleBaseDir(otherDir.toPath())
            .setLanguage(Groovy.KEY)
            .setType(Type.MAIN)
            .setContents("class Outside {\n}\n")
            .build();
    files.add(outside);
    SourceProbe probe = new SourceProbe();

    analyze(probe);

    assertThat(probe.seen).containsExactly(outside.uri().getPath() + " | Outside.groovy");
    assertThat(probe.seen.get(0)).endsWith("/other/src/Outside.groovy | Outside.groovy");
  }

  @Test
  public void should_give_the_whole_path_when_the_base_directory_does_not_exist() {
    InputFile sample = file("src/Sample.groovy", "class Sample {\n}\n");
    SourceProbe probe = new SourceProbe();
    CodeNarcSourceAnalyzer analyzer =
        new CodeNarcSourceAnalyzer(files, new File(baseDir, "missing"));

    analyzer.analyze(new ListRuleSet(Collections.singletonList(probe)));

    assertThat(probe.seen).containsExactly(sample.uri().getPath() + " | Sample.groovy");
    assertThat(probe.seen.get(0)).endsWith("/project/src/Sample.groovy | Sample.groovy");
  }

  @Test
  public void should_report_a_class_named_differently_from_its_file() {
    InputFile different = file("src/sample.groovy", "package source\nclass SourceFile1 {\n}\n");
    InputFile same = file("src/SourceFile2.groovy", "package source\nclass SourceFile2 {\n}\n");

    CodeNarcSourceAnalyzer analyzer = analyze(new ClassNameSameAsFilenameRule());

    assertThat(messages(analyzer, different))
        .containsExactly(
            "Class `SourceFile1` is the only class in `sample.groovy`. In such a case the file and"
                + " the class should have the same name.");
    assertThat(messages(analyzer, same)).isEmpty();
  }

  @Test
  public void should_tell_the_name_of_the_file_in_the_message_of_a_rule() {
    InputFile noNewline = file("src/NoNewline.groovy", "class NoNewline {\n  int value\n}");

    CodeNarcSourceAnalyzer analyzer = analyze(new FileEndsWithoutNewlineRule());

    assertThat(messages(analyzer, noNewline))
        .containsExactly("File NoNewline.groovy does not end with a newline");
  }

  @Test
  public void should_compare_the_package_with_the_path_of_the_file() {
    PackageNameMatchesFilePathRule rule = new PackageNameMatchesFilePathRule();
    rule.setGroupId("org.sample");
    InputFile different =
        file(
            "src/main/groovy/org/sample/domain/Person.groovy",
            "package org.sample.other\n\nclass Person {\n  String name\n}\n");
    InputFile same =
        file(
            "src/main/groovy/org/sample/domain/Address.groovy",
            "package org.sample.domain\n\nclass Address {\n  String street\n}\n");

    CodeNarcSourceAnalyzer analyzer = analyze(rule);

    assertThat(messages(analyzer, different))
        .containsExactly(
            "The package source file's path ("
                + String.join(File.separator, "org", "sample", "domain")
                + ") should match the package declaration");
    assertThat(messages(analyzer, same)).isEmpty();
  }

  @Test
  public void should_apply_a_rule_only_to_the_files_whose_path_it_asks_for() {
    String domainClass = "class Book {\n  String title\n}\n";
    InputFile inDomainFolder = file("grails-app/domain/Book.groovy", domainClass);
    InputFile elsewhere = file("src/main/groovy/Book.groovy", domainClass);

    CodeNarcSourceAnalyzer analyzer = analyze(new GrailsDomainHasEqualsRule());

    assertThat(messages(analyzer, inDomainFolder))
        .containsExactly("The domain class Book should define an equals(Object) method");
    assertThat(messages(analyzer, elsewhere)).isEmpty();
  }

  @Test
  public void should_not_apply_a_rule_to_the_files_whose_path_it_leaves_out() {
    String duplicatedNumber = "class Calc {\n  def first = 42\n  def second = 42\n}\n";
    InputFile mainFile = file("src/Calc.groovy", duplicatedNumber);
    InputFile testFile = file("src/CalcTest.groovy", duplicatedNumber);

    CodeNarcSourceAnalyzer analyzer = analyze(new DuplicateNumberLiteralRule());

    assertThat(ruleNames(analyzer, mainFile)).containsExactly("DuplicateNumberLiteral");
    assertThat(ruleNames(analyzer, testFile)).isEmpty();
  }

  private InputFile file(String relativePath, String contents) {
    InputFile inputFile =
        new TestInputFileBuilder("moduleKey", relativePath)
            .setModuleBaseDir(baseDir.toPath())
            .setLanguage(Groovy.KEY)
            .setType(Type.MAIN)
            .setContents(contents)
            .build();
    files.add(inputFile);
    return inputFile;
  }

  private CodeNarcSourceAnalyzer analyze(org.codenarc.rule.Rule... rules) {
    CodeNarcSourceAnalyzer analyzer = new CodeNarcSourceAnalyzer(files, baseDir);
    analyzer.analyze(new ListRuleSet(Arrays.asList(rules)));
    return analyzer;
  }

  private static List<String> messages(CodeNarcSourceAnalyzer analyzer, InputFile inputFile) {
    return analyzer.getViolationsByFile().get(inputFile).stream()
        .map(Violation::getMessage)
        .collect(Collectors.toList());
  }

  private static List<String> ruleNames(CodeNarcSourceAnalyzer analyzer, InputFile inputFile) {
    return analyzer.getViolationsByFile().get(inputFile).stream()
        .map(violation -> violation.getRule().getName())
        .collect(Collectors.toList());
  }

  /** Notes the path and the name that the analyzer gives of every file. */
  private static final class SourceProbe implements org.codenarc.rule.Rule {
    private final List<String> seen = new ArrayList<>();

    @Override
    public List<Violation> applyTo(SourceCode sourceCode) {
      seen.add(sourceCode.getPath() + " | " + sourceCode.getName());
      return new ArrayList<>();
    }

    @Override
    public int getPriority() {
      return 3;
    }

    @Override
    public String getName() {
      return "SourceProbe";
    }

    @Override
    public int getCompilerPhase() {
      return SourceCode.DEFAULT_COMPILER_PHASE;
    }
  }
}
