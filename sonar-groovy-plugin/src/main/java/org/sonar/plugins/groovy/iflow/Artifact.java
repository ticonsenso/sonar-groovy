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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import org.sonar.api.batch.fs.InputFile;

/**
 * What the files around a design say about its integration flow: the name, the description and the
 * text of its scripts. They are read from where an exported flow keeps them, counting from the
 * design file; what is not there stays unknown, and the checks that need it are not made.
 */
final class Artifact {

  private static final String RESOURCES = "resources";

  private String name;
  private String description;
  private boolean scriptsRead;
  private final List<String> scripts = new ArrayList<>();

  private Artifact() {}

  /** The files of the flow whose design is {@code src/main/resources/scenarioflows/x/y.iflw}. */
  static Artifact of(InputFile design) {
    Artifact artifact = new Artifact();
    try {
      Path resources = up(Paths.get(design.uri()), 3);
      Path root = up(resources, 3);
      if (root != null && RESOURCES.equals(String.valueOf(resources.getFileName()))) {
        artifact.name = name(root.resolve("META-INF").resolve("MANIFEST.MF"));
        artifact.description = description(root.resolve("metainfo.prop"));
        artifact.readScripts(resources.resolve("script"));
      }
    } catch (RuntimeException e) {
      // The design is not a file of this machine: nothing around it can be read
    }
    return artifact;
  }

  /** The name of the flow; null when its manifest is not there. */
  String name() {
    return name;
  }

  /**
   * The description of the flow, that may be empty; null when the file that has it is not there.
   */
  String description() {
    return description;
  }

  /** Whether the scripts of the flow could be read. */
  boolean hasScripts() {
    return scriptsRead;
  }

  boolean scriptsMention(String text) {
    return scripts.stream().anyMatch(script -> script.contains(text));
  }

  private static Path up(Path path, int levels) {
    Path current = path;
    for (int level = 0; level < levels && current != null; level++) {
      current = current.getParent();
    }
    return current;
  }

  private static String name(Path manifest) {
    if (!Files.isRegularFile(manifest)) {
      return null;
    }
    try (InputStream input = Files.newInputStream(manifest)) {
      String value = new Manifest(input).getMainAttributes().getValue("Bundle-Name");
      return value == null ? null : value.trim();
    } catch (IOException e) {
      return null;
    }
  }

  private static String description(Path metainfo) {
    if (!Files.isRegularFile(metainfo)) {
      return null;
    }
    try (InputStream input = Files.newInputStream(metainfo)) {
      Properties properties = new Properties();
      properties.load(input);
      return properties.getProperty("description", "").trim();
    } catch (IOException | IllegalArgumentException e) {
      return null;
    }
  }

  private void readScripts(Path folder) {
    if (!Files.isDirectory(folder)) {
      return;
    }
    try (Stream<Path> files = Files.list(folder)) {
      for (Path file : files.filter(Files::isRegularFile).toList()) {
        scripts.add(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
      }
      scriptsRead = true;
    } catch (IOException e) {
      scripts.clear();
    }
  }
}
