package com.uit.se.doan2.edumate.common.web;

import jakarta.servlet.DispatcherType;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import com.uit.se.doan2.edumate.common.dto.RestResponse;
import com.uit.se.doan2.edumate.common.error.ApiError;
import com.uit.se.doan2.edumate.common.filter.RequestIdFilter;

@RestControllerAdvice
public class FormatRestResponse implements ResponseBodyAdvice<Object> {
    @Override
    public boolean supports(org.springframework.core.MethodParameter returnType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        return JacksonJsonHttpMessageConverter.class.isAssignableFrom(converterType);
    }

    @Override
    // Spring owns and commits this response; closing it here would truncate MVC serialization.
    @SuppressWarnings({ "PMD.CloseResource", "PMD.CyclomaticComplexity" })
    public @Nullable Object beforeBodyWrite(@Nullable Object body, org.springframework.core.MethodParameter returnType,
            MediaType contentType, Class<? extends HttpMessageConverter<?>> converterType,
            ServerHttpRequest request, ServerHttpResponse response) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)
                || !(response instanceof ServletServerHttpResponse servletResponse)) {
            return body;
        }
        var httpRequest = servletRequest.getServletRequest();
        boolean errorDispatch = httpRequest.getDispatcherType() == DispatcherType.ERROR
                && "/error".equals(httpRequest.getRequestURI().substring(httpRequest.getContextPath().length()));
        Object originalUri = httpRequest.getAttribute(RequestIdFilter.ORIGINAL_REQUEST_URI);
        String path = errorDispatch && originalUri instanceof String uri
                ? uri.substring(httpRequest.getContextPath().length())
                : httpRequest.getRequestURI().substring(httpRequest.getContextPath().length());
        int status = servletResponse.getServletResponse().getStatus();
        if (errorDispatch) {
            if (!isApiPath(path) || !HttpStatusCode.valueOf(status).isError()
                    || HttpMethod.HEAD.equals(request.getMethod()) || status == 204 || status == 205 || status == 206
                    || status == 304 || !isJson(contentType)
                    || response.getHeaders().getContentDisposition().isAttachment()) {
                return body;
            }
            String[] error = describeStatus(status);
            ApiError apiError = new ApiError(error[0], error[1],
                    (String) httpRequest.getAttribute(RequestIdFilter.REQUEST_ID), java.util.Map.of());
            response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
            return RestResponse.failure(status, apiError);
        }
        if (!isApiPath(path)
                || !HttpStatusCode.valueOf(status).is2xxSuccessful() || status == 204 || status == 205 || status == 206
                || HttpMethod.HEAD.equals(request.getMethod()) || body == null || body instanceof RestResponse<?>
                || !isJson(contentType)
                || response.getHeaders().getContentDisposition().isAttachment()) {
            return body;
        }
        response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
        return RestResponse.success(status, "Thành công", body);
    }

    private boolean isJson(MediaType contentType) {
        return MediaType.APPLICATION_JSON.isCompatibleWith(contentType)
                || ("application".equalsIgnoreCase(contentType.getType())
                        && contentType.getSubtype().toLowerCase(java.util.Locale.ROOT).endsWith("+json"));
    }

    private boolean isApiPath(String path) {
        return path.equals("/api/v1") || path.startsWith("/api/v1/");
    }

    private String[] describeStatus(int status) {
        return switch (status) {
            case 400 -> new String[] {"VALIDATION_FAILED", "Request validation failed"};
            case 401 -> new String[] {"UNAUTHENTICATED", "Authentication required"};
            case 403 -> new String[] {"ACCESS_DENIED", "Access denied"};
            case 404 -> new String[] {"RESOURCE_NOT_FOUND", "Resource not found"};
            case 405 -> new String[] {"METHOD_NOT_ALLOWED", "Method not allowed"};
            default -> new String[] {"INTERNAL_ERROR", "Internal server error"};
        };
    }
}
