package com.biolog.biologserver.storage.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.identification.service.IdentificationService;
import com.biolog.biologserver.storage.service.DirectImageUploadService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserProfileResponse;
import com.biolog.biologserver.user.service.UserProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DirectImageControllerTests {
    private MockMvc mvc;
    private UserProfileService profiles;
    private DirectImageUploadService uploads;

    @BeforeEach
    void setup() {
        var auth = mock(AuthenticatedUserService.class);
        profiles = mock(UserProfileService.class);
        uploads = mock(DirectImageUploadService.class);
        User user = mock(User.class);
        when(user.getId()).thenReturn(7);
        when(auth.requireUser("Bearer test")).thenReturn(user);
        mvc = MockMvcBuilders.standaloneSetup(new DirectImageController(auth, uploads, profiles,
                mock(IdentificationService.class))).build();
    }

    @Test
    void textOnlyProfileUpdateAndPhotoRemovalUseJsonWithoutUploadSession() throws Exception {
        when(profiles.updateSaved(7, "hello", null, true, false)).thenReturn(
                new UserProfileResponse(7, "user", "hello", null, "2026-10-02", false, false));
        mvc.perform(patch("/api/users/me/profile").header("Authorization", "Bearer test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"hello\",\"removeProfilePhoto\":true,\"isActivityInvisible\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.description").value("hello"));
        verify(profiles).updateSaved(7, "hello", null, true, false);
        verifyNoInteractions(uploads);
    }

    @Test
    void multipartEndpointsAreClosed() throws Exception {
        mvc.perform(patch("/api/users/me/profile").contentType(MediaType.MULTIPART_FORM_DATA)).andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/api/identifications").contentType(MediaType.MULTIPART_FORM_DATA)).andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(uploads, profiles);
    }

    @Test
    void invalidIdentificationAndConflictingProfileChangeFailBeforeS3Work() throws Exception {
        mvc.perform(post("/api/identifications").header("Authorization", "Bearer test")
                .contentType(MediaType.APPLICATION_JSON).content("{\"organs\":[],\"capturedAt\":\"2026-10-02T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/users/me/profile").header("Authorization", "Bearer test")
                .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"hello\",\"removeProfilePhoto\":true,\"uploadSessionId\":\"00000000-0000-0000-0000-000000000001\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(uploads, profiles);
    }

    @Test
    void missingSessionFutureCaptureAndUnknownOrganAreRejected() throws Exception {
        String session = "00000000-0000-0000-0000-000000000001";
        mvc.perform(post("/api/identifications").header("Authorization", "Bearer test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"organs\":[\"AUTO\"],\"capturedAt\":\"2026-10-02T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/identifications").header("Authorization", "Bearer test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"uploadSessionId\":\"" + session + "\",\"organs\":[\"AUTO\"],\"capturedAt\":\""
                        + java.time.Instant.now().plusSeconds(600) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/identifications").header("Authorization", "Bearer test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"uploadSessionId\":\"" + session + "\",\"organs\":[\"UNKNOWN\"],\"capturedAt\":\"2026-10-02T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(uploads, profiles);
    }
}
