package com.uit.se.doan2.edumate.common;

import java.util.Map;

import jakarta.servlet.DispatcherType;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.uit.se.doan2.edumate.common.dto.RestResponse;
import com.uit.se.doan2.edumate.common.filter.RequestIdFilter;
import com.uit.se.doan2.edumate.common.web.FormatRestResponse;

class ErrorDispatchFallbackTest {
    private static final String GET = "GET";
    private static final String ERROR = "/error";
    private final FormatRestResponse advice = new FormatRestResponse();

    @org.junit.jupiter.api.Test
    void wrapsOnlyApiOriginErrorDispatchUsingSanitizedStatusMatchedError() {
        var servletRequest = new MockHttpServletRequest(GET, ERROR);
        servletRequest.setDispatcherType(DispatcherType.ERROR);
        servletRequest.setAttribute(RequestIdFilter.ORIGINAL_REQUEST_URI, "/api/v1/missing");
        servletRequest.setAttribute(RequestIdFilter.REQUEST_ID, "req-1");
        var servletResponse = new MockHttpServletResponse();
        servletResponse.setStatus(404);
        var request = new ServletServerHttpRequest(servletRequest);
        try (var response = new ServletServerHttpResponse(servletResponse)) {
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        Object result = advice.beforeBodyWrite(Map.of("status", 404, "message", "secret exception"), null,
                MediaType.APPLICATION_JSON, JacksonJsonHttpMessageConverter.class, request, response);

        if (!(result instanceof RestResponse<?> envelope)
                || envelope.statusCode() != 404
                || !"RESOURCE_NOT_FOUND".equals(envelope.error().code())
                || !"req-1".equals(envelope.error().requestId())
                || !"Resource not found".equals(envelope.message())
                || envelope.data() != null) {
            throw new AssertionError("API error dispatch was not safely enveloped");
        }
        }
    }

    @org.junit.jupiter.api.Test
    void leavesNonApiErrorDispatchUntouched() {
        var servletRequest = new MockHttpServletRequest(GET, ERROR);
        servletRequest.setDispatcherType(DispatcherType.ERROR);
        servletRequest.setAttribute(RequestIdFilter.ORIGINAL_REQUEST_URI, "/private/missing");
        var servletResponse = new MockHttpServletResponse();
        servletResponse.setStatus(404);
        var request = new ServletServerHttpRequest(servletRequest);
        try (var response = new ServletServerHttpResponse(servletResponse)) {
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        Object body = Map.of("status", 404, "message", "not found");

        Object result = advice.beforeBodyWrite(body, null, MediaType.APPLICATION_JSON,
                JacksonJsonHttpMessageConverter.class, request, response);

        org.junit.jupiter.api.Assertions.assertSame(body, result);
        }
    }
}
