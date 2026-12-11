package com.preen.preen_backend.inquiry.repository;

import com.preen.preen_backend.inquiry.entity.Inquiry;
import org.springframework.data.jpa.repository.JpaRepository;

/** 문의 데이터의 저장 및 조회를 담당합니다. */
public interface InquiryRepository
        extends JpaRepository<Inquiry, Long> {
}
