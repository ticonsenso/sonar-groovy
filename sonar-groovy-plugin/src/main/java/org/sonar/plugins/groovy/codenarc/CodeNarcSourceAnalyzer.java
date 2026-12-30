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

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import org.codehaus.groovy.ast.ModuleNode;
import org.codehaus.groovy.control.Phases;
import org.codenarc.analyzer.AbstractSourceAnalyzer;
import org.codenarc.analyzer.SuppressionAnalyzer;
import org.codenarc.results.DirectoryResults;
import org.codenarc.results.FileResults;
import org.codenarc.results.Results;
import org.codenarc.rule.Rule;
import org.codenarc.rule.Violation;
import org.codenarc.ruleset.ListRuleSet;
import org.codenarc.ruleset.RuleSet;
import org.codenarc.source.CustomCompilerPhaseSourceDecorator;
import org.codenarc.source.SourceCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sonar.api.batch.fs.InputFile;

public class CodeNarcSourceAnalyzer extends AbstractSourceAnalyzer {
  private static final Logger LOG = LoggerFactory.getLogger(CodeNarcSourceAnalyzer.class);

  private final Map<InputFile, List<Violation>> violationsByFile = new HashMap<>();
  private final List<InputFile> sourceFiles;
  private final URI baseDir;

  private final SortedSet<String> filesNotParsed = new TreeSet<>();
  private final SortedMap<Integer, SortedSet<String>> filesNotCompiledByPhase = new TreeMap<>();
  private final SortedMap<Integer, SortedSet<String>> rulesNotEvaluatedByPhase = new TreeMap<>();
  private int analyzedFiles;

  /**
   * @param baseDir the directory that the paths given to CodeNarc are relative to
   */
  public CodeNarcSourceAnalyzer(List<InputFile> sourceFiles, File baseDir) {
    this.sourceFiles = sourceFiles;
    this.baseDir = uriOf(baseDir.toPath());
  }

  /**
   * An input file may be known by its real path, where a short or differently cased name of a
   * folder is replaced by the real one. The base directory is taken in the same form, or the paths
   * of the files would not be relative to it.
   */
  private static URI uriOf(Path directory) {
    try {
      return directory.toRealPath(LinkOption.NOFOLLOW_LINKS).toUri();
    } catch (IOException e) {
      return directory.toAbsolutePath().normalize().toUri();
    }
  }

  @Override
  public Results analyze(RuleSet ruleSet) {
    List<Rule> rulesOfDefaultPhase = new ArrayList<>();
    List<Rule> rulesOfOtherPhases = new ArrayList<>();
    for (Object object : ruleSet.getRules()) {
      Rule rule = (Rule) object;
      if (rule.getCompilerPhase() == SourceCode.DEFAULT_COMPILER_PHASE) {
        rulesOfDefaultPhase.add(rule);
      } else {
        rulesOfOtherPhases.add(rule);
      }
    }
    List<FileResults> resultsByFile =
        processFiles(new ListRuleSet(rulesOfDefaultPhase), rulesOfOtherPhases);
    DirectoryResults directoryResults = new DirectoryResults(".");
    resultsByFile.forEach(directoryResults::addChild);
    return directoryResults;
  }

  private List<FileResults> processFiles(
      RuleSet rulesOfDefaultPhase, List<Rule> rulesOfOtherPhases) {
    List<FileResults> results = new LinkedList<>();
    for (InputFile inputFile : sourceFiles) {
      try {
        InputFileSourceCode source =
            new InputFileSourceCode(inputFile.contents(), pathOf(inputFile), inputFile.filename());
        List<Violation> violations = collectViolations(source, rulesOfDefaultPhase);
        violations.addAll(applyRules(rulesOfOtherPhases, source));
        violations.sort(
            Comparator.comparing(
                Violation::getLineNumber, Comparator.nullsFirst(Comparator.naturalOrder())));
        analyzedFiles++;
        if (source.getAst() == null) {
          filesNotParsed.add(source.getPath());
        }
        violationsByFile.put(inputFile, violations);
        FileResults result = new FileResults(inputFile.uri().toString(), violations);
        results.add(result);
      } catch (IOException e) {
        LOG.error("Could not read input file: " + inputFile.toString(), e);
      }
    }
    return results;
  }

  /**
   * The path of the file from the base directory, with '/' as separator, or its whole path when it
   * is out of that directory. Some rules only apply to the files whose path matches a pattern, and
   * the path gets into the message of some issues.
   */
  private String pathOf(InputFile inputFile) {
    return baseDir.relativize(inputFile.uri()).getPath();
  }

  /**
   * Applies the rules that ask for a compiler phase other than the default one, as {@code
   * collectViolations} of CodeNarc does. That method does not tell when a file could not be
   * compiled up to the phase of a rule: the rule gets no AST then, and finds nothing.
   */
  private List<Violation> applyRules(List<Rule> rulesOfOtherPhases, InputFileSourceCode source) {
    List<Violation> violations = new ArrayList<>();
    SuppressionAnalyzer suppressions = source.getSuppressionAnalyzer();
    Map<Integer, SourceAtPhase> sourceByPhase = new HashMap<>();
    for (Rule rule : rulesOfOtherPhases) {
      if (suppressions.isRuleSuppressed(rule)) {
        continue;
      }
      int phase = rule.getCompilerPhase();
      SourceAtPhase sourceAtPhase =
          sourceByPhase.computeIfAbsent(phase, key -> new SourceAtPhase(source, key));
      sourceAtPhase.missedAst = false;
      List<Violation> found = apply(rule, sourceAtPhase);
      if (sourceAtPhase.missedAst) {
        filesNotCompiledByPhase
            .computeIfAbsent(phase, key -> new TreeSet<>())
            .add(source.getPath());
        rulesNotEvaluatedByPhase.computeIfAbsent(phase, key -> new TreeSet<>()).add(rule.getName());
      }
      found.removeIf(suppressions::isViolationSuppressed);
      violations.addAll(found);
    }
    return violations;
  }

  private static List<Violation> apply(Rule rule, SourceCode source) {
    try {
      return rule.applyTo(source);
    } catch (RuntimeException | Error e) {
      throw e;
    } catch (Throwable e) {
      // Rule#applyTo declares Throwable.
      throw new IllegalStateException(
          "The CodeNarc rule " + rule.getName() + " failed on " + source.getPath(), e);
    }
  }

  /**
   * What to tell about the files that could not be compiled, where part of the rules found nothing
   * for that reason. It has the paths of the files and the names of the rules, and nothing of the
   * content of the files nor of the message of the compiler, which quotes lines of the file.
   *
   * @return the lines to log; empty when every file could be compiled
   */
  public List<String> compilationWarnings() {
    List<String> lines = new ArrayList<>();
    if (!filesNotParsed.isEmpty()) {
      lines.add(
          String.format(
              "CodeNarc could not parse %d of %d files. The rules that need the syntax tree of a"
                  + " file were not evaluated in:",
              filesNotParsed.size(), analyzedFiles));
      filesNotParsed.forEach(file -> lines.add("  * " + file));
    }
    filesNotCompiledByPhase.forEach(
        (phase, files) -> {
          lines.add(
              String.format(
                  "CodeNarc could not compile %d of %d files up to the phase '%s'. The rules that"
                      + " need it (%s) were not evaluated in:",
                  files.size(),
                  analyzedFiles,
                  Phases.getDescription(phase),
                  String.join(", ", rulesNotEvaluatedByPhase.get(phase))));
          files.forEach(file -> lines.add("  * " + file));
        });
    return lines;
  }

  @Override
  public List<?> getSourceDirectories() {
    return new ArrayList<>();
  }

  public Map<InputFile, List<Violation>> getViolationsByFile() {
    return violationsByFile;
  }

  /** A file compiled up to the phase that a rule asks for. It notes when it has no AST to give. */
  private static final class SourceAtPhase extends CustomCompilerPhaseSourceDecorator {
    private boolean missedAst;

    SourceAtPhase(SourceCode source, int compilerPhase) {
      super(source, compilerPhase);
    }

    @Override
    public ModuleNode getAst() {
      ModuleNode ast = super.getAst();
      if (ast == null) {
        missedAst = true;
      }
      return ast;
    }
  }
}
