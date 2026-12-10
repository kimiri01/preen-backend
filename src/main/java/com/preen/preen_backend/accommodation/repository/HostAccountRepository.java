package com.preen.preen_backend.accommodation.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.preen.preen_backend.accommodation.entity.Accommodation;

/**
 * [kny] 숙소 등록 전에 "이 회원이 호스트인지, 승인된 사업자가 있는지" 확인하는 조회 전용 저장소.
 * users·host_businesses 테이블은 아직 이 기능용 엔티티가 없어서, 엔티티를 새로 만들지 않고 조회 쿼리만 둡니다.
 */
public interface HostAccountRepository extends JpaRepository<Accommodation, Long> {

	/** 활성(ACTIVE) 상태이고 탈퇴하지 않은 HOST 회원이면 1, 아니면 0 */
	@Query(value = """
			SELECT COUNT(*) FROM users u
			WHERE u.id = :userId AND u.role = 'HOST' AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
			""", nativeQuery = true)
	long countActiveHost(@Param("userId") Long userId);

	/** 회원의 승인(APPROVED)된 사업자 중 가장 최근 것의 ID. 없으면 빈 값 */
	@Query(value = """
			SELECT hb.id FROM host_businesses hb
			WHERE hb.host_user_id = :userId AND hb.approval_status = 'APPROVED'
			ORDER BY hb.id DESC
			LIMIT 1
			""", nativeQuery = true)
	Optional<Long> findApprovedHostBusinessId(@Param("userId") Long userId);

	/** 사업자 ID 목록의 사업자명 (관리자 숙소 목록용) */
	@Query(value = """
			SELECT hb.id AS id, hb.business_name AS businessName FROM host_businesses hb
			WHERE hb.id IN (:hostBusinessIds)
			""", nativeQuery = true)
	List<BusinessNameView> findBusinessNames(@Param("hostBusinessIds") Collection<Long> hostBusinessIds);

	/** 사업자 한 곳의 사업자명·사업자등록번호 (관리자 숙소 상세용) */
	@Query(value = """
			SELECT hb.business_name AS businessName, hb.business_registration_no AS businessRegistrationNo
			FROM host_businesses hb
			WHERE hb.id = :hostBusinessId
			""", nativeQuery = true)
	Optional<BusinessView> findBusiness(@Param("hostBusinessId") Long hostBusinessId);

	/** 사업자를 등록한 호스트 회원 ID (관리자 숙소 상태 이력에서 호스트가 바꾼 건을 가릴 때 쓴다) */
	@Query(value = "SELECT hb.host_user_id FROM host_businesses hb WHERE hb.id = :hostBusinessId", nativeQuery = true)
	Optional<Long> findHostUserId(@Param("hostBusinessId") Long hostBusinessId);

	/** 사업자명·사업자등록번호 */
	interface BusinessView {
		String getBusinessName();

		String getBusinessRegistrationNo();
	}

	/** 사업자 ID와 사업자명 */
	interface BusinessNameView {
		Long getId();

		String getBusinessName();
	}
}
