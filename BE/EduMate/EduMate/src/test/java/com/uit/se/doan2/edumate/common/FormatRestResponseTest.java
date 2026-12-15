package com.uit.se.doan2.edumate.common;

import java.util.Map;

import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.uit.se.doan2.edumate.common.dto.RestResponse;
import com.uit.se.doan2.edumate.common.filter.RequestIdFilter;
import com.uit.se.doan2.edumate.common.web.FormatRestResponse;

class FormatRestResponseTest {
    private static final String GET = "GET";
    private static final String TASKS_PATH = "/api/v1/tasks";
    private final FormatRestResponse advice = new FormatRestResponse();

    @Test
    void wrapsApiJsonSuccess() {
        try (var exchange = exchange(GET, TASKS_PATH, 201, MediaType.APPLICATION_JSON)) {
        exchange.response().getHeaders().set("X-Input-Version", "7");
        exchange.response().getHeaders().setCacheControl("no-store");

        Object result = write(Map.of("id", 42), exchange);

        org.assertj.core.api.Assertions.assertThat(result).isInstanceOf(RestResponse.class);
        var envelope = (RestResponse<?>) result;
        org.assertj.core.api.Assertions.assertThat(envelope.statusCode()).isEqualTo(201);
        org.assertj.core.api.Assertions.assertThat(envelope.error()).isNull();
        org.assertj.core.api.Assertions.assertThat(envelope.data()).isEqualTo(Map.of("id", 42));
        org.assertj.core.api.Assertions.assertThat(exchange.response().getHeaders().getFirst("X-Input-Version"))
                .isEqualTo("7");
        org.assertj.core.api.Assertions.assertThat(exchange.response().getHeaders().getCacheControl())
                .isEqualTo("no-store");
        org.assertj.core.api.Assertions.assertThat(exchange.servletResponse().getStatus()).isEqualTo(201);
        }
    }

    @Test
    void wrapsJsonSuffixMediaType() {
        try (var exchange = exchange(GET, TASKS_PATH, 200, MediaType.parseMediaType("application/problem+json"))) {
        org.assertj.core.api.Assertions.assertThat(write(Map.of("id", 1), exchange)).isInstanceOf(RestResponse.class);
        }
    }

    @Test
    void skipsOutsideApiAndAlreadyWrappedBodies() {
        try (var outside = exchange(GET, "/actuator/health", 200, MediaType.APPLICATION_JSON)) {
        var existing = RestResponse.success(200, "ok", Map.of("id", 1));
        var outsideBody = write(Map.of("status", "UP"), outside);
        org.assertj.core.api.Assertions.assertThat(outsideBody).isEqualTo(Map.of("status", "UP"));

        try (var api = exchange(GET, TASKS_PATH, 200, MediaType.APPLICATION_JSON)) {
        org.assertj.core.api.Assertions.assertThat(write(existing, api)).isSameAs(existing);
        }
        }
    }

    @Test
    void skipsHeadNoContentAndPartialResponses() {
        for (int status : new int[] { 204, 205, 206, 304 }) {
            try (var exchange = exchange(GET, TASKS_PATH, status, MediaType.APPLICATION_JSON)) {
            Object body = Map.of("id", 1);
            org.assertj.core.api.Assertions.assertThat(write(body, exchange)).isSameAs(body);
            }
        }
        try (var head = exchange("HEAD", TASKS_PATH, 200, MediaType.APPLICATION_JSON)) {
        Object body = Map.of("id", 1);
        org.assertj.core.api.Assertions.assertThat(write(body, head)).isSameAs(body);
        }
    }

    @Test
    void skipsAttachmentsAndNonJson() {
        try (var attachment = exchange(GET, TASKS_PATH, 200, MediaType.APPLICATION_JSON)) {
        var disposition = ContentDisposition.attachment().filename("a.json").build();
        attachment.response().getHeaders().setContentDisposition(disposition);
        Object body = Map.of("id", 1);
        org.assertj.core.api.Assertions.assertThat(write(body, attachment)).isSameAs(body);

        try (var text = exchange(GET, TASKS_PATH, 200, MediaType.TEXT_PLAIN)) {
        org.assertj.core.api.Assertions.assertThat(write(body, text)).isSameAs(body);
        }
        }
    }

    @Test
    void wrapsApiErrorDispatchWithSanitizedStatusMatchedEnvelope() {
        try (var exchange = exchange(GET, "/error", 404, MediaType.APPLICATION_JSON)) {
        exchange.servletRequest().setDispatcherType(DispatcherType.ERROR);
        exchange.servletRequest().setAttribute(RequestIdFilter.ORIGINAL_REQUEST_URI, "/api/v1/missing");
        exchange.servletRequest().setAttribute(RequestIdFilter.REQUEST_ID, "req-1");

        Object result = write(Map.of("status", 404, "message", "secret exception text"), exchange);

        org.assertj.core.api.Assertions.assertThat(result).isInstanceOf(RestResponse.class);
        var envelope = (RestResponse<?>) result;
        org.assertj.core.api.Assertions.assertThat(envelope.statusCode()).isEqualTo(404);
        org.assertj.core.api.Assertions.assertThat(envelope.message()).isEqualTo("Resource not found");
        org.assertj.core.api.Assertions.assertThat(envelope.error().code()).isEqualTo("RESOURCE_NOT_FOUND");
        org.assertj.core.api.Assertions.assertThat(envelope.error().requestId()).isEqualTo("req-1");
        org.assertj.core.api.Assertions.assertThat(envelope.data()).isNull();
        }
    }

    @Test
    void leavesNonApiErrorDispatchUntouched() {
        try (var exchange = exchange(GET, "/error", 404, MediaType.APPLICATION_JSON)) {
        exchange.servletRequest().setDispatcherType(DispatcherType.ERROR);
        exchange.servletRequest().setAttribute(RequestIdFilter.ORIGINAL_REQUEST_URI, "/private/missing");
        Object body = Map.of("status", 404, "message", "not found");
        org.assertj.core.api.Assertions.assertThat(write(body, exchange)).isSameAs(body);
        }
    }

    private Object write(Object body, Exchange exchange) {
        return advice.beforeBodyWrite(body, null, exchange.response().getHeaders().getContentType(),
                JacksonJsonHttpMessageConverter.class, exchange.request(), exchange.response());
    }

    private Exchange exchange(String method, String path, int status, MediaType contentType) {
        var servletRequest = new MockHttpServletRequest(method, path);
        var request = new ServletServerHttpRequest(servletRequest);
        var servletResponse = new MockHttpServletResponse();
        servletResponse.setStatus(status);
        var response = new ServletServerHttpResponse(servletResponse);
        response.getHeaders().setContentType(contentType);
        return new Exchange(servletRequest, request, servletResponse, response);
    }

    private record Exchange(MockHttpServletRequest servletRequest, ServletServerHttpRequest request,
            MockHttpServletResponse servletResponse, ServletServerHttpResponse response) implements AutoCloseable {
        @Override
        public void close() {
            response.close();
        }
    }

}


