package com.biolog.biologserver.user.domain;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserProfileDescriptionTests {
    @Test
    void acceptsFiveHundredUnicodeCodePointsIncludingSupplementaryCharacters() {
        String description = "한".repeat(250) + "🌿".repeat(250);

        assertThat(UserProfileDescription.normalize(description)).isEqualTo(description);
    }

    @Test
    void rejectsMoreThanFiveHundredUnicodeCodePoints() {
        String description = "🌿".repeat(501);

        assertThatThrownBy(() -> UserProfileDescription.normalize(description))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST)
                );
    }

    @Test
    void treatsMissingDescriptionAsEmpty() {
        assertThat(UserProfileDescription.normalize(null)).isEmpty();
    }
}
