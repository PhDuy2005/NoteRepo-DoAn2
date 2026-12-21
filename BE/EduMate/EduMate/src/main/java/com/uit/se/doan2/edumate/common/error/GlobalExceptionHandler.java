package com.uit.se.doan2.edumate.common.error;

import java.util.Map;
import java.util.TreeMap;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.uit.se.doan2.edumate.common.dto.RestResponse;
import com.uit.se.doan2.edumate.common.filter.RequestIdFilter;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String VALIDATION_CODE = "VALIDATION_FAILED";
    private static final String VALIDATION_MESSAGE = "Request validation failed";

    @ExceptionHandler(AppException.class)
    public ResponseEntity<Object> applicationError(AppException exception, HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (exception.getDetails() != null) {
            headers.setCacheControl("no-store");
            ApiError apiError = new ApiError(exception.getCode(), exception.getMessage(),
                    (String) request.getAttribute(RequestIdFilter.REQUEST_ID), exception.getFieldErrors(),
                    exception.getDetails());
            return new ResponseEntity<>(RestResponse.failure(exception.getStatus().value(), apiError), headers,
                    exception.getStatus());
        }
        return error(exception.getStatus(), exception.getCode(), exception.getMessage(), request,
                exception.getFieldErrors(), headers);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Object> authenticationError(HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required", request, Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> accessDenied(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied", request, Map.of());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> constraintError(HttpServletRequest request) {
        return error(HttpStatus.BAD_REQUEST, VALIDATION_CODE, VALIDATION_MESSAGE, request, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpectedError(Exception exception, HttpServletRequest request) {
        LOG.error("Unexpected failure requestId={} type={}",
                request.getAttribute(RequestIdFilter.REQUEST_ID), exception.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Internal server error", request, Map.of());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new TreeMap<>();
        exception.getBindingResult().getFieldErrors().stream()
                .sorted(java.util.Comparator.comparing(org.springframework.validation.FieldError::getField)
                        .thenComparing(item -> String.valueOf(item.getCode())))
                .forEach(item -> fields.putIfAbsent(item.getField(), "Invalid value"));
        return error(HttpStatus.BAD_REQUEST, VALIDATION_CODE, VALIDATION_MESSAGE,
                ((ServletWebRequest) request).getRequest(), fields);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        HttpServletRequest servletRequest = ((ServletWebRequest) request).getRequest();
        String[] description = describeStatus(status.value());
        return error(status, description[0], description[1], servletRequest, Map.of(), headers);
    }

    private String[] describeStatus(int status) {
        return switch (status) {
            case 400 -> new String[] {VALIDATION_CODE, VALIDATION_MESSAGE};
            case 401 -> new String[] {"UNAUTHENTICATED", "Authentication required"};
            case 403 -> new String[] {"ACCESS_DENIED", "Access denied"};
            case 404 -> new String[] {"RESOURCE_NOT_FOUND", "Resource not found"};
            case 405 -> new String[] {"METHOD_NOT_ALLOWED", "Method not allowed"};
            case 415 -> new String[] {"UNSUPPORTED_MEDIA_TYPE", "Unsupported media type"};
            default -> new String[] {"INTERNAL_ERROR", "Internal server error"};
        };
    }

    private ResponseEntity<Object> error(HttpStatusCode status, String code, String message,
            HttpServletRequest request, Map<String, String> fields) {
        return error(status, code, message, request, fields, HttpHeaders.EMPTY);
    }

    private ResponseEntity<Object> error(HttpStatusCode status, String code, String message,
            HttpServletRequest request, Map<String, String> fields, HttpHeaders originalHeaders) {
        HttpHeaders headers = new HttpHeaders();
        headers.addAll(originalHeaders);
        headers.setCacheControl("no-store");
        if (status.value() == 429 && "PLANNING_QUEUE_FULL".equals(code)) {
            headers.set(HttpHeaders.RETRY_AFTER, "5");
        }
        if (status.value() == HttpStatus.UNAUTHORIZED.value()) {
            headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        ApiError apiError = new ApiError(code, message,
                (String) request.getAttribute(RequestIdFilter.REQUEST_ID), fields);
        RestResponse<Void> body = RestResponse.failure(status.value(), apiError);
        return new ResponseEntity<>(body, headers, status);
    }
}
