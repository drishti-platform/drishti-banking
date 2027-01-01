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
import com.ash.drishtiplatform.framework.tables.def.TableDef;
import com.ash.drishtiplatform.framework.tables.def.TableName;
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
 * Banking's trade, counterparty, netting-set, VaR and exposure tables are open to every desk: each declares {@code rows: open}, so a person
 * whose row rule limits them on the table's kind sees every row, as every other reader does. Only the trading-risk tables keep rules by desk.
 */
@Tag("module")
@Tag("module-banking")
class TableRowRulesTest {

    /** The tables open to every reader of their kind; the last three are read over another table and say so themselves. */
    static final List<String> OPEN = List.of("banking.trades_basic_trade", "banking.live_trading_trade", "banking.trading_cashflows_trades",
            "banking.trading_cashflows_legs", "banking.trading_cashflows_payments", "banking.trading_cashflows_cashflows",
            "banking.counterparty_exposure_counterparties", "banking.counterparty_exposure_netting_sets", "banking.live_exposure_netting",
            "banking.counterparty_exposure_official", "banking.market_risk_var_official", "banking.var_limits",
            "banking.counterparty_exposure_official_counterparties", "banking.counterparty_exposure_official_netting_sets",
            "banking.market_risk_var_latest");

    static final DataNode RATES = DataNode.of(Map.of("DESK", "DESK-RATES"));

    private static List<TableDef> tables() throws IOException {
        List<TableDef> tables = new ArrayList<>();
        try (var files = Files.list(Path.of(com.ash.drishtiplatform.lake.tck.TestRoots.module()).resolve("../../tables/banking").normalize())) {
            for (Path f : files.filter(x -> x.getFileName().toString().endsWith(".table.yaml")).sorted().toList()) {
                tables.add(TableYaml.read(Files.readString(f)).table());
            }
        }
        return tables;
    }

    @Test
    void everyTableOverAKindSaysWhoSeesItsRows() throws IOException {
        List<TableDef> tables = tables();
        Catalogue c = Catalogue.of(tables, List.of());
        List<String> open = new ArrayList<>();
        for (TableDef own : tables) {
            TableDef t = c.effective(TableName.Ref.parse(own.name())).orElseThrow();
            if (c.rootKind(t) == null) {
                continue;
            }
            assertThat(!t.rules().isEmpty() || t.rowsOpen()).as(own.name() + " has row rules or rows: open").isTrue();
            if (t.rowsOpen()) {
                open.add(own.name());
            }
        }
        assertThat(open).containsExactlyInAnyOrderElementsOf(OPEN);
    }

    @Test
    void aRowLimitedPersonSeesEveryRowOfAnOpenTable() throws IOException {
        Catalogue c = Catalogue.of(tables(), List.of());
        for (String name : OPEN) {
            TableDef t = c.effective(TableName.Ref.parse(name)).orElseThrow();
            String kind = c.rootKind(t);
            ModelAnswers.Reader limited = new ModelAnswers.Reader(Set.of("trader-endur"), Map.of(), true, kind::equals);
            assertThat(TableAccess.of(t, limited, false, kind).allows(RATES)).as(name + ": a person limited on " + kind).isTrue();
        }
    }
}
