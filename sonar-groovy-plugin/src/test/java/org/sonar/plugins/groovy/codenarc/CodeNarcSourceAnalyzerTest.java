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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.codehaus.groovy.control.Phases;
import org.codenarc.analyzer.AbstractSourceAnalyzer;
import org.codenarc.results.Results;
import org.codenarc.rule.Violation;
import org.codenarc.rule.basic.EmptyClassRule;
import org.codenarc.rule.design.CloneWithoutCloneableRule;
import org.codenarc.rule.dry.DuplicateNumberLiteralRule;
import org.codenarc.rule.enhanced.MissingOverrideAnnotationRule;
import org.codenarc.rule.formatting.FileEndsWithoutNewlineRule;
import org.codenarc.rule.grails.GrailsDomainHasEqualsRule;
import org.codenarc.rule.junit.JUnitAssertEqualsConstantActualValueRule;
import org.codenarc.rule.naming.ClassNameSameAsFilenameRule;
import org.codenarc.rule.naming.PackageNameMatchesFilePathRule;
import org.codenarc.rule.security.UnsafeImplementationAsMapRule;
import org.codenarc.ruleset.ListRuleSet;
import org.codenarc.ruleset.RuleSet;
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

  /**
   * Compiles up to any phase. {@code CloneWithoutCloneable} reports it, and so does {@code
   * MissingOverrideAnnotation}, because its method overrides the one of {@code Object}.
   */
  private static final String CLONE_WITHOUT_CLONEABLE =
      "class Resolved {\n  Object clone() {\n    null\n  }\n}\n";

  /**
   * Can be parsed, but its import can not be resolved: it does not compile up to the semantic
   * analysis. It is the case of a script that uses classes of the platform where it runs.
   */
  private static final String UNRESOLVED_IMPORT =
      "import org.sample.missing.Message\n\n"
          + "class Unresolved {\n"
          + "  Message message\n"
          + "  String key = 'text-of-the-file'\n\n"
          + "  Object clone() {\n    null\n  }\n}\n";

  private static final String SYNTAX_ERROR =
      "class Broken {\n  String key = 'text-of-the-file'\n\n  def method( {\n}\n";

  private static final String ASSERT_EQUALS_WITH_CONSTANT =
      "import org.junit.Assert\n\n"
          + "class Sums {\n"
          + "  void testSum() {\n"
          + "    int result = 1 + 1\n"
          + "    Assert.assertEquals(result, 2)\n"
          + "  }\n}\n";

  @Rule public TemporaryFolder temp = new TemporaryFolder();

  private File baseDir;
  private final List<InputFile> files = new ArrayList<>();
  private final Map<InputFile, String> pathByFile = new LinkedHashMap<>();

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

  @Test
  public void should_apply_a_rule_that_needs_another_compiler_phase() {
    InputFile resolved = file("src/Resolved.groovy", CLONE_WITHOUT_CLONEABLE);

    CodeNarcSourceAnalyzer analyzer = analyze(new CloneWithoutCloneableRule());

    assertThat(messages(analyzer, resolved))
        .containsExactly(
            "Class Resolved declares a clone() method, but does not implement java.lang.Cloneable"
                + " interface");
    assertThat(analyzer.compilationWarnings()).isEmpty();
  }

  @Test
  public void should_tell_the_files_that_do_not_compile_up_to_the_phase_of_a_rule() {
    InputFile unresolved = file("src/Unresolved.groovy", UNRESOLVED_IMPORT);
    InputFile resolved = file("src/Resolved.groovy", CLONE_WITHOUT_CLONEABLE);

    CodeNarcSourceAnalyzer analyzer =
        analyze(new MissingOverrideAnnotationRule(), new CloneWithoutCloneableRule());

    assertThat(messages(analyzer, unresolved)).isEmpty();
    assertThat(ruleNames(analyzer, resolved))
        .containsExactlyInAnyOrder("CloneWithoutCloneable", "MissingOverrideAnnotation");
    assertThat(analyzer.compilationWarnings())
        .containsExactly(
            "CodeNarc could not compile 1 of 2 files up to the phase 'semantic analysis'. The rules"
                + " that need it (CloneWithoutCloneable, MissingOverrideAnnotation) were not"
                + " evaluated in:",
            "  * src/Unresolved.groovy");
  }

  @Test
  public void
      should_apply_the_rules_of_the_default_phase_to_a_file_that_does_not_compile_further() {
    InputFile unresolved = file("src/sample.groovy", UNRESOLVED_IMPORT);

    CodeNarcSourceAnalyzer analyzer =
        analyze(new CloneWithoutCloneableRule(), new ClassNameSameAsFilenameRule());

    assertThat(ruleNames(analyzer, unresolved)).containsExactly("ClassNameSameAsFilename");
    assertThat(analyzer.compilationWarnings())
        .containsExactly(
            "CodeNarc could not compile 1 of 1 files up to the phase 'semantic analysis'. The rules"
                + " that need it (CloneWithoutCloneable) were not evaluated in:",
            "  * src/sample.groovy");
  }

  @Test
  public void should_tell_the_files_that_can_not_be_parsed() {
    InputFile broken = file("src/Broken.groovy", SYNTAX_ERROR);
    InputFile empty = file("src/Empty.groovy", "class Empty {\n}\n");

    CodeNarcSourceAnalyzer analyzer = analyze(new EmptyClassRule());

    assertThat(messages(analyzer, broken)).isEmpty();
    assertThat(ruleNames(analyzer, empty)).containsExactly("EmptyClass");
    assertThat(analyzer.compilationWarnings())
        .containsExactly(
            "CodeNarc could not parse 1 of 2 files. The rules that need the syntax tree of a file"
                + " were not evaluated in:",
            "  * src/Broken.groovy");
  }

  @Test
  public void should_tell_first_the_files_not_parsed_and_then_the_ones_not_compiled() {
    file("src/Unresolved.groovy", UNRESOLVED_IMPORT);
    file("src/Broken.groovy", SYNTAX_ERROR);
    file("src/Resolved.groovy", CLONE_WITHOUT_CLONEABLE);

    CodeNarcSourceAnalyzer analyzer =
        analyze(new EmptyClassRule(), new CloneWithoutCloneableRule());

    assertThat(analyzer.compilationWarnings())
        .containsExactly(
            "CodeNarc could not parse 1 of 3 files. The rules that need the syntax tree of a file"
                + " were not evaluated in:",
            "  * src/Broken.groovy",
            "CodeNarc could not compile 2 of 3 files up to the phase 'semantic analysis'. The rules"
                + " that need it (CloneWithoutCloneable) were not evaluated in:",
            "  * src/Broken.groovy",
            "  * src/Unresolved.groovy");
  }

  @Test
  public void should_not_put_the_content_of_the_files_nor_the_compiler_message_in_the_warnings() {
    file("src/Unresolved.groovy", UNRESOLVED_IMPORT);
    file("src/Broken.groovy", SYNTAX_ERROR);

    CodeNarcSourceAnalyzer analyzer =
        analyze(new EmptyClassRule(), new CloneWithoutCloneableRule());

    assertThat(analyzer.compilationWarnings())
        .isNotEmpty()
        .allSatisfy(
            line ->
                assertThat(line)
                    .doesNotContain("text-of-the-file", "org.sample.missing", "unable to resolve"));
  }

  @Test
  public void should_not_warn_about_a_file_that_the_rule_does_not_apply_to() {
    InputFile testFile = file("src/SumsTest.groovy", ASSERT_EQUALS_WITH_CONSTANT);
    InputFile mainFile = file("src/Sums.groovy", ASSERT_EQUALS_WITH_CONSTANT);
    file("src/Unresolved.groovy", UNRESOLVED_IMPORT);

    CodeNarcSourceAnalyzer analyzer = analyze(new JUnitAssertEqualsConstantActualValueRule());

    assertThat(ruleNames(analyzer, testFile))
        .containsExactly("JUnitAssertEqualsConstantActualValue");
    assertThat(ruleNames(analyzer, mainFile)).isEmpty();
    assertThat(analyzer.compilationWarnings()).isEmpty();
  }

  @Test
  public void should_not_report_what_the_file_suppresses_in_a_rule_of_another_phase() {
    InputFile suppressedInClass =
        file(
            "src/InClass.groovy",
            "@SuppressWarnings('CloneWithoutCloneable')\n" + renamed("InClass"));
    InputFile suppressedInFile =
        file(
            "src/InFile.groovy",
            "@SuppressWarnings('CloneWithoutCloneable')\nimport java.util.List\n\n"
                + renamed("InFile"));
    InputFile notSuppressed =
        file("src/Other.groovy", "@SuppressWarnings('EmptyClass')\n" + renamed("Other"));

    CodeNarcSourceAnalyzer analyzer = analyze(new CloneWithoutCloneableRule());

    assertThat(messages(analyzer, suppressedInClass)).isEmpty();
    assertThat(messages(analyzer, suppressedInFile)).isEmpty();
    assertThat(ruleNames(analyzer, notSuppressed)).containsExactly("CloneWithoutCloneable");
    assertThat(analyzer.compilationWarnings()).isEmpty();
  }

  @Test
  public void should_fail_with_the_rule_and_the_file_when_a_rule_of_another_phase_fails() {
    file("src/Empty.groovy", "class Empty {\n}\n");
    FailingRule rule = new FailingRule(new Exception("checked"));

    assertThatThrownBy(() -> analyze(rule))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("The CodeNarc rule FailingRule failed on src/Empty.groovy")
        .hasCause(rule.failure);
  }

  @Test
  public void should_let_through_the_unchecked_failure_of_a_rule_of_another_phase() {
    file("src/Empty.groovy", "class Empty {\n}\n");
    FailingRule rule = new FailingRule(new IllegalArgumentException("unchecked"));

    assertThatThrownBy(() -> analyze(rule)).isSameAs(rule.failure);
  }

  @Test
  public void should_skip_a_file_that_can_not_be_read() throws IOException {
    InputFile unreadable = mock(InputFile.class);
    when(unreadable.contents()).thenThrow(new IOException("can not be read"));
    files.add(unreadable);
    InputFile readable = file("src/Empty.groovy", "class Empty {\n}\n");

    CodeNarcSourceAnalyzer analyzer = analyze(new EmptyClassRule());

    assertThat(analyzer.getViolationsByFile()).containsOnlyKeys(readable);
    assertThat(analyzer.compilationWarnings()).isEmpty();
  }

  /**
   * The analyzer applies by itself the rules that ask for another compiler phase, to know which
   * files did not compile. It has to give what {@code collectViolations} of CodeNarc gives.
   */
  @Test
  public void should_give_for_every_rule_the_same_violations_as_code_narc() {
    file("src/Resolved.groovy", CLONE_WITHOUT_CLONEABLE);
    file("src/Unresolved.groovy", UNRESOLVED_IMPORT);
    file("src/Broken.groovy", SYNTAX_ERROR);
    file("src/SumsTest.groovy", ASSERT_EQUALS_WITH_CONSTANT);
    file("src/Sums.groovy", ASSERT_EQUALS_WITH_CONSTANT);
    file("src/Child.groovy", "class Child implements Runnable {\n  void run() {\n  }\n}\n");
    file("src/AsMap.groovy", "class AsMap {\n  def iterator = [next: { 1 }] as Iterator\n}\n");
    file("src/InClass.groovy", "@SuppressWarnings('CloneWithoutCloneable')\n" + renamed("InClass"));
    file(
        "src/InFile.groovy",
        "@SuppressWarnings('CloneWithoutCloneable')\nimport java.util.List\n\n"
            + renamed("InFile"));
    file("src/sample.groovy", "class Empty {\n}\n");
    List<org.codenarc.rule.Rule> rules =
        Arrays.asList(
            new EmptyClassRule(),
            new CloneWithoutCloneableRule(),
            new ClassNameSameAsFilenameRule(),
            new MissingOverrideAnnotationRule(),
            new JUnitAssertEqualsConstantActualValueRule(),
            new UnsafeImplementationAsMapRule());

    CodeNarcSourceAnalyzer analyzer = analyze(rules.toArray(new org.codenarc.rule.Rule[0]));

    CodeNarcItself codeNarc = new CodeNarcItself();
    List<String> found = new ArrayList<>();
    for (InputFile inputFile : files) {
      InputFileSourceCode source =
          new InputFileSourceCode(
              contentsOf(inputFile), pathByFile.get(inputFile), inputFile.filename());
      List<String> expected = describe(codeNarc.violationsOf(source, new ListRuleSet(rules)));
      List<String> actual = describe(analyzer.getViolationsByFile().get(inputFile));
      assertThat(actual).as(pathByFile.get(inputFile)).isEqualTo(expected);
      found.addAll(actual);
    }
    assertThat(found)
        .extracting(line -> line.substring(0, line.indexOf(':')))
        .contains(
            "EmptyClass",
            "CloneWithoutCloneable",
            "ClassNameSameAsFilename",
            "MissingOverrideAnnotation",
            "JUnitAssertEqualsConstantActualValue",
            "UnsafeImplementationAsMap");
  }

  private static String renamed(String className) {
    return CLONE_WITHOUT_CLONEABLE.replace("Resolved", className);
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
    pathByFile.put(inputFile, relativePath);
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

  private static List<String> describe(List<Violation> violations) {
    return violations.stream()
        .map(
            violation ->
                violation.getRule().getName()
                    + ":"
                    + violation.getLineNumber()
                    + ":"
                    + violation.getMessage())
        .sorted()
        .collect(Collectors.toList());
  }

  private static String contentsOf(InputFile inputFile) {
    try {
      return inputFile.contents();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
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

  /** Fails at the semantic analysis phase with what it is given. */
  private static final class FailingRule implements org.codenarc.rule.Rule {
    private final Throwable failure;

    FailingRule(Throwable failure) {
      this.failure = failure;
    }

    @Override
    public List<Violation> applyTo(SourceCode sourceCode) throws Throwable {
      throw failure;
    }

    @Override
    public int getPriority() {
      return 3;
    }

    @Override
    public String getName() {
      return "FailingRule";
    }

    @Override
    public int getCompilerPhase() {
      return Phases.SEMANTIC_ANALYSIS;
    }
  }

  /** The way of CodeNarc to apply a rule set to a file, as its own analyzers do. */
  private static final class CodeNarcItself extends AbstractSourceAnalyzer {
    List<Violation> violationsOf(SourceCode source, RuleSet ruleSet) {
      return collectViolations(source, ruleSet);
    }

    @Override
    public Results analyze(RuleSet ruleSet) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<?> getSourceDirectories() {
      return Collections.emptyList();
    }
  }
}
