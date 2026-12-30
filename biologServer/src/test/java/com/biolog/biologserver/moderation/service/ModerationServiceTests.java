package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.catalog.service.PublicCatalogService;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.moderation.domain.ModerationAction;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationActionRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModerationServiceTests {
    @Test
    void returnsSnapshotAsPlainResponseData() {
        Fixtures fixtures = new Fixtures();
        ModerationCase moderationCase = ModerationCase.create(
                ModerationTargetType.OBSERVATION,
                UUID.randomUUID().toString(),
                "{\"speciesName\":\"민들레\"}"
        );
        fixtures.stubCase(moderationCase);

        var detail = fixtures.service.find(moderationCase.getId());

        assertThat(detail.snapshot()).containsEntry("speciesName", "민들레");
    }

    @Test
    void repeatedHideIsIdempotentForContent() {
        Fixtures fixtures = new Fixtures();
        UUID observationId = UUID.randomUUID();
        ModerationCase moderationCase = ModerationCase.create(
                ModerationTargetType.OBSERVATION,
                observationId.toString(),
                "{}"
        );
        Observation observation = mock(Observation.class);
        fixtures.stubCase(moderationCase);
        when(fixtures.observations.findById(observationId)).thenReturn(Optional.of(observation));

        UUID adminId = UUID.randomUUID();
        fixtures.service.hide(moderationCase.getId(), adminId, "first", null);
        fixtures.service.hide(moderationCase.getId(), UUID.randomUUID(), "second", null);

        verify(observation, times(1)).hideByModeration();
        var action = org.mockito.ArgumentCaptor.forClass(ModerationAction.class);
        verify(fixtures.actions, times(1)).save(action.capture());
        assertThat(action.getValue().getActor()).isEqualTo("admin:" + adminId);
        assertThat(moderationCase.getStatus()).isEqualTo(ModerationStatus.HIDDEN);
    }

    @Test
    void rejectsProfileCaseAtContentEndpoint() {
        Fixtures fixtures = new Fixtures();
        ModerationCase moderationCase = ModerationCase.create(
                ModerationTargetType.PROFILE_NICKNAME,
                "2:fingerprint",
                "{}"
        );
        when(fixtures.cases.findById(moderationCase.getId())).thenReturn(Optional.of(moderationCase));

        assertThatThrownBy(() -> fixtures.service.hide(
                moderationCase.getId(),
                UUID.randomUUID(),
                "request",
                null
        )).isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST)
        );
    }

    private static final class Fixtures {
        private final ModerationCaseRepository cases = mock(ModerationCaseRepository.class);
        private final ContentReportRepository reports = mock(ContentReportRepository.class);
        private final ModerationActionRepository actions = mock(ModerationActionRepository.class);
        private final ObservationRepository observations = mock(ObservationRepository.class);
        private final CommunityIdentificationOpinionRepository opinions =
                mock(CommunityIdentificationOpinionRepository.class);
        private final PublicCatalogService catalog = mock(PublicCatalogService.class);
        private final ModerationCaseResponseFactory responseFactory =
                new ModerationCaseResponseFactory(reports, actions, new ObjectMapper(),
                        mock(com.biolog.biologserver.storage.service.SavedImageUrlFactory.class), mock(com.biolog.biologserver.moderation.repository.ModerationTargetRepository.class));
        private final ModerationService service = new ModerationService(
                cases,
                actions,
                observations,
                opinions,
                catalog,
                responseFactory
        );

        private void stubCase(ModerationCase moderationCase) {
            when(cases.findById(moderationCase.getId())).thenReturn(Optional.of(moderationCase));
            when(reports.findAllByModerationCaseIdOrderByCreatedAtAsc(moderationCase.getId()))
                    .thenReturn(List.of());
            when(actions.findAllByModerationCaseIdOrderByCreatedAtAsc(moderationCase.getId()))
                    .thenReturn(List.of());
        }
    }
}
