package com.parcelshare.alert;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RouteAlertRepository extends JpaRepository<RouteAlert, Long> {

    List<RouteAlert> findByUserIdOrderByIdDesc(Long userId);

    List<RouteAlert> findTop200ByOriginCityIdAndDestinationCityId(Long originCityId, Long destinationCityId);

    Optional<RouteAlert> findByUserIdAndOriginCityIdAndDestinationCityId(Long userId, Long originCityId, Long destinationCityId);

    long countByUserId(Long userId);

    void deleteByUserId(Long userId);
}
