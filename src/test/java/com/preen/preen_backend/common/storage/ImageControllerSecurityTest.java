package com.preen.preen_backend.common.storage;

import com.preen.preen_backend.common.security.CurrentSessionLookup;
import com.preen.preen_backend.common.security.SecurityConfig;
import com.preen.preen_backend.common.security.SecurityRuleContributor;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 이미지 업로드 API를 HOST 회원만 쓸 수 있는지 확인한다. */
// 업로드 파일 경로를 여는 LocalStorageWebConfig는 이 테스트와 관계없어서 뺀다.
@WebMvcTest(controllers = ImageController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = LocalStorageWebConfig.class))
@Import({SecurityConfig.class, ImageControllerSecurityTest.TestRules.class})
class ImageControllerSecurityTest {

    private static final String HOST_TOKEN = "host-token";
    private static final String GUEST_TOKEN = "guest-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ImageUploadService imageUploadService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CurrentSessionLookup currentSessionLookup;

    private final MockMultipartFile file =
            new MockMultipartFile("file", "room.png", "image/png", new byte[] {1, 2, 3});

    @BeforeEach
    void setUp() {
        given(jwtDecoder.decode(HOST_TOKEN)).willReturn(jwt("HOST"));
        given(jwtDecoder.decode(GUEST_TOKEN)).willReturn(jwt("GUEST"));
        given(currentSessionLookup.isCurrentSession(anyLong(), anyString())).willReturn(true);
        given(imageUploadService.upload(any())).willReturn(new ImageUploadService.UploadedImage(
                "images/room.png", "http://localhost:8080/uploads/images/room.png"));
    }

    @Test
    void hostCanUploadImage() throws Exception {
        mockMvc.perform(multipart("/api/images").file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + HOST_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.key").value("images/room.png"))
                .andExpect(jsonPath("$.data.url").value("http://localhost:8080/uploads/images/room.png"));
    }

    @Test
    void guestCannotUploadImage() throws Exception {
        mockMvc.perform(multipart("/api/images").file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + GUEST_TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        verify(imageUploadService, never()).upload(any());
    }

    private static Jwt jwt(String role) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("1")
                .claim("role", role)
                .claim("sid", "session-1")
                .build();
    }

    /** SecurityConfig를 켜고, 업로드와 관계없는 공개 경로만 하나 넘긴다(빈 목록은 SecurityConfig가 받지 않는다). */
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
