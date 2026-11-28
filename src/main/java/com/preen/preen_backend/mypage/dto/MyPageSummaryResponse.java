package com.preen.preen_backend.mypage.dto;

import com.preen.preen_backend.common.security.UserRole;

/**
 * 마이페이지(Must 17) 첫 화면에 필요한 요약 정보
 *
 * @param name                     회원 이름 ("김프린님, 반가워요.")
 * @param email                    복호화한 이메일 원문
 * @param role                     회원 권한 (GUEST → "일반 회원")
 * @param upcomingReservationCount 다가오는 예약 수 (예약 확정 + 체크인이 오늘 이후)
 * @param favoriteCount            찜한 숙소 수
 * @param nextReservationId        가장 가까운 다가오는 예약 ID. 없으면 null.
 *                                 상세 내용은 기존 예약 상세 API(GET /api/reservations/{id})로 조회한다
 */
public record MyPageSummaryResponse(
        String name,
        String email,
        UserRole role,
        long upcomingReservationCount,
        long favoriteCount,
        Long nextReservationId
) {
}
