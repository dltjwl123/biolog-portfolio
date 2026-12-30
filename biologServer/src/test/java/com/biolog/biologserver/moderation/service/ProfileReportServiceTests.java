package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.moderation.domain.ContentReport;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.domain.ProfileReportField;
import com.biolog.biologserver.moderation.domain.ReportReason;
import com.biolog.biologserver.moderation.dto.CreateProfileReportRequest;
import com.biolog.biologserver.moderation.dto.CreateReportResponse;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileReportServiceTests {
    @Test
    void createsNicknameCaseWithoutProfileDescription() {
        Fixtures fixtures = new Fixtures();
        User reporter = user(1, "신고자", null);
        User target = user(2, "문제닉네임", "profiles/2.jpg");
        AtomicReference<ModerationCase> savedCase = new AtomicReference<>();
        when(fixtures.users.findByIdAndDeletedAtIsNull(2)).thenReturn(Optional.of(target));
        when(fixtures.cases.findByTargetTypeAndTargetId(
                ModerationTargetType.PROFILE_NICKNAME,
                ProfileReportService.createTargetId(2, "문제닉네임")
        )).thenReturn(Optional.empty());
        when(fixtures.cases.save(any(ModerationCase.class))).thenAnswer(invocation -> {
            ModerationCase value = invocation.getArgument(0);
            savedCase.set(value);
            return value;
        });
        when(fixtures.reports.save(any(ContentReport.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CreateReportResponse response = fixtures.service.create(
                reporter,
                new CreateProfileReportRequest(
                        2,
                        ProfileReportField.NICKNAME,
                        ReportReason.ABUSE_OR_HATE,
                        "닉네임에 대한 설명"
                )
        );

        assertThat(response.reportId()).isNotNull();
        assertThat(savedCase.get().getSnapshotJson())
                .contains("문제닉네임")
                .doesNotContain("소개");
        verify(fixtures.reports).save(any(ContentReport.class));
    }

    @Test
    void rejectsPhotoReportWhenProfileHasNoPhoto() {
        Fixtures fixtures = new Fixtures();
        User reporter = user(1, "신고자", null);
        User target = user(2, "대상자", null);
        when(fixtures.users.findByIdAndDeletedAtIsNull(2)).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> fixtures.service.create(
                reporter,
                new CreateProfileReportRequest(
                        2,
                        ProfileReportField.PHOTO,
                        ReportReason.INAPPROPRIATE_IMAGE,
                        null
                )
        )).isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND)
        );
    }

    @Test
    void usesDifferentCaseKeysAfterNicknameChanges() {
        String firstTargetId = ProfileReportService.createTargetId(2, "첫닉네임");
        String secondTargetId = ProfileReportService.createTargetId(2, "둘째닉네임");

        assertThat(firstTargetId).isNotEqualTo(secondTargetId);
        assertThat(firstTargetId).hasSizeLessThanOrEqualTo(64);
        assertThat(secondTargetId).hasSizeLessThanOrEqualTo(64);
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
        private final UserRepository users = mock(UserRepository.class);
        private final ProfileReportService service = new ProfileReportService(
                cases,
                reports,
                users,
                new ObjectMapper()
        );
    }
}
