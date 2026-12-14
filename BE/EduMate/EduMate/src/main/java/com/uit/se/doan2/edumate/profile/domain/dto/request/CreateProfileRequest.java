package com.uit.se.doan2.edumate.profile.domain.dto.request;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonCreator;

public final class CreateProfileRequest extends ProfileInput {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public CreateProfileRequest(Map<String, Object> fields) {
        super(fields);
    }
}
