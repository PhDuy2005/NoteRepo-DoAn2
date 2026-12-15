package com.uit.se.doan2.edumate.common;

import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.common.dto.RestResponse;
import com.uit.se.doan2.edumate.common.error.ApiError;



class RestResponseTest {
    private static final String ERROR_FIELD = "error";
    private static final String SUCCESS_MESSAGE = "Thành công";
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void serializesAllSuccessFieldsIncludingNullError() throws Exception {
        var response = RestResponse.success(201, SUCCESS_MESSAGE, Map.of("id", 42));
        var json = mapper.readTree(mapper.writeValueAsString(response));
        Assertions.assertThat(json.path("statusCode").asInt()).isEqualTo(201);
        Assertions.assertThat(json.has(ERROR_FIELD)).isTrue();
        Assertions.assertThat(json.get(ERROR_FIELD).isNull()).isTrue();
        Assertions.assertThat(json.path("message").asString()).isEqualTo(SUCCESS_MESSAGE);
        Assertions.assertThat(json.path("data").path("id").asInt()).isEqualTo(42);
    }

    @Test
    void mapsApiErrorDetailsWithoutChangingErrorValues() throws Exception {
        ApiError original = new ApiError("STALE_INPUT", "Dữ liệu đã thay đổi", "req-123",
                Map.of("title", "Invalid value"), Map.of("expectedVersion", 4));
        var envelope = RestResponse.failure(409, original);
        var json = mapper.readTree(mapper.writeValueAsString(envelope));
        Assertions.assertThat(json.path("statusCode").asInt()).isEqualTo(409);
        Assertions.assertThat(json.path(ERROR_FIELD).path("code").asString()).isEqualTo("STALE_INPUT");
        Assertions.assertThat(json.path(ERROR_FIELD).path("requestId").asString())
                .isEqualTo("req-123");
        Assertions.assertThat(json.path(ERROR_FIELD).path("fieldErrors").path("title").asString())
                .isEqualTo("Invalid value");
        Assertions.assertThat(json.path(ERROR_FIELD).path("details").path("expectedVersion").asInt()).isEqualTo(4);
        Assertions.assertThat(json.path("data").isNull()).isTrue();
    }
}

