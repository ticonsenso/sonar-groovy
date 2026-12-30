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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import org.sonar.plugins.groovy.iflow.DesignModel.Node;

public class DesignModelTest {

  private static final String DESIGN =
      String.join(
          "\n",
          "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
          "<bpmn2:definitions xmlns:bpmn2=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
              + " xmlns:ifl=\"http:///com.sap.ifl.model/Ifl.xsd\""
              + " xmlns:bpmndi=\"http://www.omg.org/spec/BPMN/20100524/DI\">",
          "<bpmn2:collaboration name=\"Default Collaboration\">",
          "<bpmn2:participant ifl:type=\"EndpointSender\" name=\"OP_TIENDA\"/>",
          "<bpmn2:messageFlow name=\"HTTPS_SND_Pedidos\">",
          "<bpmn2:extensionElements>",
          "<ifl:property>",
          "<key>ComponentType</key>",
          "<value>HTTPS</value>",
          "</ifl:property>",
          "<ifl:property>",
          "<key>ComponentType</key>",
          "<value>Repetido</value>",
          "</ifl:property>",
          "<ifl:property>",
          "<key>sinValor</key>",
          "</ifl:property>",
          "</bpmn2:extensionElements>",
          "</bpmn2:messageFlow>",
          "</bpmn2:collaboration>",
          "<bpmn2:process name=\"Integration Process\">",
          "<bpmn2:extensionElements>",
          "<ifl:property>",
          "<key>transactionalHandling</key>",
          "<value> Not Required </value>",
          "</ifl:property>",
          "</bpmn2:extensionElements>",
          "<bpmn2:subProcess name=\"Errores\">",
          "<bpmn2:startEvent name=\"Error Start\">",
          "<bpmn2:errorEventDefinition/>",
          "</bpmn2:startEvent>",
          "<bpmn2:endEvent name=\"End\">",
          "<bpmn2:messageEventDefinition/>",
          "</bpmn2:endEvent>",
          "</bpmn2:subProcess>",
          "</bpmn2:process>",
          "<bpmndi:BPMNDiagram name=\"Default Collaboration Diagram\">",
          "<bpmndi:BPMNPlane>",
          "<bpmndi:BPMNShape name=\"Dibujo\"/>",
          "</bpmndi:BPMNPlane>",
          "</bpmndi:BPMNDiagram>",
          "</bpmn2:definitions>");

  @Test
  public void readsTheElementsWithTheirOwnPropertiesAndTheirLines() throws IOException {
    DesignModel design = read(DESIGN);

    Node channel = design.nodes(DesignModel.CHANNEL).get(0);
    assertThat(channel.name()).isEqualTo("HTTPS_SND_Pedidos");
    assertThat(channel.line()).isEqualTo(5);
    assertThat(channel.property("ComponentType")).isEqualTo("HTTPS");
    assertThat(channel.lineOf("ComponentType")).isEqualTo(9);
    assertThat(channel.property("sinValor")).isEmpty();
    assertThat(channel.lineOf("sinValor")).isEqualTo(5);
    assertThat(channel.properties()).containsOnlyKeys("ComponentType");

    Node process = design.nodes(DesignModel.PROCESS).get(0);
    assertThat(process.property("transactionalHandling")).isEqualTo("Not Required");
    assertThat(process.properties().get("transactionalHandling").text())
        .isEqualTo(" Not Required ");
    assertThat(design.nodes(DesignModel.PARTICIPANT).get(0).attribute("type"))
        .isEqualTo("EndpointSender");
    assertThat(process.attribute("type")).isEmpty();
  }

  @Test
  public void keepsEachElementInsideTheOneThatHoldsIt() throws IOException {
    DesignModel design = read(DESIGN);

    Node process = design.nodes(DesignModel.PROCESS).get(0);
    List<Node> handlers = process.children(DesignModel.SUB_PROCESS);
    assertThat(handlers).extracting(Node::name).containsExactly("Errores");
    Node handler = handlers.get(0);
    assertThat(handler.children(DesignModel.START_EVENT).get(0).hasChild("errorEventDefinition"))
        .isTrue();
    assertThat(handler.children(DesignModel.END_EVENT).get(0).hasChild("errorEventDefinition"))
        .isFalse();
    assertThat(process.withDescendants())
        .extracting(Node::kind)
        .containsExactly(
            "process",
            "subProcess",
            "startEvent",
            "errorEventDefinition",
            "endEvent",
            "messageEventDefinition");
    assertThat(process.hasChild(DesignModel.START_EVENT)).isFalse();
  }

  @Test
  public void leavesTheDrawingOut() throws IOException {
    DesignModel design = read(DESIGN);

    assertThat(design.nodes()).extracting(Node::name).doesNotContain("Dibujo");
    assertThat(design.nodes()).extracting(Node::kind).doesNotContain("BPMNDiagram", "BPMNShape");
  }

  @Test
  public void tellsWhetherTheValueOfSomePropertyHasAText() throws IOException {
    DesignModel design = read(DESIGN);

    assertThat(design.mentions("Not Required")).isTrue();
    assertThat(design.mentions("transactionalHandling")).isFalse();
  }

  @Test
  public void aDesignThatIsNotXmlIsNotRead() {
    assertThatThrownBy(() -> read("<a><b></a>")).isInstanceOf(IOException.class);
  }

  private static DesignModel read(String design) throws IOException {
    return DesignModel.read(new ByteArrayInputStream(design.getBytes(StandardCharsets.UTF_8)));
  }
}
