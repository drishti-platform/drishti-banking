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

import com.ash.drishtiplatform.api.kernel.services.EngineAnswer;
import com.ash.drishtiplatform.api.kernel.services.Engines;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** The server's engines, whose answers carry the host's note of a newer load while a test sets one. */
@TestConfiguration(proxyBeanMethods = false)
public class OlderLoadNote {

    public static final String PREPARING = "PREVIOUS_VERSION since 2026-12-20T06:14:05Z: a newer version of 2026-09-30 is being prepared; this answer is of the "
            + "version of 2026-12-20T05:50:11Z";
    public static final String FAILED = "NEWER_VERSION_FAILED since 2026-12-20T06:14:05Z: ENG-9000 the newer version of 2026-09-30 could not be opened; an "
            + "administrator sees the reason in Admin, Engines; this answer is of the version of 2026-12-20T05:50:11Z";

    private static volatile String note;
    private static volatile boolean oldStamps;

    /** {@link #with(String, Callable)} as the host gives it: the answer of the load before carries that load's stamps. */
    public static <T> T before(Callable<T> work) throws Exception {
        oldStamps = true;
        try {
            return with(PREPARING, work);
        } finally {
            oldStamps = false;
        }
    }

    /** Runs {@code work} while every engine answer carries {@code said}. */
    public static <T> T with(String said, Callable<T> work) throws Exception {
        note = said;
        try {
            return work.call();
        } finally {
            note = null;
        }
    }

    @Bean
    static BeanPostProcessor notedEngines() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                return bean instanceof Engines e ? over(Engines.class, e) : bean;
            }
        };
    }

    private static <T> T over(Class<T> type, T real) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            Object out;
            try {
                out = method.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            String said = note;
            if (said != null && out instanceof EngineAnswer a) {
                return over(EngineAnswer.class, a);
            }
            if (said != null && real instanceof EngineAnswer && method.getName().equals("notes")) {
                List<String> notes = new ArrayList<>(((EngineAnswer) real).notes());
                notes.add(said);
                return notes;
            }
            if (said != null && oldStamps && real instanceof EngineAnswer && method.getName().equals("inputStamps")) {
                Map<String, String> old = new LinkedHashMap<>();
                ((EngineAnswer) real).inputStamps().forEach((k, v) -> old.put(k, v.replaceAll("=[0-9a-f]{16}", "=0123456789abcdef")));
                return old;
            }
            return out;
        }));
    }
}
