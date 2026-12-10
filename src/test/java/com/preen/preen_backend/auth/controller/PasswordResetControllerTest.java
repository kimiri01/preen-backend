package com.preen.preen_backend.auth.controller;

import com.preen.preen_backend.auth.service.PasswordResetService;
import com.preen.preen_backend.common.exception.GlobalExceptionHandler;
import com.preen.preen_backend.common.util.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 비밀번호 재설정 API의 응답 상태(204·400)를 확인한다. */
class PasswordResetControllerTest {
    private final PasswordResetService passwordResetService = mock(PasswordResetService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PasswordResetController(passwordResetService, mock(RateLimiter.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void requestLinkReturns204WithoutBody() throws Exception {
        mockMvc.perform(post("/api/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "Guest@Example.com"}
                                """))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(passwordResetService).requestLink("guest@example.com");
    }

    @Test
    void confirmReturns204WithoutBody() throws Exception {
        mockMvc.perform(post("/api/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token": "reset-token", "newPassword": "newPass123!"}
                                """))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(passwordResetService).changePassword("reset-token", "newPass123!");
    }

    @Test
    void confirmWithoutTokenOrPasswordReturns400InvalidInput() throws Exception {
        mockMvc.perform(post("/api/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token": " ", "newPassword": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.data.length()").value(2));

        verify(passwordResetService, never()).changePassword(anyString(), anyString());
    }
}
