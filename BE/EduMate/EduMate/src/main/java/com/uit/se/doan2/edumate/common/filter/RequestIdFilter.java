package com.uit.se.doan2.edumate.common.filter;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID = "requestId";
    public static final String ORIGINAL_REQUEST_URI = RequestIdFilter.class.getName() + ".originalRequestUri";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        request.setAttribute(REQUEST_ID, requestId);
        if (request.getAttribute(ORIGINAL_REQUEST_URI) == null) {
            request.setAttribute(ORIGINAL_REQUEST_URI, request.getRequestURI());
        }
        response.setHeader("X-Request-Id", requestId);
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/v1/auth")) {
            response.setHeader("Cache-Control", "no-store");
        }
        MDC.put(REQUEST_ID, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(REQUEST_ID);
        }
    }
}
