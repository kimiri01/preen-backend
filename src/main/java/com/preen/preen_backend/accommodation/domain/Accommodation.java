package com.preen.preen_backend.accommodation.domain;

import com.preen.preen_backend.accommodation.exception.AccommodationErrorCode;
import com.preen.preen_backend.common.exception.BusinessException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Entity
@Table(name = "accommodations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Accommodation {

    /** DRAFT: 작성 중, PENDING: 검수 대기, LISTED: 공개, HIDDEN: 숨김, REJECTED: 반려, SUSPENDED: 관리자 정지 */
    public enum ListingStatus {
        DRAFT, PENDING, LISTED, HIDDEN, REJECTED, SUSPENDED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long hostBusinessId;

    @Column(nullable = false)
    private Long regionId;

    @Column(nullable = false)
    private Long categoryId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false)
    private String address;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(nullable = false)
    private LocalTime checkInTime;

    @Column(nullable = false)
    private LocalTime checkOutTime;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ListingStatus listingStatus;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public static Accommodation create(Long hostBusinessId, Long regionId, Long categoryId, String name, String description,
                                       String address, BigDecimal latitude, BigDecimal longitude,
                                       LocalTime checkInTime, LocalTime checkOutTime, LocalDateTime now) {
        Accommodation a = new Accommodation();
        a.hostBusinessId = hostBusinessId;
        a.regionId = regionId;
        a.categoryId = categoryId;
        a.name = name;
        a.description = description;
        a.address = address;
        a.latitude = latitude;
        a.longitude = longitude;
        a.checkInTime = checkInTime;
        a.checkOutTime = checkOutTime;
        a.listingStatus = ListingStatus.DRAFT;
        a.createdAt = now;
        return a;
    }

    /** null인 항목은 바꾸지 않는다. */
    public void update(Long regionId, Long categoryId, String name, String description, String address, BigDecimal latitude,
                       BigDecimal longitude, LocalTime checkInTime, LocalTime checkOutTime) {
        if (regionId != null) {
            this.regionId = regionId;
        }
        if (categoryId != null) {
            this.categoryId = categoryId;
        }
        if (name != null) {
            this.name = name;
        }
        if (description != null) {
            this.description = description;
        }
        if (address != null) {
            this.address = address;
        }
        if (latitude != null) {
            this.latitude = latitude;
        }
        if (longitude != null) {
            this.longitude = longitude;
        }
        if (checkInTime != null) {
            this.checkInTime = checkInTime;
        }
        if (checkOutTime != null) {
            this.checkOutTime = checkOutTime;
        }
    }

    public boolean isListed() {
        return listingStatus == ListingStatus.LISTED;
    }

    // 호스트
    public void requestReview() { transition(ListingStatus.PENDING, ListingStatus.DRAFT, ListingStatus.REJECTED); }
    public void hide()          { transition(ListingStatus.HIDDEN, ListingStatus.LISTED); }
    public void show()          { transition(ListingStatus.LISTED, ListingStatus.HIDDEN); }
    // 관리자
    public void approve()       { transition(ListingStatus.LISTED, ListingStatus.PENDING); }
    public void reject()        { transition(ListingStatus.REJECTED, ListingStatus.PENDING); }
    public void suspend()       { transition(ListingStatus.SUSPENDED, ListingStatus.LISTED, ListingStatus.HIDDEN); }
    public void unsuspend()     { transition(ListingStatus.HIDDEN, ListingStatus.SUSPENDED); }

    /** 지금 상태가 allowedFrom 중 하나일 때만 to로 바꾼다. */
    private void transition(ListingStatus to, ListingStatus... allowedFrom) {
        if (!List.of(allowedFrom).contains(listingStatus)) {
            throw new BusinessException(AccommodationErrorCode.INVALID_LISTING_STATUS_TRANSITION);
        }
        this.listingStatus = to;
    }

}
