package com.uit.se.doan2.edumate.profile.domain.dto.request;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonCreator;

public final class UpdateProfileRequest extends ProfileInput {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public UpdateProfileRequest(Map<String, Object> fields) {
        super(fields);
    }
}
