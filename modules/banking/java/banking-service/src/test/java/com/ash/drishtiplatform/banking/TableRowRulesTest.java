/*
 * Project Drishti · Any data. Any domain. One grammar.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
package com.ash.drishtiplatform.banking;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.api.DataNode;
import com.ash.drishtiplatform.framework.tables.answer.ModelAnswers;
import com.ash.drishtiplatform.framework.tables.answer.TableAccess;
import com.ash.drishtiplatform.framework.tables.catalog.Catalogue;
import com.ash.drishtiplatform.framework.tables.def.TableName;
import com.ash.drishtiplatform.framework.tables.def.TableDef;
import com.ash.drishtiplatform.framework.tables.yaml.TableYaml;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The row rules of the shipped tables over trades, counterparties, netting sets and the official exposure and VaR records: a desk-head sees
 * the trades of their own desks and, where a row names no desk, nothing; risk, analyst and admin see every row. None of them is open.
 */
@Tag("module")
@Tag("module-banking")
class TableRowRulesTest {

    /** Tables whose rows name their desk. */
    static final List<String> BY_DESK = List.of("banking.trades_basic_trade", "banking.live_trading_trade", "banking.trading_risk_trades");

    /** Tables whose rows name no desk; the last three are read over another table and take its rules. */
    static final List<String> NO_DESK = List.of("banking.trading_cashflows_trades", "banking.trading_cashflows_legs", "banking.trading_cashflows_payments",
            "banking.trading_cashflows_cashflows", "banking.counterparty_exposure_counterparties", "banking.counterparty_exposure_netting_sets",
            "banking.live_exposure_netting", "banking.counterparty_exposure_official", "banking.market_risk_var_official",
            "banking.counterparty_exposure_official_counterparties", "banking.counterparty_exposure_official_netting_sets", "banking.market_risk_var_latest");

    static final DataNode RATES = DataNode.of(Map.of("DESK", "DESK-RATES"));
    static final DataNode FX = DataNode.of(Map.of("DESK", "DESK-FX"));
    static final ModelAnswers.Reader DESK_HEAD = new ModelAnswers.Reader(Set.of("desk-head"), Map.of("desks", List.of("DESK-RATES")), true);

    private static Catalogue catalogue() throws IOException {
        List<TableDef> tables = new ArrayList<>();
        try (var files = Files.list(Path.of(com.ash.drishtiplatform.lake.tck.TestRoots.module()).resolve("../../tables/banking").normalize())) {
            for (Path f : files.filter(x -> x.getFileName().toString().endsWith(".table.yaml")).sorted().toList()) {
                tables.add(TableYaml.read(Files.readString(f)).table());
            }
        }
        return Catalogue.of(tables, List.of());
    }

    private static TableAccess access(Catalogue c, String table, ModelAnswers.Reader who) {
        TableDef t = c.effective(TableName.Ref.parse(table)).orElseThrow();
        assertThat(t.rules()).as(table + " has row rules").isNotEmpty();
        return TableAccess.of(t, who);
    }

    @Test
    void aDeskHeadSeesTheirOwnDeskAndNoRowThatNamesNoDesk() throws IOException {
        Catalogue c = catalogue();
        for (String table : BY_DESK) {
            assertThat(access(c, table, DESK_HEAD).allows(RATES)).as(table).isTrue();
            assertThat(access(c, table, DESK_HEAD).allows(FX)).as(table).isFalse();
        }
        for (String table : NO_DESK) {
            assertThat(access(c, table, DESK_HEAD).none()).as(table).isTrue();
            assertThat(access(c, table, DESK_HEAD).allows(RATES)).as(table).isFalse();
        }
    }

    @Test
    void riskAnalystAndAdminSeeEveryRowAndAnotherRoleNone() throws IOException {
        Catalogue c = catalogue();
        List<String> all = new ArrayList<>(BY_DESK);
        all.addAll(NO_DESK);
        for (String table : all) {
            for (String role : List.of("risk", "analyst", "admin")) {
                TableAccess a = access(c, table, new ModelAnswers.Reader(Set.of(role), Map.of(), true));
                assertThat(a.allows(RATES) && a.allows(FX)).as(table + " for " + role).isTrue();
            }
            assertThat(access(c, table, new ModelAnswers.Reader(Set.of("viewer"), Map.of(), true)).none()).as(table).isTrue();
        }
    }
}
