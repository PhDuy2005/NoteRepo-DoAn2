package com.uit.se.doan2.edumate.course.domain.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@lombok.Getter
@Entity
@Table(name = "course")
public class Course {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;
    @Column(nullable = false, length = 160)
    private String name;
    @Column(length = 32)
    private String code;
    @Column(length = 120)
    private String instructor;
    @Column(nullable = false, length = 7)
    private String color;
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "archived_at")
    private Instant archivedAt;

    protected Course() { }

    public Course(long ownerId, String name, String code, String instructor, String color) {
        if (!validValues(ownerId, name, code, instructor, color)) {
            throw new IllegalArgumentException("Invalid course");
        }
        this.ownerId = ownerId;
        this.name = name;
        this.code = code;
        this.instructor = instructor;
        this.color = color;
    }

    public void update(String name, String code, String instructor, String color) {
        if (archivedAt != null || !validValues(ownerId, name, code, instructor, color)) {
            throw new IllegalArgumentException("Invalid course update");
        }
        this.name = name;
        this.code = code;
        this.instructor = instructor;
        this.color = color;
    }

    public void archive() {
        if (archivedAt != null) {
            throw new IllegalStateException("Course already archived");
        }
        archivedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static boolean validValues(long ownerId, String name, String code, String instructor, String color) {
        return ownerId > 0 && validName(name) && validOptional(code, 32) && validOptional(instructor, 120)
                && validColor(color);
    }

    private static boolean validName(String value) {
        return value != null && !value.isBlank() && value.length() <= 160;
    }

    private static boolean validOptional(String value, int maxLength) {
        return value == null || !value.isBlank() && value.length() <= maxLength;
    }

    private static boolean validColor(String value) {
        return value != null && value.matches("^#[0-9A-Fa-f]{6}$");
    }
}
