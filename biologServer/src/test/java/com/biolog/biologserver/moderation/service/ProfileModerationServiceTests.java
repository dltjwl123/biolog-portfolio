package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.moderation.domain.ModerationAction;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationActionRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileModerationServiceTests {
    @Test
    void confirmsNicknameByReplacingOnlyNicknameAndIsIdempotent() {
        Fixtures fixtures = new Fixtures();
        User target = user(2, "문제닉네임", "profiles/2.jpg");
        ModerationCase moderationCase = nicknameCase(target);
        fixtures.stubCase(moderationCase, target);
        when(fixtures.users.existsByNickname(anyString())).thenReturn(false);

        fixtures.service.confirm(moderationCase.getId(), UUID.randomUUID(), "first", "조치 확정");
        String replacementNickname = target.getNickname();
        fixtures.service.confirm(moderationCase.getId(), UUID.randomUUID(), "second", "중복 요청");

        assertThat(replacementNickname).startsWith("관찰자").hasSize(13);
        assertThat(target.getNickname()).isEqualTo(replacementNickname);
        assertThat(target.getDescription()).isEqualTo("소개");
        assertThat(target.getProfilePhotoPath()).isEqualTo("profiles/2.jpg");
        assertThat(moderationCase.getStatus()).isEqualTo(ModerationStatus.ACTIONED);
        verify(fixtures.actions, times(1)).save(any(ModerationAction.class));
    }

    @Test
    void retriesWhenReplacementNicknameIsAlreadyUsed() {
        Fixtures fixtures = new Fixtures();
        User target = user(2, "문제닉네임", null);
        ModerationCase moderationCase = nicknameCase(target);
        fixtures.stubCase(moderationCase, target);
        when(fixtures.users.existsByNickname(anyString())).thenReturn(true, false);

        fixtures.service.confirm(moderationCase.getId(), UUID.randomUUID(), "request", null);

        verify(fixtures.users, times(2)).existsByNickname(anyString());
        assertThat(target.getNickname()).startsWith("관찰자");
    }

    @Test
    void confirmsPhotoByClearingOnlyPhoto() {
        Fixtures fixtures = new Fixtures();
        User target = user(2, "정상닉네임", "profiles/problem.jpg");
        ModerationCase moderationCase = ModerationCase.create(
                ModerationTargetType.PROFILE_PHOTO,
                ProfileReportService.createTargetId(2, "profiles/problem.jpg"),
                "{\"userId\":2,\"profilePhotoObjectKey\":\"profiles/problem.jpg\"}"
        );
        fixtures.stubCase(moderationCase, target);

        fixtures.service.confirm(moderationCase.getId(), UUID.randomUUID(), "request", null);

        assertThat(target.getProfilePhotoPath()).isNull();
        assertThat(target.getNickname()).isEqualTo("정상닉네임");
        assertThat(target.getDescription()).isEqualTo("소개");
        assertThat(moderationCase.getStatus()).isEqualTo(ModerationStatus.ACTIONED);
    }

    @Test
    void rejectsConfirmationWhenReportedFieldHasChanged() {
        Fixtures fixtures = new Fixtures();
        User target = user(2, "변경된닉네임", null);
        ModerationCase moderationCase = ModerationCase.create(
                ModerationTargetType.PROFILE_NICKNAME,
                ProfileReportService.createTargetId(2, "신고당시닉네임"),
                "{\"userId\":2,\"nickname\":\"신고당시닉네임\"}"
        );
        fixtures.stubCase(moderationCase, target);

        assertThatThrownBy(() -> fixtures.service.confirm(
                moderationCase.getId(),
                UUID.randomUUID(),
                "request",
                null
        )).isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT)
        );
        assertThat(target.getNickname()).isEqualTo("변경된닉네임");
        assertThat(moderationCase.getStatus()).isEqualTo(ModerationStatus.OPEN);
    }

    private static ModerationCase nicknameCase(User target) {
        return ModerationCase.create(
                ModerationTargetType.PROFILE_NICKNAME,
                ProfileReportService.createTargetId(target.getId(), target.getNickname()),
                "{\"userId\":2,\"nickname\":\"문제닉네임\"}"
        );
    }

    private static User user(int id, String nickname, String profilePhotoPath) {
        User user = User.socialUser(nickname, "소개", nickname + "@example.com");
        user.updateProfile("소개", profilePhotoPath);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static final class Fixtures {
        private final ModerationCaseRepository cases = mock(ModerationCaseRepository.class);
        private final ContentReportRepository reports = mock(ContentReportRepository.class);
        private final ModerationActionRepository actions = mock(ModerationActionRepository.class);
        private final UserRepository users = mock(UserRepository.class);
        private final ModerationCaseResponseFactory responseFactory =
                new ModerationCaseResponseFactory(reports, actions, new ObjectMapper(),
                        mock(com.biolog.biologserver.storage.service.SavedImageUrlFactory.class), mock(com.biolog.biologserver.moderation.repository.ModerationTargetRepository.class));
        private final ProfileModerationService service = new ProfileModerationService(
                cases,
                actions,
                users,
                responseFactory
        );

        private void stubCase(ModerationCase moderationCase, User target) {
            when(cases.findById(moderationCase.getId())).thenReturn(Optional.of(moderationCase));
            when(users.findByIdAndDeletedAtIsNull(target.getId())).thenReturn(Optional.of(target));
            when(reports.findAllByModerationCaseIdOrderByCreatedAtAsc(moderationCase.getId()))
                    .thenReturn(List.of());
            when(actions.findAllByModerationCaseIdOrderByCreatedAtAsc(moderationCase.getId()))
                    .thenReturn(List.of());
        }
    }
}
