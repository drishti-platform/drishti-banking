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

import com.ash.drishtiplatform.api.error.ErrorCode;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * An answer whose figures an engine computed on the load before the newest says so ({@link EngineNews}): in its {@code warnings}, and, for every
 * answer and file alike, in the header {@code X-Drishti-Warning}. A file is refused when the newest load could not be opened: what is saved keeps no header.
 */
@RestControllerAdvice(basePackages = "com.ash.drishtiplatform.banking")
class EngineNewsAdvice implements ResponseBodyAdvice<Object> {

    static final String HEADER = "X-Drishti-Warning";

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    /** A body that is saved, not read on a page: an attachment, or anything but JSON (CSV, JSON Lines, a workbook). */
    private static boolean file(MediaType type, ServerHttpResponse response) {
        return response.getHeaders().containsKey(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION)
                || type != null && !type.getSubtype().equals("json") && !type.getSubtype().endsWith("+json");
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType type, Class<? extends HttpMessageConverter<?>> converter,
            ServerHttpRequest request, ServerHttpResponse response) {
        List<String> news = EngineNews.now();
        if (news.isEmpty()) {
            return body;
        }
        if (file(type, response)) {                                     // a saved file loses the header
            EngineNews.nothingToKeep(returnType.getContainingClass().getPackageName().endsWith(".exposure") ? ErrorCode.EXPOSURE_INCONSISTENT_RUN
                    : ErrorCode.VAR_INCONSISTENT_DATE, null);
        }
        response.getHeaders().set(HEADER, String.join("; ", news).replaceAll("[^ -~]+", " "));
        if (!(body instanceof Map<?, ?> m)) {
            return body;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        LinkedHashSet<Object> warnings = new LinkedHashSet<>(out.get("warnings") instanceof java.util.Collection<?> c ? c : List.of());
        warnings.addAll(news);
        out.put("warnings", List.copyOf(warnings));
        return out;
    }
}
