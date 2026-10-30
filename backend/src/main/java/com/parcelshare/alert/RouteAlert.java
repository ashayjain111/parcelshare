package com.parcelshare.alert;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "route_alert")
@Getter
@NoArgsConstructor
public class RouteAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private Long originCityId;
    private Long destinationCityId;
    private Instant createdAt = Instant.now();

    public RouteAlert(Long userId, Long originCityId, Long destinationCityId) {
        this.userId = userId;
        this.originCityId = originCityId;
        this.destinationCityId = destinationCityId;
    }
}
