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
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import org.codenarc.analyzer.AbstractSourceAnalyzer;
import org.codenarc.results.DirectoryResults;
import org.codenarc.results.FileResults;
import org.codenarc.results.Results;
import org.codenarc.rule.Violation;
import org.codenarc.ruleset.RuleSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sonar.api.batch.fs.InputFile;

public class CodeNarcSourceAnalyzer extends AbstractSourceAnalyzer {
  private static final Logger LOG = LoggerFactory.getLogger(CodeNarcSourceAnalyzer.class);

  private final Map<InputFile, List<Violation>> violationsByFile = new HashMap<>();
  private final List<InputFile> sourceFiles;
  private final URI baseDir;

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
    List<FileResults> resultsByFile = processFiles(ruleSet);
    DirectoryResults directoryResults = new DirectoryResults(".");
    resultsByFile.forEach(directoryResults::addChild);
    return directoryResults;
  }

  private List<FileResults> processFiles(RuleSet ruleSet) {
    List<FileResults> results = new LinkedList<>();
    for (InputFile inputFile : sourceFiles) {
      try {
        InputFileSourceCode source =
            new InputFileSourceCode(inputFile.contents(), pathOf(inputFile), inputFile.filename());
        List<Violation> violations = collectViolations(source, ruleSet);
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

  @Override
  public List<?> getSourceDirectories() {
    return new ArrayList<>();
  }

  public Map<InputFile, List<Violation>> getViolationsByFile() {
    return violationsByFile;
  }
}
