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

import org.junit.Test;

public class SqlTextTest {

  @Test
  public void tellsAStatementFromAnyOtherText() {
    assertThat(SqlText.isStatement("SELECT id, estado\n  FROM pedidos")).isTrue();
    assertThat(SqlText.isStatement("insert into pedidos (id) values (1)")).isTrue();
    assertThat(SqlText.isStatement("Update ventas.pedidos Set estado = 'A'")).isTrue();
    assertThat(SqlText.isStatement("delete from pedidos")).isTrue();
    assertThat(SqlText.isStatement("merge into pedidos p using nuevos n")).isTrue();
    assertThat(SqlText.isStatement("{call ventas.cerrar_dia(?)}")).isTrue();
    assertThat(SqlText.isStatement("exec cerrar_dia (1)")).isTrue();

    assertThat(SqlText.isStatement("Seleccione un pedido de la lista")).isFalse();
    assertThat(SqlText.isStatement("update the status of the order")).isFalse();
    assertThat(SqlText.isStatement("select the order")).isFalse();
    assertThat(SqlText.isStatement("llamar al servicio")).isFalse();
  }

  @Test
  public void tellsAPieceOfAStatementThatEndsWhereAValueGoes() {
    assertThat(SqlText.isFragment(" and estado = '")).isTrue();
    assertThat(SqlText.isFragment(" WHERE id =")).isTrue();
    assertThat(SqlText.isFragment(" or nombre like '%")).isTrue();
    assertThat(SqlText.isFragment(") values (")).isTrue();
    assertThat(SqlText.isFragment(" and codigo in (")).isTrue();
    assertThat(SqlText.isFragment(" where ")).isTrue();
    assertThat(SqlText.isFragment(" group by estado HAVING ")).isTrue();
    assertThat(SqlText.isFragment(" where")).isFalse();

    assertThat(SqlText.isFragment(" order by fecha")).isFalse();
    assertThat(SqlText.isFragment("Pedido recibido: ")).isFalse();
    assertThat(SqlText.isFragment("'")).isFalse();
  }

  @Test
  public void aValueGoesAfterAComparisonAndNotAfterTheNameOfATable() {
    assertThat(SqlText.endsWhereAValueGoes("select * from pedidos where id = ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("select * from pedidos where id = '")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("where nombre like '%")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("insert into pedidos values (")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("values (1, ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("where fecha between ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("where codigo in ")).isTrue();

    assertThat(SqlText.endsWhereAValueGoes("select * from ")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("select * from ventas.")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("insert into ")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("update ")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("select ")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("where origin")).isFalse();
  }

  @Test
  public void aConditionBuiltSomewhereElseGoesAfterTheWordThatOpensIt() {
    assertThat(SqlText.endsWhereAValueGoes("select * from pedidos where ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("select * from pedidos where estado = 1 AND ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("where estado = 1 or ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("join lineas l on ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("group by estado having ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("update pedidos set ")).isTrue();
    assertThat(SqlText.endsWhereAValueGoes("select * from pedidos order by ")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("select * from pedidos where")).isFalse();
    assertThat(SqlText.endsWhereAValueGoes("select * from brand ")).isFalse();
  }
}
