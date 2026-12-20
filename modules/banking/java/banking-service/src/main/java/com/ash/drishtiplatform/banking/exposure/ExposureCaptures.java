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
package com.ash.drishtiplatform.banking.exposure;

import com.ash.drishtiplatform.api.error.DrishtiException;
import com.ash.drishtiplatform.api.error.ErrorCode;
import com.ash.drishtiplatform.api.kernel.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Captured exposure (EXPOSURE_GUIDE.md section 19.2): a scope's answer computed now and kept, immutable: its figures, its profile, its netting sets'
 * figures, the trades it covered and how it was made (the run, the inputs' versions, the collateral model, the confidence). Never the
 * trade paths. Listed per scope, reopened, compared (two captures, or a capture and now) and exported as CSV (the {@code # field:
 * value} lines, then the profile).
 */
final class ExposureCaptures {

    private static final List<String> FIGURES = List.of("ce", "epe", "eepe", "peakEe", "peakPfe", "peakPfeDate", "peakPfe99", "eadImm");
    private final ExposureService svc;
    private final ExposureViews views;

    ExposureCaptures(ExposureService svc, ExposureViews views) {
        this.svc = svc;
        this.views = views;
    }

    /** Where a capture's figures come from: in-tree ({@code null}), or the engine path's over the host's answer (R2, decision 6.6 (6)). */
    interface Figures {
        Map<String, Object> over(Principal p, String scope, LocalDate date, ExposureService.Ask ask, Map<String, Object> head);
    }

    Map<String, Object> capture(Principal p, String scope, LocalDate date, ExposureService.Ask ask, String note) {
        return capture(p, scope, date, ask, note, null);
    }

    Map<String, Object> capture(Principal p, String scope, LocalDate date, ExposureService.Ask ask, String note, Figures figures) {
        Map<String, Object> inTree = views.scope(p, scope, date, ask);
        Map<String, Object> head = figures == null ? inTree : figures.over(p, scope, date, ask, inTree);
        ExposureService.Scoped s = svc.scoped(p, scope, date, ask);
        String failed = com.ash.drishtiplatform.banking.EngineNews.failed();
        if (failed != null) {
            throw ExposureLoader.inconsistent(s.date().date(), failed);
        }
        Map<String, Object> c = new LinkedHashMap<>();
        for (String f : List.of("scope", "canonical", "kind", "label", "businessDate", "runId", "paths", "confidence", "collateralModel")) {
            c.put(f, head.get(f));
        }
        c.put("capturedAt", Instant.now().toString());
        c.put("owner", p.user());
        c.put("sharedWith", List.of());
        c.put("note", note == null ? "" : note.length() > 1000 ? note.substring(0, 1000) : note);
        FIGURES.forEach(f -> c.put(f, head.get(f)));
        c.put("profile", head.get("profile"));
        c.put("byNettingSet", head.get("byNettingSet"));
        c.put("flags", head.get("flags"));
        List<String> members = new ArrayList<>();
        if (s.view().seesTrades(s.result().trades)) {
            s.result().trades.forEach(t -> members.add(s.date().book().trade(t).id()));
        }
        c.put("members", members);
        c.put("memberCount", s.result().trades.size());
        c.put("dataVersion", s.date().version());
        c.put("inputs", s.date().inputs());
        c.put("provenance", head.get("provenance"));
        c.put(LEVELS, new java.util.TreeMap<>(svc.access().levels(p)));
        if (head.get("figuresFrom") != null) {
            c.put("figuresFrom", head.get("figuresFrom"));
        }
        String id = svc.official().capture(p, c, s.date().date().toString());
        svc.audit(p, "ccr-capture", s, "capture=" + id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("capturedAt", c.get("capturedAt"));
        out.put("epe", c.get("epe"));
        out.put("peakPfe", c.get("peakPfe"));
        out.put("memberCount", c.get("memberCount"));
        return out;
    }

    Map<String, Object> get(Principal p, String id) {
        return svc.official().capture(p, id).filter(c -> covers(p, c)).map(c -> shown(p, c)).orElseThrow(() -> new DrishtiException(ErrorCode.ENTITY_NOT_FOUND, "no exposure capture " + id
                + " you may read"));
    }

    List<Map<String, Object>> list(Principal p, String scope) {
        String canonical = null;
        if (scope != null && !scope.isBlank()) {
            try {
                canonical = com.ash.drishtiplatform.banking.compute.var.ScopeExpr.parse(scope, svc.loader().words()).toString();
            } catch (IllegalArgumentException e) {
                throw new DrishtiException(ErrorCode.EXPOSURE_BAD_PARAMETER, e.getMessage());
            }
        }
        return svc.official().captures(p, canonical, c -> covers(p, c));
    }

    /** The access levels a capture was made under (none: its maker saw everything); a capture of an earlier release has no such field. */
    private static final String LEVELS = "accessLevels";

    /** The date's reference as the reader sees it and their levels, or null when the date's reference cannot be read any more. */
    private ExposureDate reference(Principal p, Map<String, Object> c) {
        try {
            return svc.access().seen(p, svc.loader().reference(LocalDate.parse(String.valueOf(c.get("businessDate")))).date());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** True when the reader sees now all that the levels a capture was made under let its maker see. */
    private boolean sameOrWider(Principal p, Map<String, Object> c) {
        return c.get(LEVELS) instanceof Map<?, ?> made && !made.isEmpty() && svc.access().stillSees(p, made);
    }

    /**
     * True when a capture's figures are of nothing its reader may not see now: a reader without levels, or one who sees all its maker saw. One made
     * by someone who saw everything is not shown to a reader with levels. One of an earlier release does not say under which levels it was
     * made, and the netting sets it lists are those its maker was shown, which can be fewer than its figures cover: only one of a netting set in
     * the reader's view is shown, or one of a counterparty whose every netting set is.
     */
    private boolean covers(Principal p, Map<String, Object> c) {
        if (!svc.access().limited(p)) {
            return true;
        }
        if (c.get(LEVELS) instanceof Map<?, ?>) {
            return sameOrWider(p, c);
        }
        if (c.get("provenance") instanceof Map<?, ?> pv && String.valueOf(pv.get("view")).startsWith("every counterparty")) {
            return false;
        }
        ExposureDate d = reference(p, c);
        if (d == null) {
            return false;
        }
        for (Object o : c.get("byNettingSet") instanceof List<?> l ? l : List.of()) {
            if (!(o instanceof Map<?, ?> r) || !d.known().containsKey(String.valueOf(r.get("nettingSet")))) {
                return false;
            }
        }
        String named = String.valueOf(c.get("canonical"));
        return switch (String.valueOf(c.get("kind"))) {
            case "netting-set" -> d.known().containsKey(named.replaceFirst("^NSET:", "")) || d.known().containsKey(named.replaceFirst("^NSET:", "NS-"));
            case "counterparty" -> seesEverySet(p, c, named.replaceFirst("^CPTY:", ""));
            default -> false;
        };
    }

    /** True when every netting set the capture's date holds for the counterparty is in the reader's view, at least as figures. */
    private boolean seesEverySet(Principal p, Map<String, Object> c, String counterparty) {
        ExposureDate whole = svc.loader().reference(LocalDate.parse(String.valueOf(c.get("businessDate")))).date();
        Map<String, Integer> levels = svc.access().setLevels(p, whole);
        List<String> sets = whole.known().entrySet().stream()
                .filter(k -> counterparty.equals(k.getValue().counterparty()) || ("CP-" + counterparty).equals(k.getValue().counterparty())).map(Map.Entry::getKey).toList();
        return !sets.isEmpty() && sets.stream().allMatch(s -> levels.getOrDefault(s, ExposureAccess.NONE) > ExposureAccess.NONE);
    }

    /** A capture as its reader is shown it: the netting sets, trades, group members and intake lines they see; the figures as captured. */
    private Map<String, Object> shown(Principal p, Map<String, Object> c) {
        Map<String, Object> out = new LinkedHashMap<>(c);
        out.remove(LEVELS);                                             // the maker's coverage is not the reader's to know
        if (!svc.access().limited(p)) {
            return out;
        }
        ExposureDate d = reference(p, c);
        Map<String, Integer> levels = d == null ? Map.of() : svc.access().setLevels(p, d);
        java.util.function.Predicate<String> details = s -> levels.getOrDefault(s, ExposureAccess.NONE) == ExposureAccess.TRADES;
        out.put("byNettingSet", (c.get("byNettingSet") instanceof List<?> l ? l : List.of()).stream()
                .filter(r -> r instanceof Map<?, ?> m && details.test(String.valueOf(m.get("nettingSet")))).toList());
        List<?> members = c.get("members") instanceof List<?> l && (sameOrWider(p, c) || !svc.access().figuresOnly(p)) ? l : List.of();
        out.put("members", members);
        if (c.get("provenance") instanceof Map<?, ?> pv) {
            Map<String, Object> m = new LinkedHashMap<>();
            pv.forEach((k, v) -> m.put(String.valueOf(k), v));
            if (m.get("intake") instanceof Map<?, ?> in) {
                Map<String, Object> i = new LinkedHashMap<>();
                in.forEach((k, v) -> i.put(String.valueOf(k), v));
                Set<String> mine = new HashSet<>();
                members.forEach(t -> mine.add(String.valueOf(t)));
                m.put("intake", ExposureIntake.lines(i, mine::contains, details));
            }
            if (m.get("resolved") instanceof List<?> notes) {
                Set<String> cps = new HashSet<>();
                if (d != null) {
                    d.known().values().forEach(k -> cps.add(k.counterparty()));
                }
                m.put("resolved", notes.stream().map(String::valueOf).map(n -> note(n, cps)).toList());
            }
            if (m.get("warnings") instanceof List<?> w) {
                m.put("warnings", w.stream().map(x -> ExposureAccess.warning(String.valueOf(x))).toList());
            }
            out.put("provenance", m);
        }
        return out;
    }

    /** A resolver's note with the group members the reader sees ("group GRP-1: CP-A, CP-B"); any other note as it is. */
    private static String note(String n, Set<String> counterparties) {
        int at = n.indexOf(": ");
        return !n.startsWith("group ") || at < 0 ? n : n.substring(0, at + 2) + String.join(", ", java.util.Arrays.stream(n.substring(at + 2).split(", "))
                .filter(counterparties::contains).toList());
    }

    /** Two captures side by side, or a capture and now ({@code b = now}): the figures, the profile and the members added and removed. */
    @SuppressWarnings("unchecked")
    Map<String, Object> compare(Principal p, String a, String b) {
        return compare(p, a, b, null);
    }

    /** The same, "now" from the figures given (the engine path's over the host's answer, R2), else in-tree. */
    @SuppressWarnings("unchecked")
    Map<String, Object> compare(Principal p, String a, String b, Figures figures) {
        Map<String, Object> ca = get(p, a);
        Map<String, Object> cb;
        if (b == null || b.isBlank() || b.equalsIgnoreCase("now")) {
            String scope = String.valueOf(ca.get("scope"));
            ExposureService.Ask ask = ExposureService.Ask.of(svc.props(), String.valueOf(ca.get("confidence")), String.valueOf(ca.get("collateralModel")),
                    null, null);
            Map<String, Object> now = views.scope(p, scope, null, ask);
            cb = new LinkedHashMap<>(figures == null ? now : figures.over(p, scope, null, ask, now));
            cb.put("id", "now");
            cb.put("capturedAt", Instant.now().toString());
            ExposureService.Scoped s = svc.scoped(p, scope, null, ask);
            List<String> members = new ArrayList<>();
            if (s.view().seesTrades(s.result().trades)) {
                s.result().trades.forEach(t -> members.add(s.date().book().trade(t).id()));
            }
            cb.put("members", members);
        } else {
            cb = get(p, b);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("a", summary(ca));
        out.put("b", summary(cb));
        Map<String, Object> change = new LinkedHashMap<>();
        for (String f : List.of("ce", "epe", "eepe", "peakEe", "peakPfe", "eadImm")) {
            change.put(f, num(cb.get(f)) - num(ca.get(f)));
        }
        out.put("change", change);
        Set<String> ma = new HashSet<>(ca.get("members") instanceof List<?> l ? (List<String>) l : List.of());
        Set<String> mb = new HashSet<>(cb.get("members") instanceof List<?> l ? (List<String>) l : List.of());
        out.put("membersAdded", mb.stream().filter(x -> !ma.contains(x)).sorted().limit(200).toList());
        out.put("membersRemoved", ma.stream().filter(x -> !mb.contains(x)).sorted().limit(200).toList());
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Object o : ca.get("profile") instanceof List<?> l ? l : List.of()) {
            Map<String, Object> r = (Map<String, Object>) o;
            rows.computeIfAbsent(String.valueOf(r.get("tenor")), k -> new LinkedHashMap<>(Map.of("tenor", k))).put("a", r.get("pfe"));
        }
        for (Object o : cb.get("profile") instanceof List<?> l ? l : List.of()) {
            Map<String, Object> r = (Map<String, Object>) o;
            rows.computeIfAbsent(String.valueOf(r.get("tenor")), k -> new LinkedHashMap<>(Map.of("tenor", k))).put("b", r.get("pfe"));
        }
        List<Map<String, Object>> prof = new ArrayList<>(rows.values());
        prof.forEach(m -> m.put("change", num(m.get("b")) - num(m.get("a"))));
        out.put("pfeProfile", prof);
        return out;
    }

    private static Map<String, Object> summary(Map<String, Object> c) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String f : List.of("id", "scope", "label", "businessDate", "runId", "capturedAt", "owner", "note", "confidence", "collateralModel", "ce",
                "epe", "eepe", "peakEe", "peakPfe", "peakPfeDate", "memberCount", "dataVersion")) {
            if (c.containsKey(f)) {
                m.put(f, c.get(f));
            }
        }
        return m;
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }

    /** A capture as CSV: its fields as {@code # field: value} lines, then its profile (EXPOSURE_GUIDE.md section 19.3). */
    @SuppressWarnings("unchecked")
    /** A capture's profile as JSON Lines: one grid date a line, keyed as the CSV's header (the capture itself is GET /captures/{id}). */
    String jsonl(Principal p, String id) {
        Map<String, Object> c = get(p, id);
        return profileJsonl(c.get("profile") instanceof List<?> l ? l : List.of());
    }

    /** The profile's CSV columns and the fields of a profile row they are read from: a JSON Lines download uses the CSV's names. */
    static final List<String[]> PROFILE_COLUMNS = List.of(new String[] {"tenor", "tenor"}, new String[] {"date", "date"}, new String[] {"t", "t"},
            new String[] {"ee", "ee"}, new String[] {"ene", "ene"}, new String[] {"eee", "eee"}, new String[] {"pfe", "pfe"}, new String[] {"pfe_99", "pfe99"},
            new String[] {"ee_uncoll", "eeUncoll"});

    /** Profile rows as JSON Lines: one grid date a line, keyed as the CSV's header. */
    static String profileJsonl(List<?> rows) {
        StringBuilder sb = new StringBuilder();
        for (Object o : rows) {
            Map<?, ?> r = (Map<?, ?>) o;
            Map<String, Object> line = new java.util.LinkedHashMap<>();
            PROFILE_COLUMNS.forEach(c -> line.put(c[0], r.get(c[1])));
            sb.append(com.ash.drishtiplatform.framework.server.dist.JsonlWriter.line(line));
        }
        return sb.toString();
    }

    String csv(Principal p, String id) {
        Map<String, Object> c = get(p, id);
        StringBuilder sb = new StringBuilder();
        for (String f : List.of("id", "scope", "label", "businessDate", "runId", "capturedAt", "owner", "note", "confidence", "collateralModel", "ce",
                "epe", "eepe", "peakPfe", "peakPfeDate", "eadImm", "dataVersion")) {
            sb.append("# ").append(f).append(": ").append(String.valueOf(c.get(f)).replace('\n', ' ')).append('\n');
        }
        sb.append("tenor,date,t,ee,ene,eee,pfe,pfe_99,ee_uncoll\n");
        for (Object o : c.get("profile") instanceof List<?> l ? l : List.of()) {
            Map<String, Object> r = (Map<String, Object>) o;
            sb.append(r.get("tenor")).append(',').append(r.get("date")).append(',').append(r.get("t")).append(',').append(r.get("ee")).append(',')
                    .append(r.get("ene")).append(',').append(r.get("eee")).append(',').append(r.get("pfe")).append(',').append(r.get("pfe99")).append(',')
                    .append(r.get("eeUncoll")).append('\n');
        }
        return sb.toString();
    }
}
