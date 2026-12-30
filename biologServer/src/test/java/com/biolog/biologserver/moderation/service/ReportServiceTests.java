package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.moderation.domain.ContentReport;
import com.biolog.biologserver.moderation.domain.ContentReportTargetType;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.domain.ReportReason;
import com.biolog.biologserver.moderation.dto.CreateReportRequest;
import com.biolog.biologserver.moderation.dto.CreateReportResponse;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.user.domain.User;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportServiceTests {
    @Test
    void createsObservationSnapshotAndInitializesReportTimes() {
        Fixtures fixtures = new Fixtures();
        User reporter = user(1, "신고자");
        User target = user(2, "관찰자");
        UUID observationId = UUID.randomUUID();
        Observation observation = mock(Observation.class);
        when(observation.getId()).thenReturn(observationId);
        when(observation.getUser()).thenReturn(target);
        when(observation.getPhotos()).thenReturn(List.of());
        when(observation.getCapturedAt()).thenReturn(Instant.parse("2026-09-17T06:30:00Z"));
        when(observation.getSelectedKoreanName()).thenReturn("민들레");
        when(observation.getSelectedScientificNameWithoutAuthor())
                .thenReturn("Taraxacum officinale");
        when(fixtures.observations.findDetailById(observationId))
                .thenReturn(Optional.of(observation));
        when(fixtures.cases.findByTargetTypeAndTargetId(
                ModerationTargetType.OBSERVATION,
                observationId.toString()
        )).thenReturn(Optional.empty());
        when(fixtures.cases.save(any(ModerationCase.class)))
                .thenAnswer(invocation -> {
                    ModerationCase savedCase = invocation.getArgument(0);
                    assertThat(savedCase.getFirstReportedAt()).isNotNull();
                    assertThat(savedCase.getLastReportedAt()).isNotNull();
                    assertThat(savedCase.getSnapshotJson()).contains("2026-09-17T06:30:00Z");
                    return savedCase;
                });
        when(fixtures.reports.save(any(ContentReport.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CreateReportResponse response = fixtures.service.create(
                reporter,
                new CreateReportRequest(
                        ContentReportTargetType.OBSERVATION,
                        observationId.toString(),
                        ReportReason.INAPPROPRIATE_IMAGE,
                        null
                )
        );

        assertThat(response.reportId()).isNotNull();
        assertThat(response.caseId()).isNotNull();
    }

    private static User user(int id, String nickname) {
        User user = User.socialUser(nickname, "소개", nickname + "@example.com");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static final class Fixtures {
        private final ModerationCaseRepository cases = mock(ModerationCaseRepository.class);
        private final ContentReportRepository reports = mock(ContentReportRepository.class);
        private final ObservationRepository observations = mock(ObservationRepository.class);
        private final CommunityIdentificationOpinionRepository opinions =
                mock(CommunityIdentificationOpinionRepository.class);
        private final ReportService service = new ReportService(
                cases,
                reports,
                observations,
                opinions,
                new ObjectMapper()
        );
    }
}
