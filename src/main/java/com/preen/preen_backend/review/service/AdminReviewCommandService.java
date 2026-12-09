package com.preen.preen_backend.review.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.preen.preen_backend.common.exception.BusinessException;
import com.preen.preen_backend.common.security.AuthenticatedUser;
import com.preen.preen_backend.common.security.UserRole;
import com.preen.preen_backend.review.dto.ReviewHideResponse;
import com.preen.preen_backend.review.entity.Review;
import com.preen.preen_backend.review.exception.ReviewErrorCode;
import com.preen.preen_backend.review.repository.ReviewRepository;

import lombok.RequiredArgsConstructor;

/** 관리자 리뷰 관리 (숨김) */
@Service
@RequiredArgsConstructor
public class AdminReviewCommandService {

    private final ReviewRepository reviewRepository;

    /** 리뷰를 숨김(HIDDEN)으로 바꾼다. 숨긴 리뷰는 숙소 리뷰 목록·별점 평균에서 빠진다. ADMIN만 호출할 수 있다. */
    @Transactional
    public ReviewHideResponse hide(AuthenticatedUser user, Long reviewId) {
        boolean isAdmin = user.role() == UserRole.ADMIN;
        if (!isAdmin) {
            throw new BusinessException(ReviewErrorCode.ADMIN_ONLY);
        }

        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new BusinessException(ReviewErrorCode.REVIEW_NOT_FOUND));
        review.hide();
        return ReviewHideResponse.of(review);
    }
}
