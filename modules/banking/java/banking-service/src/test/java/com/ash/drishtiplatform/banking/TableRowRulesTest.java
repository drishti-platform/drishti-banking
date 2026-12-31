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
 * The row rules of the shipped tables over trades, counterparties, netting sets, VaR limits and the official exposure and VaR records: every
 * shipped role that reads a table's kind sees every row, a desk-head sees their own desks' trades where a row names its desk and every row
 * where it names none, and a role that does not read the kind sees none. None of the tables is open.
 */
@Tag("module")
@Tag("module-banking")
class TableRowRulesTest {

    /** Tables whose rows name their desk; {@code trading_risk_trades} already had its rules. */
    static final List<String> BY_DESK = List.of("banking.trades_basic_trade", "banking.live_trading_trade");

    /** The framework's roles, which read every kind, and the reading roles the request for these rules names. */
    static final List<String> EVERY_KIND = List.of("risk", "analyst", "admin", "viewer", "author", "approver", "pivot-approver", "market-risk",
            "credit-risk");

    static final List<String> RISK = List.of("risk-viewer", "risk-manager", "risk-officer");

    static final List<String> TRADE = List.of("trader", "trade-editor", "trader-ici", "trader-swapone", "trader-murex", "trader-endur", "trader-wss",
            "trader-calypso");

    /** Every table with rules here that names no desk, with the other roles that read its kind; the last three are read over another table. */
    static final Map<String, List<String>> NO_DESK = Map.ofEntries(Map.entry("banking.trading_cashflows_trades", TRADE),
            Map.entry("banking.trading_cashflows_legs", TRADE), Map.entry("banking.trading_cashflows_payments", TRADE),
            Map.entry("banking.trading_cashflows_cashflows", TRADE),
            Map.entry("banking.counterparty_exposure_counterparties", List.of("trader", "climate-analyst", "treasury")),
            Map.entry("banking.counterparty_exposure_netting_sets", RISK), Map.entry("banking.live_exposure_netting", RISK),
            Map.entry("banking.counterparty_exposure_official", RISK), Map.entry("banking.market_risk_var_official", RISK),
            Map.entry("banking.var_limits", RISK), Map.entry("banking.counterparty_exposure_official_counterparties", RISK),
            Map.entry("banking.counterparty_exposure_official_netting_sets", RISK), Map.entry("banking.market_risk_var_latest", RISK));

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

    private static void seesEveryRow(Catalogue c, String table, String role) {
        TableAccess a = access(c, table, new ModelAnswers.Reader(Set.of(role), Map.of(), true));
        assertThat(a.allows(RATES) && a.allows(FX)).as(table + " for " + role).isTrue();
    }

    @Test
    void aDeskHeadSeesTheirOwnDeskWhereARowNamesOneAndEveryRowWhereItNamesNone() throws IOException {
        Catalogue c = catalogue();
        for (String table : BY_DESK) {
            assertThat(access(c, table, DESK_HEAD).allows(RATES)).as(table).isTrue();
            assertThat(access(c, table, DESK_HEAD).allows(FX)).as(table).isFalse();
        }
        for (String table : NO_DESK.keySet()) {
            assertThat(access(c, table, DESK_HEAD).allows(RATES) && access(c, table, DESK_HEAD).allows(FX)).as(table).isTrue();
        }
    }

    @Test
    void everyShippedRoleThatReadsTheKindSeesEveryRowAndAnotherRoleNone() throws IOException {
        Catalogue c = catalogue();
        for (String table : BY_DESK) {
            EVERY_KIND.forEach(role -> seesEveryRow(c, table, role));
            RISK.forEach(role -> seesEveryRow(c, table, role));
        }
        NO_DESK.forEach((table, others) -> {
            EVERY_KIND.forEach(role -> seesEveryRow(c, table, role));
            others.forEach(role -> seesEveryRow(c, table, role));
        });
        for (String table : NO_DESK.keySet()) {
            assertThat(access(c, table, new ModelAnswers.Reader(Set.of("retail"), Map.of(), true)).none()).as(table).isTrue();
        }
    }
}
