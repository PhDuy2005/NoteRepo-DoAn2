package com.uit.se.doan2.edumate.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;

import com.uit.se.doan2.edumate.common.error.SecurityErrorWriter;

public class JsonCorsProcessor extends DefaultCorsProcessor {
    private final SecurityErrorWriter writer;

    public JsonCorsProcessor(SecurityErrorWriter writer) {
        this.writer = writer;
    }

    @Override
    public boolean processRequest(CorsConfiguration configuration, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        boolean accepted = super.processRequest(configuration, request, response);
        if (!accepted) {
            writer.write(request, response, HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied");
        }
        return accepted;
    }

    @Override
    protected void rejectRequest(ServerHttpResponse response) {
        // Defer the body to SecurityErrorWriter while preserving the standard CORS policy checks.
        response.setStatusCode(HttpStatus.FORBIDDEN);
    }
}
