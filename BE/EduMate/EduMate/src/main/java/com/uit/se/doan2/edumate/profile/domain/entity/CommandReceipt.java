package com.uit.se.doan2.edumate.profile.domain.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "command_receipt")
public class CommandReceipt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "owner_id", nullable = false)
    private Long ownerId;
    @Column(nullable = false, length = 64)
    private String operation;
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;
    @Column(name = "request_hash", nullable = false, columnDefinition = "char(64)")
    private String requestHash;
    @Column(name = "response_status", nullable = false)
    private short responseStatus;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_json", nullable = false, columnDefinition = "json")
    private String responseJson;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CommandReceipt() { }

    public CommandReceipt(long ownerId, String operation, String key, String hash, String responseJson) {
        this(ownerId, operation, key, hash, (short) 201, responseJson);
    }

    public CommandReceipt(long ownerId, String operation, String key, String hash, short status,
            String responseJson) {
        if (!validStatus(status) || ownerId <= 0 || !validText(operation, 64)
                || !validText(key, 128)
                || hash == null || !hash.matches("[0-9a-f]{64}") || !validText(responseJson, Integer.MAX_VALUE)) {
            throw new IllegalArgumentException("Invalid command receipt");
        }
        this.ownerId = ownerId;
        this.operation = operation;
        this.idempotencyKey = key;
        this.requestHash = hash;
        this.responseStatus = status;
        this.responseJson = responseJson;
    }

    private static boolean validStatus(short status) {
        return status == 200 || status == 201 || status == 204;
    }

    private static boolean validText(String text, int maxLength) {
        return text != null && !text.isBlank() && text.length() <= maxLength;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public String requestHash() {
        return requestHash;
    }

    public short responseStatus() {
        return responseStatus;
    }

    public String responseJson() {
        return responseJson;
    }
}
