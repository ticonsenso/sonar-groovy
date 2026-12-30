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

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the address of a system written in a text: a URL with its host, or an IP address. The
 * result is only the scheme and the host, never the user, the path or the query.
 */
public final class Addresses {

  /**
   * Hosts that name no system: the ones of XML namespaces, the ones of the identifiers of the
   * features of an XML parser, and the local machine.
   */
  public static final String DEFAULT_IGNORED_HOSTS =
      "www.w3.org,schemas.xmlsoap.org,schemas.microsoft.com,xml.apache.org,java.sun.com,sap.com,"
          + "apache.org,xml.org,javax.xml.xmlconstants,localhost,127.0.0.1,0.0.0.0";

  private static final Pattern URL =
      Pattern.compile("\\b([a-zA-Z][a-zA-Z0-9+.-]{1,15})://([^\\s/?#\"'<>\\\\]+)");
  private static final Pattern IPV4 =
      Pattern.compile("(?<![\\d.])(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})(?![\\d.])");
  private static final Pattern PLACEHOLDER = Pattern.compile("[${}%\\[\\]]");

  /** A namespace declared inside a piece of XML has the shape of a URL and is not an address. */
  private static final Pattern NAMESPACE_ATTRIBUTE =
      Pattern.compile(
          "(?i)(xmlns(:[\\w.-]+)?|targetNamespace|namespace)\\s*=\\s*([\"'])[^\"']*\\3");

  /** Schemes that point to a resource of the artifact or of the machine, not to a system. */
  private static final Set<String> LOCAL_SCHEMES = Set.of("dir", "file", "classpath", "jar");

  private Addresses() {}

  /** The hosts of a comma-separated list, in lower case. */
  public static Set<String> hosts(String list) {
    return Arrays.stream(list.split(","))
        .map(host -> host.trim().toLowerCase(Locale.ROOT))
        .filter(host -> !host.isEmpty())
        .collect(Collectors.toSet());
  }

  /** The first address written in the text, as scheme and host, or null when there is none. */
  public static String find(String text, Set<String> ignoredHosts) {
    String content = NAMESPACE_ATTRIBUTE.matcher(text).replaceAll(" ");
    Matcher url = URL.matcher(content);
    while (url.find()) {
      String scheme = url.group(1).toLowerCase(Locale.ROOT);
      String host = hostOf(url.group(2));
      if (!LOCAL_SCHEMES.contains(scheme) && isFixedHost(host) && !ignoredHosts.contains(host)) {
        return scheme + "://" + host;
      }
    }
    Matcher ip = IPV4.matcher(content);
    while (ip.find()) {
      if (isAddress(ip) && !ignoredHosts.contains(ip.group())) {
        return ip.group();
      }
    }
    return null;
  }

  private static boolean isFixedHost(String host) {
    return !host.isEmpty() && !PLACEHOLDER.matcher(host).find();
  }

  private static String hostOf(String authority) {
    String host = authority.substring(authority.lastIndexOf('@') + 1);
    int port = host.lastIndexOf(':');
    if (port > 0 && host.indexOf(']') < port) {
      host = host.substring(0, port);
    }
    return host.toLowerCase(Locale.ROOT);
  }

  private static boolean isAddress(Matcher ip) {
    for (int group = 1; group <= 4; group++) {
      if (Integer.parseInt(ip.group(group)) > 255) {
        return false;
      }
    }
    return Integer.parseInt(ip.group(1)) != 0;
  }
}
