package com.preen.preen_backend.host.controller;


import com.preen.preen_backend.common.response.ApiResponse;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.host.dto.HostDtos.*;
import com.preen.preen_backend.host.service.HostService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequiredArgsConstructor


public class HostBusinessController {


    private final HostService hostService;


    /** 로그인한 회원이면 누구나 호출한다 (/api/host/** 가 아니므로 GUEST도 접근 가능). */
    @PostMapping("/api/host-businesses")
    public ApiResponse<BusinessResponse> register(@AuthenticationPrincipal AuthenticatedUser authUser,
                                                           @Valid @RequestBody RegisterRequest request){
        return ApiResponse.ok(hostService.register(authUser.userId(), request));

    }


    /** 내 사업자 신청 상태. 반려됐으면 rejectReason을 함께 준다. */
    @GetMapping("/api/host-businesses/me")
    public ApiResponse<BusinessResponse> getMyBusiness(@AuthenticationPrincipal AuthenticatedUser authUser){
        return ApiResponse.ok(hostService.getMyBusiness(authUser.userId()));
    }




}
