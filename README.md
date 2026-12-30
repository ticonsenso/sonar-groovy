# SonarQube plugin for Groovy

[![Build Status](https://github.com/Inform-Software/sonar-groovy/actions/workflows/build.yml/badge.svg)](https://github.com/Inform-Software/sonar-groovy/actions/workflows/build.yml)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=org.sonarsource.groovy%3Agroovy&metric=alert_status)](https://sonarcloud.io/dashboard?id=org.sonarsource.groovy%3Agroovy)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=org.sonarsource.groovy%3Agroovy&metric=coverage)](https://sonarcloud.io/dashboard?id=org.sonarsource.groovy%3Agroovy)

Get test builds from [GitHub
Actions](https://github.com/Inform-Software/sonar-groovy/actions) (click on a
recent run and get the artifacts from the bottom of the page).

## Description

This plugin enables analysis of Groovy within SonarQube.

It leverages [CodeNarc](http://codenarc.sourceforge.net/) to raise issues
against coding rules and [GMetrics](http://gmetrics.sourceforge.net/) for
cyclomatic complexity.

For code coverage, the SonarQube [JaCoCo](http://www.eclemma.org/jacoco/)
plugin should be used. Additionally, this plugin still supports importing
binary JaCoCo reports (deprecated, will be removed in the future) and
[Cobertura](http://cobertura.sourceforge.net/).

Plugin    | 1.4/1.5 | 1.6     | 1.7     | 1.8     | 2026.1.0
----------|---------|---------|---------|---------|---------
CodeNarc  | 0.25.2  | 1.4     | 1.4     | 1.6.1   | 3.3.0
GMetrics  | 0.7     | 1.0     | 1.0     | 1.1     | 2.1.0
SonarQube | 5.6-6.7 | 6.7-7.9 | 7.8-8.9 | 8.0-9.0 | 26.1

Version 2026.1.0 is compiled against version 13.4.2 of the SonarQube plugin
API, and its unit tests run with the implementation of that API that SonarQube
Community Build 26.1 ships. It has not been tested with other versions of
SonarQube.

## Steps to Analyze a Groovy Project
1. Install SonarQube Server
1. Install SonarQube Scanner and be sure you can call `sonar-scanner` from the directory where you have your source code
1. Install the Groovy Plugin.
1. Create a _sonar-project.properties_ file at the root of your project
1. Run `sonar-scanner` command from the project root dir
1. Follow the link provided at the end of the analysis to browse your project's quality in SonarQube UI

## Notes

*CodeNarc*: It is possible to reuse a previously generated report from CodeNarc
by setting the `sonar.groovy.codenarc.reportPaths` property.

*Groovy File Suffixes*: It is possible to define multiple groovy file suffixes
to be recognized by setting the `sonar.grvy.file.suffixes` property. Note
that by default, only files having `.groovy` as extension will be analyzed.
The scanner looks for this property under the key of the language (`grvy`);
its former name, `sonar.groovy.file.suffixes`, is declared as its deprecated
key.

*Unit Tests Execution Reports*: Import unit tests execution reports (JUnit XML
format) by setting the `sonar.junit.reportPaths` property. Default location is
_target/surefire-reports_.

*JaCoCo and Binaries*: The groovy plugin requires access to source binaries
when analyzing JaCoCo reports. Consequently, property `sonar.groovy.binaries`
has to be configured for the analysis (comma-separated paths to binary
folders). For Maven and gradle projects, the property is automatically set.

## Integration Flows of SAP Cloud Integration

This plugin has rules for the files of an integration flow (iFlow) exported
from SAP Cloud Integration: its Groovy scripts, its design (the `.iflw` file)
and its WSDL files. They report three kinds of things:

- what an iFlow carries written from one environment, such as an address or
  the name of a credential, and so takes unchanged to the next one when it is
  transported;
- what makes it hide a failure or expose a secret, such as an exception
  subprocess that leaves the failed message as completed, or a SQL statement
  built with data of the message;
- what departs from a convention of names or of documentation.

The names and descriptions of these rules are written in Spanish, and each
description has the sections "Por qué es un problema" and "Cómo corregirlo".
The formats, the words that name a secret and the limits are parameters of
the rules, so a quality profile can adapt them.

*Scripts*: The rules are in the CodeNarc repository (`grvy`) with the tag
`iflow`.

Rule                        | Reports                                                                   | In "Sonar way"
----------------------------|---------------------------------------------------------------------------|---------------
HardCodedAddress            | A URL with its host, or an IP address, written in the script              | yes
HardCodedCatalog            | A map, a list or a `switch` of fixed values                               | yes
HardCodedCredential         | A text assigned to a variable, field or key named as a secret             | yes
AuthorizationHeaderInScript | A script that writes the `Authorization` header                           | yes
ScriptBindingVariable       | A variable assigned without being declared, which goes to the binding     | yes
DynamicSql                  | A SQL statement built with data put into its text (a security hotspot)    | yes
SecretInLog                 | A secret, the `Authorization` header or all the headers written to a log  | yes
SecretInUrl                 | A secret as a parameter of an address, or a user and a password in it     | yes
HardCodedEmailAddress       | An e-mail address written in the script                                   | yes
UnconditionalLogAttachment  | An attachment added to the log of every message, with no condition        | yes
UnapprovedImport            | An import from a package that is not in `allowedPackages`                 | yes
ScriptWithoutComments       | A script with no comment of its own                                       | yes
DocumentationTooLong        | A documentation block with more words than `maximumWords`                 | yes
UndocumentedMethod          | A method with more lines than `maximumLines` and no comment before it     | no
ScriptDocumentationTags     | A script whose documentation has no `@author` or no `@since`              | no
MagicNumber                 | A number written without a name                                           | no

*Design and WSDL*: The `.iflw` file has its own language (`iflow`), repository
of rules and "Sonar way" profile. Its suffixes are set with the
`sonar.iflow.file.suffixes` property. The WSDL files are read only in a
project that has an `.iflw` file. Some rules read the files that an export
keeps around the design: the name of the iFlow in `META-INF/MANIFEST.MF`, its
description in `metainfo.prop` and its scripts in `src/main/resources/script`.

What belongs to one environment:

Rule                | Reports                                                              | In "Sonar way"
--------------------|----------------------------------------------------------------------|---------------
WsdlFixedAddress    | The address of a system in the `location` of a WSDL                  | yes
FixedAddress        | An address written in an adapter or a step, not in a parameter       | yes
FixedCredentialName | The name of a credential or of a data source written in an adapter   | yes
FixedLocationId     | A Location ID written in an adapter                                  | yes
DefaultSenderRole   | A sender channel authorized with the role `ESBMessaging.send`        | yes
FixedSecret         | A Content Modifier that gives a constant value to a secret           | yes
FixedEmailAddress   | An e-mail address written in the design                              | yes
FixedTimerSchedule  | The schedule of a timer written in the design, not in a parameter    | yes

Behaviour and security:

Rule                              | Reports                                                                        | In "Sonar way"
----------------------------------|--------------------------------------------------------------------------------|---------------
ExceptionSubprocessWithoutStatus  | An exception subprocess that ends the failed message as completed              | yes
MissingExceptionSubprocess        | A main process without an exception subprocess                                 | yes
JmsRetryWithoutLimit              | An iFlow that reads from a JMS queue and puts no limit to the retries          | yes
SuccessFactorsBasicAuthentication | A channel to SuccessFactors with Basic authentication                          | yes
SqlBuiltWithData                  | A SQL statement that receives an expression `${...}` (a security hotspot)      | yes
SecretInAddress                   | A secret as a parameter of an address, or a user and a password in it          | yes
SecretInParameter                 | A secret kept in an externalized parameter, which stores it in clear text      | yes
ScriptLanguage                    | A script step whose file has an extension that is not in `allowedExtensions`   | yes
SplitterOneByOne                  | A Splitter that divides the message record by record                           | yes
MissingDescription                | An iFlow without a description                                                 | yes
BasicAuthentication               | A receiver channel that authenticates with a user and a password               | no

Names. These rules have the tag `convention`, and each one has the `format`
parameter with the regular expression that the name must match:

Rule                    | Reports a name that does not match                              | In "Sonar way"
------------------------|-----------------------------------------------------------------|---------------
IflowName               | The name of the iFlow: `IF_SYNC_…` or `IF_ASYNC_…`, upper case  | yes
EnvironmentInIflowName  | The name of the iFlow when it ends with an environment          | yes
EndpointPath            | The path of an HTTPS sender: lower case, hyphens, no environment | yes
CredentialParameterName | The parameter of an alias: `cred…` or `jdbc…`                   | yes
ParameterName           | An externalized parameter: camelCase                            | yes
SenderRoleName          | The role of a sender channel: `<SYSTEM>.send`                   | yes
JmsQueueName            | A JMS queue: `JMS_…`                                            | yes
ChannelName             | A channel: `<Protocol>_SND_…` or `<Protocol>_RCV_…`             | no
ParticipantName         | A participant: `OP_…`, `B2B_…` or `CP_…`                        | no
MappingName             | A mapping: `MM_…_to_…` or `XSL_…_to_…`                          | no
HeaderOrPropertyName    | A header or a property of the iFlow: camelCase                  | no

The rules that are not in "Sonar way" report most of what an iFlow written
before the convention has; activate them in a quality profile for new iFlows.

To analyze an exported iFlow, set `sonar.sources` to a folder that holds its
scripts (`src/main/resources/script`), its design
(`src/main/resources/scenarioflows/integrationflow`) and its WSDL files, for
example `src/main/resources`.

## Coverage Results Import

For coverage, it is recommended to use the generic [SonarQube JaCoCo
plugin](https://community.sonarsource.com/t/coverage-test-data-importing-jacoco-coverage-report-in-xml-format/12151)
instead of relying on this plugin to import coverage into SonarQube.
Nevertheless, we support importing coverage from Cobertura (but this code path
isn't used by the author of the plugin).

### Code Coverage with Cobertura

To display code coverage data:

1. Prior to the SonarQube analysis, execute your unit tests and generate the
   Cobertura XML report.
1. Import this report while running the SonarQube analysis by setting the
   `sonar.groovy.cobertura.reportPath` property to the path to the Cobertura
   XML report. The path may be absolute or relative to the project base
   directory.

## Contributions

Contributions via GitHub [issues] and pull requests are very welcome. This
project tries to adhere to the [Google Java Style], but we don't want a global
reformat to keep the Git history readable. To help with this, we use the
"[ratchet]" feature of [spotless]. If you get an error from spotless during
build or CI, you can fix them with:

    mvn spotless:apply

[issues]: https://github.com/Inform-Software/sonar-groovy/issues/new
[Google Java Style]: https://google.github.io/styleguide/javaguide.html
[ratchet]: https://github.com/diffplug/spotless/tree/main/plugin-maven#ratchet
[spotless]: https://github.com/diffplug/spotless#-spotless-keep-your-code-spotless

### Updating CodeNarc

In the directory `codenarc-converter` there is a little helper tool to convert
CodeNarc rules to SonarQube rules. To do its job it needs a source copy of
CodeNarc - this is currently achieved by including the used CodeNarc version as
a git subbmodule. If you need to update CodeNarc, you need to update that
submodule too:

```
git submodule init
cd codenarc-converter/CodeNarc
git checkout vX.Y.Z
cd ..
git add CodeNarc
```

You should then run the `codenarc-converter` (Running `mvn verify` should be
enough if the project is set up correctly) and merge descriptions from
`codenarc-converter/target/results/rules.xml` into
`sonar-groovy-plugin/src/main/resources/org/sonar/plugins/groovy/rules.xml`.
The converter does a pretty crude job converting CodeNarc's [APT] documentation
into SonarQube rule descriptions.

[APT]: https://maven.apache.org/doxia/references/apt-format.html
