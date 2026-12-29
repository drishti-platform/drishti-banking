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


import com.ash.drishtiplatform.api.kernel.security.Principal;
import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.EngineTable;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import com.ash.drishtiplatform.api.kernel.services.Kernel;
import com.ash.drishtiplatform.api.kernel.services.Person;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.mockito.Mockito;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * The SA-CCR module (sa_ccr_py, engine {@code sa-ccr}) as Banking's server tests stand it in: Banking does not depend on the module, so a test
 * server has no Python engine of it. Imported, every {@link Engines} bean of the context answers {@code sa-ccr}'s {@code saccr-proxy} by the
 * module's proxy rule ({@code saccr-proxy-standin.json}, whose figures the module's own test asserts are the module's) and passes every other
 * engine to the real host. {@link #installed(boolean)} takes the module away, for the refusal in words.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SaCcrStandIn {

    private static volatile boolean installed = true;
    /** Who asked the module, in order: a test reads and clears it. */
    static final List<Principal> ASKED = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final JsonNode RULE;

    static {
        try (var in = SaCcrStandIn.class.getResourceAsStream("/saccr-proxy-standin.json")) {
            RULE = new ObjectMapper().readTree(in);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether the module is installed and on (true by default). */
    public static void installed(boolean on) {
        installed = on;
    }

    /** The module's scale of one candidate, by the stand-in's rule. */
    static double scale(String assetClass, double notional, double delta, double life) {
        String a = assetClass == null ? "" : assetClass.trim().toLowerCase(Locale.ROOT);
        String cls = RULE.get("otherwise").asText();
        for (JsonNode k : RULE.get("keywords")) {
            if (a.contains(k.get(0).asText())) {
                cls = k.get(1).asText();
                break;
            }
        }
        double r = RULE.get("rate").asDouble();
        double n = Math.abs(notional);
        double d = cls.equals("IR") ? n * (1 - Math.exp(-r * life)) / r : n;
        return RULE.get("factors").get(cls).asDouble() * d * Math.abs(delta);
    }

    @Bean
    static BeanPostProcessor saCcrStandInEngines() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                return bean instanceof Engines e && !(bean instanceof Wrapped) ? new Wrapped(e) : bean;
            }
        };
    }

    /** The host with the module stood in. */
    static final class Wrapped implements Engines {
        private final Engines host;

        Wrapped(Engines host) {
            this.host = host;
        }

        @Override
        public boolean running(String engine) {
            return SaCcrProxy.ENGINE.equals(engine) ? installed : host.running(engine);
        }

        @Override
        public String preparing(String engine) {
            return host.preparing(engine);
        }

        @Override
        public int inputsChanged(String kind) {
            return host.inputsChanged(kind);
        }

        @Override
        public EngineAnswer ask(Person p, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
            return SaCcrProxy.ENGINE.equals(engine) ? answer(params) : host.ask(p, engine, outputs, params, snapshot);
        }

        @Override
        public EngineAnswer ask(Principal p, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
            return SaCcrProxy.ENGINE.equals(engine) ? answer(asked(p, params)) : host.ask(p, engine, outputs, params, snapshot);
        }

        @Override
        public EngineAnswer ask(Principal p, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot,
                Map<String, String> rowRules) {
            return SaCcrProxy.ENGINE.equals(engine) ? answer(asked(p, params)) : host.ask(p, engine, outputs, params, snapshot, rowRules);
        }

        @Override
        public EngineAnswer askAsServer(String module, String engine, List<String> outputs, Map<String, Object> params, Map<String, String> snapshot) {
            return host.askAsServer(module, engine, outputs, params, snapshot);
        }

        @Override
        public Grants grants(String engine, Principal p) {
            return host.grants(engine, p);
        }

        /** The host refuses an ask without a caller: so does the stand-in, and it keeps who asked. */
        private static Map<String, Object> asked(Principal p, Map<String, Object> params) {
            if (p == null) {
                throw new IllegalStateException("the engine " + SaCcrProxy.ENGINE + " is asked without a caller");
            }
            ASKED.add(p);
            return params;
        }

        private static EngineAnswer answer(Map<String, Object> params) {
            if (!installed) {
                throw new Kernel.Refused(404, "ENG-4040", "the engine " + SaCcrProxy.ENGINE + " is not installed");
            }
            List<Double> scales = new ArrayList<>();
            for (Object o : (List<?>) params.get("candidates")) {
                Map<?, ?> c = (Map<?, ?>) o;
                scales.add(scale(String.valueOf(c.get("asset-class")), ((Number) c.get("notional")).doubleValue(), ((Number) c.get("delta")).doubleValue(),
                        ((Number) c.get("life-years")).doubleValue()));
            }
            EngineTable t = Mockito.mock(EngineTable.class);
            Mockito.when(t.rows()).thenReturn(scales.size());
            Mockito.when(t.integer(Mockito.eq("ROW_NO"), Mockito.anyInt())).thenAnswer(i -> (long) (int) i.getArgument(1) + 1);
            Mockito.when(t.number(Mockito.eq("SCALE"), Mockito.anyInt())).thenAnswer(i -> scales.get((int) i.getArgument(1)));
            EngineAnswer a = Mockito.mock(EngineAnswer.class);
            Mockito.when(a.table(SaCcrProxy.OUTPUT)).thenReturn(t);
            return a;
        }
    }
}
