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
 * Banking's trade, counterparty, netting-set, VaR and exposure tables carry no rules of their own: a person whose row rule limits them on the
 * table's kind sees none of their rows, and every other reader, whatever their role (shipped or defined by the site), sees every row.
 */
@Tag("module")
@Tag("module-banking")
class TableRowRulesTest {

    /** The tables that stay without rules, so that no role loses a row it saw. */
    static final List<String> RULE_LESS = List.of("banking.trades_basic_trade", "banking.live_trading_trade", "banking.trading_cashflows_trades",
            "banking.trading_cashflows_legs", "banking.trading_cashflows_payments", "banking.trading_cashflows_cashflows",
            "banking.counterparty_exposure_counterparties", "banking.counterparty_exposure_netting_sets", "banking.live_exposure_netting",
            "banking.counterparty_exposure_official", "banking.market_risk_var_official", "banking.var_limits");

    static final DataNode RATES = DataNode.of(Map.of("DESK", "DESK-RATES"));

    private static Catalogue catalogue() throws IOException {
        List<TableDef> tables = new ArrayList<>();
        try (var files = Files.list(Path.of(com.ash.drishtiplatform.lake.tck.TestRoots.module()).resolve("../../tables/banking").normalize())) {
            for (Path f : files.filter(x -> x.getFileName().toString().endsWith(".table.yaml")).sorted().toList()) {
                tables.add(TableYaml.read(Files.readString(f)).table());
            }
        }
        return Catalogue.of(tables, List.of());
    }

    @Test
    void aSiteRoleWithNoRowRuleSeesEveryRowAndARowLimitedPersonNone() throws IOException {
        Catalogue c = catalogue();
        for (String name : RULE_LESS) {
            TableDef t = c.effective(TableName.Ref.parse(name)).orElseThrow();
            assertThat(t.rules()).as(name + " has no rules of its own").isEmpty();
            assertThat(t.rowsOpen()).as(name + " is not open").isFalse();
            String kind = c.rootKind(t);
            assertThat(kind).as(name + " reads a kind").isNotNull();
            ModelAnswers.Reader site = new ModelAnswers.Reader(Set.of("fx-desk-site-role"), Map.of(), true);
            ModelAnswers.Reader deskHead = new ModelAnswers.Reader(Set.of("desk-head"), Map.of("desks", List.of("DESK-FX")), true);
            ModelAnswers.Reader limited = new ModelAnswers.Reader(Set.of("risk"), Map.of(), true, kind::equals);
            assertThat(TableAccess.of(t, site, false, kind).allows(RATES)).as(name + ": a site role with no row rule").isTrue();
            assertThat(TableAccess.of(t, deskHead, false, kind).allows(RATES)).as(name + ": a desk-head with no row rule").isTrue();
            assertThat(TableAccess.of(t, limited, false, kind).allows(RATES)).as(name + ": a person limited on " + kind).isFalse();
        }
    }
}
