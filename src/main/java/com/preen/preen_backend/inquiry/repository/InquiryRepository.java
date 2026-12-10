package com.preen.preen_backend.inquiry.repository;

import com.preen.preen_backend.inquiry.entity.Inquiry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** 문의 데이터의 저장 및 조회를 담당합니다. */
public interface InquiryRepository
        extends JpaRepository<Inquiry, Long> {

    /** 로그인 회원이 작성한 문의 목록을 페이지 단위로 조회합니다. */
    Page<Inquiry> findByUserId(Long userId, Pageable pageable);
}
