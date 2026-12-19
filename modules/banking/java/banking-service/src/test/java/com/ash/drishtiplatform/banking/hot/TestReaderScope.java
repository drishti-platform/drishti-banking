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
package com.ash.drishtiplatform.banking.hot;

import com.ash.drishtiplatform.api.hot.HotScope;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

/**
 * Every test method of this module runs as one unit of work: one hot reader scope around its body (i12 H8-4), as a request has one. A
 * book a test reads straight from a service is its reader until the test ends. Set-up, start-up and every worker thread stay unscoped,
 * so {@code drishti.hot.strict-scopes} (on in every test JVM) still refuses a production read with no scope. Registered by the JUnit
 * service loader ({@code junit-platform.properties}); {@link Off} leaves a class or method without it (tests of the scopes themselves).
 */
public final class TestReaderScope implements InvocationInterceptor {

    /** No scope around this test class's or method's body: it opens its own, or asserts what an unscoped read does. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Inherited
    public @interface Off {}

    @Override
    public void interceptTestMethod(Invocation<Void> invocation, ReflectiveInvocationContext<Method> call, ExtensionContext context) throws Throwable {
        scoped(invocation, call, context);
    }

    @Override
    public void interceptTestTemplateMethod(Invocation<Void> invocation, ReflectiveInvocationContext<Method> call, ExtensionContext context)
            throws Throwable {
        scoped(invocation, call, context);
    }

    private static void scoped(Invocation<Void> invocation, ReflectiveInvocationContext<Method> call, ExtensionContext context) throws Throwable {
        if (!HotScope.strict()) {
            throw new AssertionError("drishti.hot.strict-scopes is off in this test JVM: this extension would hide every unscoped read "
                    + "(the framework parent pom of the SDK repository sets it; build against one that does)");
        }
        Method m = call.getExecutable();
        if (m.isAnnotationPresent(Off.class) || context.getRequiredTestClass().isAnnotationPresent(Off.class)) {
            invocation.proceed();
            return;
        }
        try (HotScope scope = HotScope.open("test " + context.getRequiredTestClass().getSimpleName() + "." + m.getName())) {
            invocation.proceed();
        }
    }
}
