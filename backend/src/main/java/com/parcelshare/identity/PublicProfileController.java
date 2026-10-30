package com.parcelshare.identity;

import com.parcelshare.common.ApiException;
import com.parcelshare.rating.Rating;
import com.parcelshare.rating.RatingRepository;
import com.parcelshare.trip.Trip;
import com.parcelshare.trip.TripRepository;
import com.parcelshare.trip.TripView;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A person's public page, the way a ride-sharing marketplace shows its drivers: a short name, how trusted they are,
 * what people said about them, and the trips they have coming up. No email, no phone, no surname.
 */
@RestController
@RequestMapping("/public/users")
@RequiredArgsConstructor
public class PublicProfileController {

    public record Review(int score, String comment, String by, Instant at) {
    }

    public record PublicProfile(Long id, String displayName, double ratingAvg, int ratingCount, int completedDeliveries,
                                int reliabilityPercent, boolean verifiedTraveller, boolean identityVerified,
                                Instant memberSince, List<Review> reviews, List<TripView> upcomingTrips) {
    }

    private final UserRepository users;
    private final RatingRepository ratings;
    private final TripRepository trips;

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public PublicProfile get(@PathVariable Long id) {
        AppUser u = users.findById(id).filter(x -> x.getStatus() == AppUser.Status.ACTIVE)
                .orElseThrow(() -> ApiException.notFound("This profile does not exist"));
        List<Rating> list = ratings.findTop30ByRateeIdOrderByIdDesc(id).stream().limit(10).toList();
        Map<Long, String> names = users.findAllById(list.stream().map(Rating::getRaterId).distinct().toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, x -> firstName(x.getFullName()), (a, b) -> a, HashMap::new));
        List<Review> reviews = list.stream()
                .map(r -> new Review(r.getScore(), r.getComment(), names.getOrDefault(r.getRaterId(), "A user"), r.getCreatedAt())).toList();
        Instant now = Instant.now();
        List<TripView> upcoming = trips.findByTravellerIdOrderByDepartsAtDesc(id).stream()
                .filter(t -> t.getStatus() == Trip.Status.OPEN && t.getDepartsAt().isAfter(now) && t.remainingGrams() > 0)
                .sorted((a, b) -> a.getDepartsAt().compareTo(b.getDepartsAt())).limit(5).map(TripView::of).toList();
        UserSummary s = UserSummary.of(u);
        return new PublicProfile(u.getId(), UserSummary.shortName(u.getFullName()), s.ratingAvg(), s.ratingCount(), s.completedDeliveries(),
                s.reliabilityPercent(), s.verifiedTraveller(), u.getIdentityVerifiedAt() != null, u.getCreatedAt(), reviews, upcoming);
    }

    private static String firstName(String full) {
        String n = full == null ? "" : full.trim();
        return n.isEmpty() ? "A user" : n.split(" ")[0];
    }
}
