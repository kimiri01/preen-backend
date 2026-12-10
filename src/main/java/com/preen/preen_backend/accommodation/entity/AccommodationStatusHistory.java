package com.preen.preen_backend.accommodation.entity;

import com.preen.preen_backend.accommodation.entity.Accommodation.ListingStatus;
import com.preen.preen_backend.common.entity.BaseCreatedEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 숙소 판매 상태 변경 이력. 반려·정지 사유도 여기에 남긴다. 시스템이 바꾼 경우 changedBy는 null이다. */
@Entity
@Table(name = "accommodation_status_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AccommodationStatusHistory extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "accommodation_id", nullable = false)
    private Long accommodationId;

    @Column(name = "changed_by")
    private Long changedBy;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "previous_status", length = 20)
    private ListingStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "new_status", nullable = false, length = 20)
    private ListingStatus newStatus;

    @Column(length = 500)
    private String reason;

    /** 상태 변경 한 건을 만든다. reason은 반려·정지일 때만 넣는다. */
    public static AccommodationStatusHistory of(Long accommodationId, Long changedBy, ListingStatus previous,
                                                ListingStatus next, String reason) {
        AccommodationStatusHistory history = new AccommodationStatusHistory();
        history.accommodationId = accommodationId;
        history.changedBy = changedBy;
        history.previousStatus = previous;
        history.newStatus = next;
        history.reason = reason;
        return history;
    }
}
