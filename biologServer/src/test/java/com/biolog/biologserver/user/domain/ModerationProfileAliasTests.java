package com.biolog.biologserver.user.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ModerationProfileAliasTests {
    @Test
    void createsAnAliasInsideTheReservedNicknameNamespace() {
        String alias = ModerationProfileAlias.createCandidate();

        assertThat(alias).startsWith("관찰자").hasSize(13);
        assertThat(ModerationProfileAlias.isReserved(alias)).isTrue();
    }

    @Test
    void ordinaryNicknameIsNotReserved() {
        assertThat(ModerationProfileAlias.isReserved("관찰자민수")).isFalse();
        assertThat(ModerationProfileAlias.isReserved("풀친구")).isFalse();
    }
}
