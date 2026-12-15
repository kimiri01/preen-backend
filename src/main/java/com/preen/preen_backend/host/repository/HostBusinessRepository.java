package com.preen.preen_backend.host.repository;

import com.preen.preen_backend.host.entity.HostBusiness;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import java.util.Optional;

public interface HostBusinessRepository extends JpaRepository<HostBusiness, Long> {
    Optional<HostBusiness> findFirstByHostUserIdOrderByIdAsc(Long hostUserId);


    boolean existsByHostUserId(Long hostUserId);

    boolean existsByBusinessRegistrationNo(String businessRegistrationNo);

    Optional<HostBusiness> findByBusinessRegistrationNo(String businessRegistraionNo);

    Page<HostBusiness> findByApprovalStatus(HostBusiness.ApprovalStatus approvalStatus, Pageable pageable);





}
