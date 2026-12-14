package com.uit.se.doan2.edumate.profile.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;

class ProfileDomainTest {
    private ProfileValues valid(String name, int target, int daily) {
        return new ProfileValues(name, null, null, null, "Asia/Ho_Chi_Minh", target, daily, "ANY");
    }

    @Test
    void valuesRejectInvalidNamesAndNumbersBeforeNarrowing() {
        assertThrows(IllegalArgumentException.class, () -> valid(" ", 60, 240));
        assertThrows(IllegalArgumentException.class, () -> valid("Student", 65596, 240));
        assertThrows(IllegalArgumentException.class, () -> valid("Student", 60, 65596));
        assertThrows(IllegalArgumentException.class, () -> new ProfileValues("Student", null, null, null,
                "Asia/Ho_Chi_Minh", 60, 240, null));
    }

    @Test
    void updateChangesValuesAndIncrementsVersionAndRejectsNullWithoutMutation() {
        StudentProfile profile = new StudentProfile(1, valid("First", 60, 240));
        profile.update(valid("Second", 90, 300));
        assertEquals("Second", profile.getFullName());
        assertEquals(1, profile.getInputVersion());
        assertThrows(NullPointerException.class, () -> profile.update(null));
        assertEquals("Second", profile.getFullName());
        assertEquals(1, profile.getInputVersion());
        assertThrows(IllegalArgumentException.class, () -> new StudentProfile(0, valid("First", 60, 240)));
    }

    @Test
    void receiptRejectsInvalidIdentityAndHash() {
        assertThrows(IllegalArgumentException.class,
                () -> new CommandReceipt(0, "CREATE", "key", "a".repeat(64), "{}"));
        assertThrows(IllegalArgumentException.class, () -> new CommandReceipt(1, "CREATE", "key", "bad", "{}"));
    }
    @Test
    void sleepBoundsAndPatchMergeAreValidated() {
        var defaults = new com.uit.se.doan2.edumate.profile.domain.dto.request.CreateProfileRequest(
                java.util.Map.of("fullName", "Student")).values(null);
        assertEquals(1380, defaults.sleepStartMinute());
        assertEquals(420, defaults.wakeMinute());
        var exact = new com.uit.se.doan2.edumate.profile.domain.dto.request.UpdateProfileRequest(
                java.util.Map.of("sleepStartMinute", 1440, "wakeMinute", 360)).values(defaults);
        assertEquals(1440, exact.sleepStartMinute());
        assertEquals(360, exact.wakeMinute());
        assertThrows(RuntimeException.class, () -> new com.uit.se.doan2.edumate.profile.domain.dto.request
                .UpdateProfileRequest(java.util.Map.of("wakeMinute", 359)).values(exact));
        assertThrows(RuntimeException.class, () -> new com.uit.se.doan2.edumate.profile.domain.dto.request
                .UpdateProfileRequest(java.util.Map.of("sleepStartMinute", 1441)).values(defaults));
    }

    @Test
    void oldReceiptResponseRetainsOriginalShape() {
        var mapper = new tools.jackson.databind.ObjectMapper();
        String old = "{\"fullName\":\"Old\",\"studentCode\":null,\"major\":null,\"notes\":null,"
                + "\"timezone\":\"Asia/Ho_Chi_Minh\",\"targetSessionMinutes\":60,\"maxDailyMinutes\":240,"
                + "\"preferredPeriod\":\"ANY\",\"inputVersion\":0,\"createdAt\":null,\"updatedAt\":null}";
        var response = mapper.readValue(old,
                com.uit.se.doan2.edumate.profile.domain.dto.response.ProfileResponse.class);
        assertEquals(mapper.readTree(old), mapper.readTree(mapper.writeValueAsString(response)));
    }
}
