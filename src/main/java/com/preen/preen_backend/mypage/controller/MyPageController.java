package com.preen.preen_backend.mypage.controller;

import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.mypage.dto.MyPageSummaryResponse;
import com.preen.preen_backend.mypage.dto.MyProfileResponse;
import com.preen.preen_backend.mypage.dto.MyProfileUpdateRequest;
import com.preen.preen_backend.mypage.dto.PasswordChangeRequest;
import com.preen.preen_backend.mypage.service.MyAccountService;
import com.preen.preen_backend.mypage.service.MyPageQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 마이페이지 API (Must 17)
 * SecurityRuleContributor에 공개 경로로 등록하지 않았으므로 로그인한 회원만 호출할 수 있다.
 */
@RestController
@RequiredArgsConstructor
public class MyPageController {

    private final MyPageQueryService myPageQueryService;
    private final MyAccountService myAccountService;

    /** 로그인 회원의 마이페이지 요약 (이름·이메일·다가오는 예약 수·찜 수·가장 가까운 예약 ID) */
    @GetMapping("/api/me/summary")
    public ResponseEntity<ApiResponse<MyPageSummaryResponse>> getSummary(
            @AuthenticationPrincipal AuthenticatedUser authUser) {
        // 개인정보(이메일)가 들어 있어 브라우저·프록시에 저장되지 않게 한다.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(myPageQueryService.getSummary(authUser.userId())));
    }

    /** 계정 관리 - 내 정보 조회 */
    @GetMapping("/api/me/profile")
    public ResponseEntity<ApiResponse<MyProfileResponse>> getProfile(
            @AuthenticationPrincipal AuthenticatedUser authUser) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(myAccountService.getProfile(authUser.userId())));
    }

    /** 계정 관리 - 내 정보 저장 (이름·휴대전화) */
    @PatchMapping("/api/me/profile")
    public ResponseEntity<ApiResponse<MyProfileResponse>> updateProfile(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @Valid @RequestBody MyProfileUpdateRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(myAccountService.updateProfile(authUser.userId(), request)));
    }

    /** 계정 관리 - 비밀번호 변경. 성공하면 모든 기기에서 로그아웃된다. */
    @PatchMapping("/api/me/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser authUser,
            @Valid @RequestBody PasswordChangeRequest request) {
        myAccountService.changePassword(authUser.userId(), request);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
