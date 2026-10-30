package com.parcelshare.alert;

import com.parcelshare.common.ApiException;
import com.parcelshare.geo.CityDto;
import com.parcelshare.geo.CityRepository;
import com.parcelshare.identity.AppUser;
import com.parcelshare.identity.AuthUser;
import com.parcelshare.identity.UserRepository;
import com.parcelshare.notification.NotificationService;
import com.parcelshare.trip.Trip;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Route alerts: "tell me when a traveller posts a trip on this route". */
@RestController
@RequestMapping("/alerts")
@RequiredArgsConstructor
public class AlertController {

    public record CreateAlert(@NotNull Long originCityId, @NotNull Long destinationCityId) {
    }

    public record AlertView(Long id, CityDto origin, CityDto destination) {
    }

    private static final int MAX_ALERTS = 10;

    private final RouteAlertRepository alerts;
    private final CityRepository cities;

    @GetMapping
    @Transactional(readOnly = true)
    public List<AlertView> mine(@AuthenticationPrincipal AuthUser me) {
        return alerts.findByUserIdOrderByIdDesc(me.id()).stream().map(this::view).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public AlertView create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateAlert req) {
        if (req.originCityId().equals(req.destinationCityId())) {
            throw ApiException.bad("Pick two different cities");
        }
        cities.findById(req.originCityId()).orElseThrow(() -> ApiException.bad("Unknown origin city"));
        cities.findById(req.destinationCityId()).orElseThrow(() -> ApiException.bad("Unknown destination city"));
        var existing = alerts.findByUserIdAndOriginCityIdAndDestinationCityId(me.id(), req.originCityId(), req.destinationCityId());
        if (existing.isPresent()) {
            return view(existing.get());
        }
        if (alerts.countByUserId(me.id()) >= MAX_ALERTS) {
            throw ApiException.conflict("You can have up to " + MAX_ALERTS + " route alerts. Remove one first.");
        }
        return view(alerts.save(new RouteAlert(me.id(), req.originCityId(), req.destinationCityId())));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public void delete(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        RouteAlert a = alerts.findById(id).orElseThrow(() -> ApiException.notFound("Alert not found"));
        if (!a.getUserId().equals(me.id())) {
            throw ApiException.forbidden("Not your alert");
        }
        alerts.delete(a);
    }

    /** Called when a trip is posted: tells everyone watching that route (except the traveller). */
    @Component
    @RequiredArgsConstructor
    public static class Dispatcher {

        private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM, h:mm a").withZone(ZoneId.of("Asia/Kolkata"));

        private final RouteAlertRepository alerts;
        private final UserRepository users;
        private final NotificationService notifications;

        @Transactional
        public int tripPosted(Trip t) {
            int sent = 0;
            for (RouteAlert a : alerts.findTop200ByOriginCityIdAndDestinationCityId(t.getOrigin().getId(), t.getDestination().getId())) {
                if (a.getUserId().equals(t.getTraveller().getId())) {
                    continue;
                }
                AppUser u = users.findById(a.getUserId()).orElse(null);
                if (u == null || u.getStatus() != AppUser.Status.ACTIVE) {
                    continue;
                }
                notifications.notify(u, "ROUTE_ALERT", "A trip on your route",
                        t.getOrigin().getName() + " to " + t.getDestination().getName() + " on " + DAY.format(t.getDepartsAt())
                                + " with " + String.format("%.1f", t.remainingGrams() / 1000.0) + " kg free.",
                        "/find?from=" + t.getOrigin().getId() + "&to=" + t.getDestination().getId());
                sent++;
            }
            return sent;
        }
    }

    private AlertView view(RouteAlert a) {
        return new AlertView(a.getId(), CityDto.of(cities.findById(a.getOriginCityId()).orElseThrow()),
                CityDto.of(cities.findById(a.getDestinationCityId()).orElseThrow()));
    }
}
