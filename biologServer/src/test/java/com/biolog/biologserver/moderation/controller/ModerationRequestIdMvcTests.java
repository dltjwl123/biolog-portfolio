package com.biolog.biologserver.moderation.controller;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.biolog.biologserver.logging.ApiRequestLoggingFilter;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import com.biolog.biologserver.admin.service.AdminAuthService;
import jakarta.servlet.http.Cookie;
import com.biolog.biologserver.moderation.service.ModerationService;
import com.biolog.biologserver.moderation.service.ProfileModerationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class ModerationRequestIdMvcTests {
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private final AdminAuthService authentication = mock(AdminAuthService.class);
    private final ModerationService moderationService = mock(ModerationService.class);
    private final ProfileModerationService profileModerationService = mock(ProfileModerationService.class);
    private final Logger requestLogger = (Logger) LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        appender.start();
        requestLogger.addAppender(appender);
        org.mockito.Mockito.when(authentication.authenticate("test-admin-cookie"))
                .thenReturn(new AdminAuthService.Admin(ADMIN_ID, "admin@example.com"));
        mvc = MockMvcBuilders.standaloneSetup(
                        new ModerationController(moderationService),
                        new ProfileModerationController(profileModerationService))
                .addFilters(new ApiRequestLoggingFilter(),
                        new AdminSecurityFilter(authentication, "https://example.org"))
                .build();
    }

    @AfterEach
    void tearDown() {
        requestLogger.detachAppender(appender);
        appender.stop();
        MDC.remove("requestId");
    }

    @Test
    void omittedPaginationReturnsTheFirstPageForBothReportTypes() throws Exception {
        for (String path : new String[]{"cases", "profile-cases"}) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/internal/moderation/" + path)
                    .cookie(new Cookie("biolog_admin_access", "test-admin-cookie"))
                    .header("Origin", "https://example.org"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        }
        verify(moderationService).findAll(com.biolog.biologserver.moderation.domain.ModerationStatus.OPEN, 0, 30);
        verify(profileModerationService).findAll(com.biolog.biologserver.moderation.domain.ModerationStatus.OPEN, 0, 30);
    }

    @Test
    void contentActionsPassTheResponseRequestIdToTheAuditService() throws Exception {
        for (String action : new String[]{"dismiss", "hide", "restore", "delete"}) {
            appender.list.clear();
            UUID caseId = UUID.randomUUID();
            MvcResult result = mvc.perform(post("/api/internal/moderation/cases/" + caseId + "/" + action)
                            .cookie(new Cookie("biolog_admin_access", "test-admin-cookie"))
                            .header("Origin", "https://example.org").header("X-Admin-Request", "true")
                            .header("X-Request-ID", "client-controlled-id"))
                    .andReturn();

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            String requestId = assertCommonRequestId(result);
            switch (action) {
                case "dismiss" -> verify(moderationService).dismiss(caseId, ADMIN_ID, requestId, null);
                case "hide" -> verify(moderationService).hide(caseId, ADMIN_ID, requestId, null);
                case "restore" -> verify(moderationService).restore(caseId, ADMIN_ID, requestId, null);
                case "delete" -> verify(moderationService).delete(caseId, ADMIN_ID, requestId, null);
                default -> throw new AssertionError("Unexpected action: " + action);
            }
            assertThat(appender.list).hasSize(1);
        }
    }

    @Test
    void profileActionsPassTheResponseRequestIdToTheAuditService() throws Exception {
        for (String action : new String[]{"dismiss", "confirm"}) {
            appender.list.clear();
            UUID caseId = UUID.randomUUID();
            MvcResult result = mvc.perform(post("/api/internal/moderation/profile-cases/" + caseId + "/" + action)
                            .cookie(new Cookie("biolog_admin_access", "test-admin-cookie"))
                            .header("Origin", "https://example.org").header("X-Admin-Request", "true"))
                    .andReturn();

            assertThat(result.getResponse().getStatus()).isEqualTo(200);
            String requestId = assertCommonRequestId(result);
            if ("dismiss".equals(action)) {
                verify(profileModerationService).dismiss(caseId, ADMIN_ID, requestId, null);
            } else {
                verify(profileModerationService).confirm(caseId, ADMIN_ID, requestId, null);
            }
            assertThat(appender.list).hasSize(1);
        }
    }

    @Test
    void authenticationFailureUsesTheSameIdInResponseAndRequestLog() throws Exception {
        MDC.put("requestId", "stale-request-id");
        MvcResult result = mvc.perform(post("/api/internal/moderation/cases/" + UUID.randomUUID() + "/hide")
                        .header("X-Request-ID", "client-controlled-id")
                        .header("Origin", "https://example.org").header("X-Admin-Request", "true"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        String requestId = assertCommonRequestId(result);
        assertThat(requestId).isNotEqualTo("stale-request-id");
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list).anySatisfy(event ->
                assertThat(event.getFormattedMessage()).contains("api_request", "status=401"));
        verifyNoInteractions(moderationService, profileModerationService);
    }

    @Test
    void controllersRejectMissingRequestIdBeforeCallingAuditServices() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(AdminSecurityFilter.ADMIN_ATTRIBUTE, new AdminAuthService.Admin(ADMIN_ID, "admin@example.com"));
        UUID caseId = UUID.randomUUID();
        assertThatThrownBy(() -> new ModerationController(moderationService).hide(caseId, null, request))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ProfileModerationController(profileModerationService).confirm(caseId, null, request))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(moderationService, profileModerationService);
    }

    private String assertCommonRequestId(MvcResult result) {
        String requestId = result.getResponse().getHeader(ApiRequestLoggingFilter.REQUEST_ID_HEADER);
        assertThat(UUID.fromString(requestId).toString()).isEqualTo(requestId);
        assertThat(requestId).isNotEqualTo("client-controlled-id");
        assertThat(result.getResponse().getHeaders(ApiRequestLoggingFilter.REQUEST_ID_HEADER)).hasSize(1);
        assertThat(ApiRequestLoggingFilter.requestId(result.getRequest())).isEqualTo(requestId);
        assertThat(appender.list).isNotEmpty().allSatisfy(event -> {
            assertThat(event.getFormattedMessage()).contains("requestId=" + requestId);
            assertThat(event.getMDCPropertyMap()).containsEntry("requestId", requestId);
        });
        assertThat(MDC.get("requestId")).isNull();
        return requestId;
    }
}
