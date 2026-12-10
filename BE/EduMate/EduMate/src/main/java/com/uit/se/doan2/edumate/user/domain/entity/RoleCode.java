package com.uit.se.doan2.edumate.user.domain.entity;

public enum RoleCode {
    USER, ADMIN;

    public String authority() {
        return "ROLE_" + name();
    }
}
