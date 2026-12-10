package com.preen.preen_backend.reservation.controller;

import com.preen.preen_backend.common.security.CurrentSessionLookup;
import com.preen.preen_backend.common.security.SecurityConfig;
import com.preen.preen_backend.common.security.SecurityRuleContributor;
import com.preen.preen_backend.common.storage.LocalStorageWebConfig;
import com.preen.preen_backend.reservation.dto.ReservationDtos.CreateRequest;
import com.preen.preen_backend.reservation.dto.ReservationDtos.ReservationResponse;
import com.preen.preen_backend.reservation.service.HostReservationQueryService;
import com.preen.preen_backend.reservation.service.ReservationCommandService;
import com.preen.preen_backend.reservation.service.ReservationQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 예약 API의 HTTP 응답 상태와 응답 형식을 확인한다. */
// 업로드 파일 경로를 여는 LocalStorageWebConfig는 이 테스트와 관계없어서 뺀다.
@WebMvcTest(controllers = ReservationController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = LocalStorageWebConfig.class))
@Import({SecurityConfig.class, ReservationControllerTest.TestRules.class})
class ReservationControllerTest {

    private static final String GUEST_TOKEN = "guest-token";
    private static final long GUEST_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationCommandService reservationCommandService;

    @MockitoBean
    private ReservationQueryService reservationQueryService;

    @MockitoBean
    private HostReservationQueryService hostReservationQueryService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CurrentSessionLookup currentSessionLookup;

    @BeforeEach
    void setUp() {
        given(jwtDecoder.decode(GUEST_TOKEN)).willReturn(Jwt.withTokenValue(GUEST_TOKEN)
                .header("alg", "none")
                .subject(String.valueOf(GUEST_ID))
                .claim("role", "GUEST")
                .claim("sid", "session-1")
                .build());
        given(currentSessionLookup.isCurrentSession(anyLong(), anyString())).willReturn(true);
    }

    @Test
    void createReservationReturns201() throws Exception {
        given(reservationCommandService.create(eq(GUEST_ID), any(CreateRequest.class))).willReturn(pendingReservation());

        mockMvc.perform(post("/api/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + GUEST_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId": 10, "checkIn": "2026-12-20", "checkOut": "2026-12-22", "guestCount": 2}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reservationNo").value("R-0001"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    private static ReservationResponse pendingReservation() {
        return new ReservationResponse(1L, "R-0001", 3L, "테스트 숙소", 10L, "디럭스",
                LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22), 2, null, null,
                new BigDecimal("200000"), "PENDING", null, null, null, null, List.of(), null, null);
    }

    /** SecurityConfig를 켜고, 예약과 관계없는 공개 경로만 하나 넘긴다(빈 목록은 SecurityConfig가 받지 않는다). */
    @TestConfiguration
    @EnableWebSecurity
    static class TestRules {
        @Bean
        SecurityRuleContributor emptyRules() {
            return new SecurityRuleContributor() {
                @Override
                public String[] publicGetPaths() {
                    return new String[] {"/test/public"};
                }

                @Override
                public String[] publicPostPaths() {
                    return new String[] {"/test/public"};
                }
            };
        }
    }
}
