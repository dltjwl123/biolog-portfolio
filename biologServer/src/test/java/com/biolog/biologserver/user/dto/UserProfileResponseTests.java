package com.biolog.biologserver.user.dto;

import com.biolog.biologserver.user.domain.User;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class UserProfileResponseTests {
    @Test
    void exposesPublicProfileWithoutPrivateAccountFields() throws Exception {
        User user = User.emailUser(
                "private@example.com",
                "hashed-password",
                "active-user",
                "관찰자 소개"
        );
        ReflectionTestUtils.setField(user, "id", 17);
        ReflectionTestUtils.setField(user, "createdAt", LocalDateTime.of(2026, 8, 31, 12, 0));
        ReflectionTestUtils.setField(
                user,
                "profilePhotoPath",
                "development/profile_photos/17/profile.jpg"
        );
        UserProfileResponse response = UserProfileResponse.from(
                user,
                "https://bucket.test/profile.jpg?signature=test"
        );
        String serialized = new ObjectMapper().writeValueAsString(response);

        assertThat(response.nickname()).isEqualTo("active-user");
        assertThat(response.description()).isEqualTo("관찰자 소개");
        assertThat(response.profilePhotoUrl()).isEqualTo("https://bucket.test/profile.jpg?signature=test");
        assertThat(response.joinedAt()).isEqualTo("2026-08-31");
        assertThat(response.isActivityInvisible()).isFalse();
        assertThat(response.isDeleted()).isFalse();
        assertThat(serialized).contains("\"isActivityInvisible\":false");
        assertThat(serialized).contains("\"isDeleted\":false");
        assertThat(serialized).doesNotContain("email", "password");
    }
}
