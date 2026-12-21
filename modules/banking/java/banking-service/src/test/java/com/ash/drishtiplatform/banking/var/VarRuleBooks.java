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
package com.ash.drishtiplatform.banking.var;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One small book for each rule by which the server's own route refuses a date, or rejects, leaves out or changes a row (VAR_GUIDE.md
 * sections 8.4 and 15), and what the engine route does with it ({@link VarBothRoutesTest} asks both). Every rule has business dates of its
 * own, fixed and before the tests' clock; the scenario days are fixed too, before all of them.
 */
final class VarRuleBooks {

    /** What the engine route does with a rule's date. */
    enum Route {
        /** The engine answers, with the figures of the in-tree route. */
        ENGINE,
        /** The engine refuses with the code named, and the server answers by its own route. */
        OWN,
        /** The engine refuses with the code named, and so does the request: no figure is given. */
        REFUSED,
        /**
         * The engine answers where the in-tree route does not: it takes a row the in-tree route rejects (a blank field that no figure needs), or a date
         * it refuses (a scenario day not before the business date). The known differences between the routes.
         */
        TAKEN,
        /**
         * The engine leaves a row out, counted and named, where the in-tree route takes it (it derives rates, reads a currency in small letters, or needs
         * no value outside the window). The known differences the other way.
         */
        LEFT
    }

    /**
     * A rule: its number in the list of rules, what the engine route does, the engine's code ({@code null}: it answers; with {@link Route#ENGINE} both routes answer the date before), words of the in-tree
     * route that prove the rule was met ({@code null}: none are given), and the request's parameters beside the scope and the date.
     */
    record Rule(int no, String name, Route route, String code, String inTree, Map<String, String> asked, LocalDate day, Consumer<Book> book) {
        @Override
        public String toString() {
            return no + " " + name;
        }
    }

    /** A date's rows: T1 and T5 as P&L vectors, P1 as scenario PVs in EUR, one scenario set, the FX of EUR. */
    static final class Book {
        final LocalDate day;
        final List<Map<String, Object>> pnl = new ArrayList<>();
        final List<Map<String, Object>> pvs = new ArrayList<>();
        final List<Map<String, Object>> sets = new ArrayList<>();
        final List<Map<String, Object>> fx = new ArrayList<>();
        final List<Map<String, Object>> spot = new ArrayList<>();
        final List<Map<String, Object>> limits;

        Book(LocalDate day) {
            this.day = day;
            pnl.add(trade("T1", "BOOK-1", "DESK-X", "LE-A", scale(U, 100)));
            pnl.add(trade("T5", "BOOK-3", "DESK-Y", "LE-B", scale(V, 50)));
            pvs.add(VarIntradayLake.pv(day, "P1", "EUR", 1000, VarPvFixture.plus(1000, U, 10), "FULL", batch(), at("06"), "HS-20"));
            sets.add(set("HS-20", null, DAYS));
            fx.add(rate("EUR", 1.20, eurRates(), "HS-20"));
            limits = new ArrayList<>(VarLakeFixture.limits(day));
        }

        String batch() {
            return "B-" + day + "-01";
        }

        String at(String hour) {
            return day + "T" + hour + ":00:00Z";
        }

        Map<String, Object> trade(String id, String book, String desk, String le, double[] pnl) {
            return VarIntradayLake.vector(day, id, book, desk, le, "USD", 100, pnl, "VALIDATED", "FULL", batch(), at("06"));
        }

        /** A third trade, the one a rule is about. */
        Map<String, Object> third(Object vector) {
            Map<String, Object> t = trade("T3", "BOOK-1", "DESK-X", "LE-A", scale(V, 10));
            t.put("PNL", vector);
            pnl.add(t);
            return t;
        }

        Map<String, Object> third() {
            return third(scale(V, 10));
        }

        /** A second trade of scenario PVs, the one a rule is about. */
        Map<String, Object> pv(String ccy, Object values) {
            Map<String, Object> t = VarIntradayLake.pv(day, "P2", ccy, 2000, null, "FULL", batch(), at("06"), "HS-20");
            t.put("SCENARIO_PV", values);
            pvs.add(t);
            return t;
        }

        Map<String, Object> pv() {
            return pv("EUR", VarPvFixture.plus(2000, V, 5));
        }

        /** An intraday update of a trade. */
        Map<String, Object> update(String id, String status, double[] vector, String batch, String hour) {
            Map<String, Object> u = VarIntradayLake.vector(day, id, "BOOK-1", "DESK-X", "LE-A", "USD", 150, vector, status, "INTRADAY", batch, at(hour));
            pnl.add(u);
            return u;
        }

        Map<String, Object> set(String id, String type, List<String> days) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("SCENARIO_SET_ID", id);
            s.put("BUSINESS_DATE", day.toString());
            s.put("SCENARIO_DATES", days);
            if (type != null) {
                s.put("SET_TYPE", type);
            }
            return s;
        }

        /** A stress set and T1's vector under it, from a run of its own. */
        void stress(String id, String type) {
            sets.add(set(id, type, DAYS));
            Map<String, Object> t = trade("T1", "BOOK-1", "DESK-X", "LE-A", scale(U, 300));
            t.put("SCENARIO_SET_ID", id);
            t.put("VECTOR_ID", "PV-T1-" + id);
            t.put("BATCH_ID", "B-STRESS");
            pnl.add(t);
        }

        Map<String, Object> rate(String ccy, double base, double[] rates, String set) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("FX_SCENARIO_ID", "FXS-" + ccy + "-" + set);
            d.put("BUSINESS_DATE", day.toString());
            d.put("SCENARIO_SET_ID", set);
            d.put("CURRENCY", ccy);
            d.put("QUOTE", "USD per 1 " + ccy);
            d.put("RATE", base);
            d.put("RATES", Arrays.stream(rates).boxed().toList());
            return d;
        }

        /** The FX history of USD/CAD: 1.25, but 1.00 on one scenario day. */
        void cadHistory() {
            List<Map<String, Object>> history = new ArrayList<>();
            history.add(Map.of("DATE", "2025-12-26", "MID", 1.25));
            for (int j = 0; j < DAYS.size(); j++) {
                history.add(Map.of("DATE", DAYS.get(j), "MID", j == 10 ? 1.00 : 1.25));
            }
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("PAIR", "FX-USDCAD");
            s.put("BUSINESS_DATE", day.toString());
            s.put("MID", 1.25);
            s.put("CONVENTIONS", Map.of("BASE", "USD", "QUOTE", "CAD"));
            s.put("HISTORY", history);
            spot.add(s);
        }

        /** A position a source system supplies as one record. */
        Map<String, Object> position(String id, String tradeIds) {
            Map<String, Object> p = trade(null, "BOOK-2", "DESK-X", "LE-A", scale(V, 20));
            p.put("VECTOR_ID", "PV-" + id);
            p.put("GRAIN", "POSITION");
            p.put("POSITION_ID", id);
            p.put("SOURCE_SYSTEM", "CALYPSO");
            p.put("TRADE_IDS", tradeIds);
            pnl.add(p);
            return p;
        }
    }

    /** The scenario days of a set. */
    static final int N = 25;
    /** The two instruments of {@link VarLakeFixture}, with five days before them. */
    static final double[] U = join(new double[] {2, -3, 1, 0, 4}, VarLakeFixture.U);
    static final double[] V = join(new double[] {-1, 3, 0, 2, -2}, VarLakeFixture.V);

    private static double[] join(double[] a, double[] b) {
        double[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static double[] eurRates() {
        return join(new double[] {1.20, 1.21, 1.19, 1.20, 1.18}, VarPvFixture.eurRates());
    }

    /** The scenario days. */
    static final List<String> DAYS = VarStressApiTest.days(LocalDate.of(2025, 12, 29), N);
    /** The days of a date's figures, the newest: the three before them are outside the window. */
    static final int WINDOW = 22;
    /** The first business date of the books: the one date with no scenario set on it or before it. */
    static final LocalDate FIRST = LocalDate.of(2026, 2, 3);
    private static final Map<String, String> STRESSED = Map.of("set", "stressed");

    private static double[] scale(double[] v, double f) {
        return VarLakeFixture.scale(v, f);
    }

    private static List<Object> holding(Object x, int at) {
        List<Object> v = new ArrayList<>();
        for (double d : scale(V, 10)) {
            v.add(d);
        }
        v.set(at, x);
        return v;
    }

    private static final List<Rule> RULES = new ArrayList<>();
    private static final List<LocalDate> PLAIN = new ArrayList<>();
    private static LocalDate next = FIRST;

    /** Holidays of the business calendar: a request of one is answered for the business date before it. */
    private static final java.util.Set<LocalDate> HOLIDAYS = java.util.Set.of(LocalDate.of(2026, 2, 16), LocalDate.of(2026, 4, 3), LocalDate.of(2026, 5, 25),
            LocalDate.of(2026, 6, 19), LocalDate.of(2026, 7, 3), LocalDate.of(2026, 9, 7));

    private static LocalDate weekday() {
        LocalDate d = next;
        do {
            next = next.plusDays(1);
        } while (next.getDayOfWeek().getValue() > 5 || HOLIDAYS.contains(next));
        return d;
    }

    private static void rule(int no, String name, Route route, String code, String inTree, Map<String, String> asked, Consumer<Book> book) {
        if (no != 1) {
            PLAIN.add(weekday());                                       // a whole date before it: the one a refused date is answered from
        }
        RULES.add(new Rule(no, name, route, code, inTree, asked, weekday(), book));
    }

    private static void same(int no, String name, String inTree, Consumer<Book> book) {
        rule(no, name, Route.ENGINE, null, inTree, Map.of(), book);
    }

    private static void own(int no, String name, String code, String inTree, Consumer<Book> book) {
        rule(no, name, Route.OWN, code, inTree, Map.of(), book);
    }

    /** A row neither route can use: both leave it out, count it and name it, and answer with the same figures. */
    private static void refused(int no, String name, String inTree, Consumer<Book> book) {
        rule(no, name, Route.ENGINE, null, inTree, Map.of(), book);
    }

    /** The engine leaves the row out (counted and named); the in-tree route takes it. */
    private static void left(int no, String name, String inTree, Consumer<Book> book) {
        rule(no, name, Route.LEFT, null, inTree, Map.of(), book);
    }

    /** The engine refuses the date's rows with the code named ({@code ENG-3006}: it leaves the row out); the server's own route leaves the row out. */
    private static void unusable(int no, String name, String code, String inTree, Consumer<Book> book) {
        rule(no, name, "ENG-3006".equals(code) ? Route.ENGINE : Route.OWN, "ENG-3006".equals(code) ? null : code, inTree, Map.of(), book);
    }

    static {
        // ------------------------------------------------------------------------------------------------------------- the date is refused
        rule(1, "no normal scenario set", Route.REFUSED, "", "no scenario set", Map.of(), b -> b.sets.clear());
        rule(2, "the only normal set is of an earlier business date", Route.REFUSED, "", "no scenario set", Map.of(), b -> b.sets.clear());
        own(3, "two normal sets", "RSK-3176", "2 scenario sets", b -> b.sets.add(b.set("HS-21", null, DAYS)));
        rule(4, "no stress set", Route.REFUSED, "", "no stress scenario set", STRESSED, b -> { });
        rule(5, "two stress sets", Route.OWN, "RSK-3176", "2 stress scenario sets", STRESSED, b -> {
            b.stress("HS-STRESS-A", "STRESS");
            b.stress("HS-STRESS-B", "STRESS");
        });
        own(6, "scenario days out of order", "RSK-3177", "not in date order", b -> {
            List<String> days = new ArrayList<>(DAYS);
            java.util.Collections.swap(days, 8, 9);
            b.sets.set(0, b.set("HS-20", null, days));
        });
        rule(7, "a scenario day not before the business date", Route.TAKEN, null, "not before the business date", Map.of(), b -> {
            List<String> days = new ArrayList<>(DAYS);
            days.set(days.size() - 1, b.day.toString());
            b.sets.set(0, b.set("HS-20", null, days));
        });
        own(7, "the same, with an update", "RSK-3170", "not before the business date", b -> {
            List<String> days = new ArrayList<>(DAYS);
            days.set(days.size() - 1, b.day.toString());
            b.sets.set(0, b.set("HS-20", null, days));
            b.update("T1", "AMENDED", scale(U, 150), "B-I1", "10");
        });
        own(8, "a set without scenario days", "RSK-3177", "has no SCENARIO_DATES", b -> b.sets.set(0, b.set("HS-20", null, List.of())));
        own(9, "two runs", "RSK-3171", "2 runs", b -> b.third().put("BATCH_ID", "B-" + b.day + "-02"));
        rule(10, "rows of another scenario set", Route.ENGINE, "ENG-3006", "HS-99", Map.of(), b -> b.third().put("SCENARIO_SET_ID", "HS-99"));
        own(11, "a trade twice", "RSK-3175", "T1", b -> {
            Map<String, Object> again = b.trade("T1", "BOOK-1", "DESK-X", "LE-A", scale(U, 1));
            again.put("VECTOR_ID", "PV-T1-again");
            b.pnl.add(again);
        });
        rule(12, "a book under two desks", Route.REFUSED, "ENG-9000", "sits under both", Map.of(), b -> b.third().put("DESK", "DESK-Y"));
        own(15, "one system in two forms", "RSK-3174", "one source system sends one form", b -> b.pv().put("SOURCE_SYSTEM", "MUREX"));
        own(16, "a supplied position that covers a trade also sent", "RSK-3173", "T1", b -> b.position("POS-9", "[\"T1\"]"));
        // --------------------------------------------------------------------------------------------------------------- a row is rejected
        own(17, "an update of another scenario set", "RSK-3170", "HS-99",
                b -> b.update("T1", "AMENDED", scale(U, 150), "B-I1", "10").put("SCENARIO_SET_ID", "HS-99"));
        rule(18, "no VALUE_TYPE", Route.TAKEN, null, "no VALUE_TYPE", Map.of(), b -> b.third().put("VALUE_TYPE", null));
        rule(19, "no GRAIN", Route.TAKEN, null, "no GRAIN", Map.of(), b -> b.third().put("GRAIN", null));
        rule(20, "no SOURCE_SYSTEM", Route.TAKEN, null, "no SOURCE_SYSTEM", Map.of(), b -> b.third().put("SOURCE_SYSTEM", null));
        refused(21, "no CURRENCY", "no CURRENCY", b -> {
            Map<String, Object> t = b.third();
            t.put("CURRENCY", null);
            t.put("REPORTING_CCY", null);
        });
        unusable(22, "an unknown VALUE_TYPE", "RSK-3174", "is not PV or PNL", b -> b.third().put("VALUE_TYPE", "DELTA"));
        unusable(23, "an unknown GRAIN", "RSK-3174", "is not TRADE or POSITION", b -> b.third().put("GRAIN", "BOOK"));
        unusable(24, "a VALUE_TYPE of the other table", "RSK-3174", "but the record is", b -> b.third().put("VALUE_TYPE", "PV"));
        unusable(25, "a trade without its id", "RSK-3174", "without a TRADE_ID", b -> {
            Map<String, Object> t = b.third();
            t.put("TRADE_ID", null);
            t.put("VECTOR_ID", "PV-T3-no-id");
        });
        unusable(26, "a trade with a position id", "RSK-3174", "with a POSITION_ID", b -> b.third().put("POSITION_ID", "POS-9"));
        unusable(27, "a position without its id", "ENG-3006", "without a POSITION_ID", b -> b.position("POS-9", null).put("POSITION_ID", null));
        unusable(28, "a position with a trade id", "RSK-3174", "with a TRADE_ID", b -> b.position("POS-9", null).put("TRADE_ID", "T9"));
        refused(30, "failed, with a vector", "STATUS is failed", b -> b.third().put("STATUS", "failed"));
        refused(31, "a short vector", "the vector has 24 values", b -> b.third(Arrays.copyOf(scale(V, 10), N - 1)));
        refused(32, "a null in a vector", "a null or NaN", b -> b.third(holding(null, 17)));
        refused(33, "a P&L currency without FX", "no CAD scenario FX", b -> foreign(b, "CAD"));
        refused(34, "failed, with scenario PVs", "STATUS is failed", b -> b.pv().put("STATUS", "failed"));
        refused(35, "short scenario PVs", "has 24 scenario PVs", b -> b.pv("EUR", Arrays.copyOf(VarPvFixture.plus(2000, V, 5), N - 1)));
        refused(36, "a scenario that failed to price", "DRS-5206", b -> b.pv("EUR", holding(null, 17)));
        refused(37, "no BASE_PV", "no BASE_PV", b -> b.pv().put("BASE_PV", null));
        refused(38, "scenario PVs in a currency without FX", "DRS-5207", b -> b.pv("CHF", VarPvFixture.plus(2000, V, 5)));
        unusable(39, "two valuation dates in one row", "RSK-3172", "one run values both on one date", b -> b.pv().put("VALUATION_DATE", b.day.minusDays(1).toString()));
        unusable(40, "valued on another date", "RSK-3172", "not on the business date", b -> {
            Map<String, Object> t = b.pv();
            t.put("VALUATION_DATE", b.day.minusDays(1).toString());
            t.put("BASE_VALUATION_DATE", b.day.minusDays(1).toString());
        });
        own(41, "an update in another form", "RSK-3170", "this update is", b -> {
            Map<String, Object> u = VarIntradayLake.pv(b.day, "T1", "EUR", 1000, VarPvFixture.plus(1000, U, 1), "INTRADAY", "B-I1", b.at("10"), "HS-20");
            u.put("SOURCE_SYSTEM", "MUREX");
            b.pvs.add(u);
        });
        // --------------------------------------------------------------------------------------------------------------- a row is left out
        same(42, "a cancelled trade", null, b -> b.third().put("TRADE_STATUS", "CANCELLED"));
        same(43, "a matured trade", null, b -> b.third().put("MATURITY_DATE", "2026-01-15"));
        same(44, "failed, without a vector", null, b -> b.third(null).put("STATUS", "failed"));
        refused(45, "no vector, not marked failed", null, b -> b.third(null));
        same(46, "the rows of the stress set", null, b -> b.stress("HS-STRESS-A", "STRESS"));
        rule(47, "another window", Route.ENGINE, null, null, Map.of("window", "20"), b -> { });
        same(48, "a stress set by the word STRESSED", null, b -> b.stress("HS-2008", "STRESSED"));
        same(49, "a stress set by its id alone", null, b -> b.stress("HS-STRESS-A", null));
        own(50, "a cancel", "RSK-3170", null, b -> b.update("T5", "CANCELLED", null, "B-I1", "10"));
        own(51, "an amended trade", "RSK-3170", null, b -> b.update("T1", "AMENDED", scale(U, 150), "B-I1", "10"));
        own(52, "a new trade", "RSK-3170", null, b -> b.update("N1", "NEW", scale(V, 30), "B-I1", "10"));
        own(53, "a trade moved to another book", "RSK-3170", null, b -> {
            Map<String, Object> u = b.update("T1", "AMENDED", scale(U, 100), "B-I1", "10");
            u.put("TT_BOOK", "BOOK-3");
            u.put("DESK", "DESK-Y");
            u.put("LEGAL_ENTITY", "LE-B");
        });
        own(54, "an update older than the morning run", "RSK-3170", null, b -> b.update("T1", "AMENDED", scale(U, 150), "B-I1", "05"));
        own(55, "an update older than the one held", "RSK-3170", null, b -> {
            b.update("T1", "AMENDED", scale(U, 150), "B-I2", "11");
            b.update("T1", "AMENDED", scale(U, 400), "B-I1", "10");
        });
        own(57, "an update without a vector", "RSK-3170", null, b -> b.update("T1", "AMENDED", null, "B-I1", "10"));
        // ---------------------------------------------------------------------------------------------------------------- a row is changed
        same(58, "a P&L vector in another currency", null, b -> foreign(b, "EUR"));
        same(59, "scenario PVs to USD", null, b -> b.pv());
        left(60, "rates derived from the FX history", null, b -> {
            b.cadHistory();
            b.pv("CAD", VarPvFixture.plus(2000, V, 5));
        });
        rule(61, "an FX row without its scenario set", Route.REFUSED, "", null, Map.of(), b -> b.fx.get(0).put("SCENARIO_SET_ID", null));
        refused(62, "an FX row longer than the scenario set", null, b -> b.fx.set(0, b.rate("EUR", 1.20, Arrays.copyOf(eurRates(), N + 1), "HS-20")));
        same(63, "a trade currency of its own", null, b -> b.third().put("TRADE_CURRENCY", "EUR"));
        same(64, "a supplied position", null, b -> b.position("POS-9", "[\"X1\", \"X2\"]"));
        same(65, "a position derived by the rules", null, b -> {
            for (String id : List.of("T3", "T4")) {
                Map<String, Object> t = b.trade(id, "BOOK-1", "DESK-X", "LE-A", scale(V, 10));
                t.put("PRODUCT_GROUP", "Fixed income");
                t.put("PRODUCT_TYPE", "GOVT_BOND");
                t.put("SECURITY_ID", "SEC-A");
                b.pnl.add(t);
            }
        });
        same(66, "no product type: the instrument's name", null, b -> b.third().put("PRODUCT_TYPE", null));
        left(67, "a currency in small letters, with spaces", null, b -> {
            Map<String, Object> t = b.third();
            t.put("CURRENCY", " eur ");
            t.put("REPORTING_CCY", null);
        });
        rule(68, "a blank level", Route.REFUSED, "ENG-9000", "sits under both", Map.of(), b -> b.third().put("DESK", null));
        same(69, "limits without a number, and of another hierarchy", null, b -> {
            b.limits.get(1).put("LIMIT_VAR", null);
            Map<String, Object> other = new LinkedHashMap<>(b.limits.get(0));
            other.put("LIMIT_ID", "VL-OTHER");
            other.put("HIERARCHY", "OTHER");
            other.put("NODE_ID", "OTHER~BANK");
            b.limits.add(other);
        });
        left(70, "a bad value outside the window", null, b -> b.third(holding(null, 2)));
        left(71, "a row without its scenario set", null, b -> b.third().put("SCENARIO_SET_ID", null));
        same(72, "a maturity date that is no date", null, b -> b.third().put("MATURITY_DATE", "2026-13-45"));
        left(74, "no scenario FX at all", null, b -> {
            b.fx.clear();
            b.cadHistory();
            b.pvs.clear();
            b.pv("CAD", VarPvFixture.plus(2000, V, 5));
        });
    }

    private static void foreign(Book b, String ccy) {
        Map<String, Object> t = b.third();
        t.put("CURRENCY", ccy);
        t.put("REPORTING_CCY", null);
    }

    static List<Rule> all() {
        return List.copyOf(RULES);
    }

    /** Writes every rule's date, and the whole dates between them. */
    static void write(Path root) throws Exception {
        List<Book> books = new ArrayList<>();
        PLAIN.forEach(d -> books.add(new Book(d)));
        for (Rule r : RULES) {
            Book b = new Book(r.day());
            r.book().accept(b);
            books.add(b);
        }
        books.sort(java.util.Comparator.comparing(b -> b.day));
        Path work = Files.createDirectories(root.resolve("_work"));
        VarLakeFixture.table(root, work, "pnl-vector", "VECTOR_ID", rows(books, b -> b.pnl), VarIntradayLake.VECTOR_COLUMNS, "PNL");
        VarLakeFixture.table(root, work, "scenario-pv", "SCENARIO_PV_ID", rows(books, b -> b.pvs), VarIntradayLake.PV_COLUMNS, "SCENARIO_PV");
        VarLakeFixture.table(root, work, "scenario-set", "SCENARIO_SET_ID", rows(books, b -> b.sets), List.of(), null);
        VarLakeFixture.table(root, work, "fx-scenario", "FX_SCENARIO_ID", rows(books, b -> b.fx), List.of("CURRENCY", "RATE", "SCENARIO_SET_ID"), null);
        VarLakeFixture.table(root, work, "fx-spot", "PAIR", rows(books, b -> b.spot), List.of("MID"), null);
        VarLakeFixture.table(root, work, "var-limit", "LIMIT_ID", rows(books, b -> b.limits), List.of("HIERARCHY", "NODE_ID", "LIMIT_VAR"), null);
    }

    private static List<Map<String, Object>> rows(List<Book> books, java.util.function.Function<Book, List<Map<String, Object>>> of) {
        return books.stream().flatMap(b -> of.apply(b).stream()).toList();
    }

    private VarRuleBooks() {}
}
