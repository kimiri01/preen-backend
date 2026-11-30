package com.preen.preen_backend.accommodation.repository;

import com.preen.preen_backend.accommodation.domain.RoomImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RoomImageRepository extends JpaRepository<RoomImage, Long> {

    List<RoomImage> findByRoomIdInOrderBySortOrderAsc(Collection<Long> roomIds);

}
