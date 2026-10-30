package com.parcelshare;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Chat, public search and profiles, route alerts, admin analytics and the API docs. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:market;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1}",
                "spring.datasource.username=${TEST_DB_USER:sa}",
                "spring.datasource.password=${TEST_DB_PASSWORD:}",
                "parcelshare.rate-limit-per-minute=100000",
                "parcelshare.allow-dev-defaults=true",
                "parcelshare.admin-password=TestAdmin123!"
        })
class MarketplaceTest {

    @Autowired
    TestRestTemplate http;

    static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
    };
    static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
    };

    record Acct(long id, String token, String email) {
    }

    ResponseEntity<Map<String, Object>> call(String token, HttpMethod m, String path, Object body) {
        HttpHeaders h = new HttpHeaders();
        if (token != null) {
            h.setBearerAuth(token);
        }
        return http.exchange(path, m, new HttpEntity<>(body, h), MAP);
    }

    ResponseEntity<List<Map<String, Object>>> listCall(String token, String path) {
        HttpHeaders h = new HttpHeaders();
        if (token != null) {
            h.setBearerAuth(token);
        }
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(h), LIST);
    }

    HttpStatus status(String token, String path) {
        HttpHeaders h = new HttpHeaders();
        if (token != null) {
            h.setBearerAuth(token);
        }
        return HttpStatus.valueOf(http.exchange(path, HttpMethod.GET, new HttpEntity<>(h), String.class).getStatusCode().value());
    }

    Acct register(String name) {
        String email = name.toLowerCase().replace(" ", "") + UUID.randomUUID().toString().substring(0, 6) + "@t.local";
        var r = call(null, HttpMethod.POST, "/auth/register", Map.of("email", email, "password", "password123", "fullName", name));
        @SuppressWarnings("unchecked")
        var u = (Map<String, Object>) r.getBody().get("user");
        return new Acct(((Number) u.get("id")).longValue(), (String) r.getBody().get("token"), email);
    }

    String admin() {
        return (String) call(null, HttpMethod.POST, "/auth/login",
                Map.of("email", "admin@parcelshare.local", "password", "TestAdmin123!")).getBody().get("token");
    }

    Acct traveller(String name) {
        Acct t = register(name);
        call(t.token, HttpMethod.POST, "/me/verification", Map.of("note", "ok"));
        call(admin(), HttpMethod.POST, "/admin/verifications/" + t.id + "/decision", Map.of("approve", true));
        return t;
    }

    long cityId(String name) {
        return listCall(null, "/cities").getBody().stream().filter(c -> name.equals(c.get("name")))
                .map(c -> ((Number) c.get("id")).longValue()).findFirst().orElseThrow();
    }

    long trip(Acct t, int capacity) {
        var r = call(t.token, HttpMethod.POST, "/trips", Map.of("originCityId", cityId("Delhi"),
                "destinationCityId", cityId("Lucknow"), "departsAt", Instant.now().plus(2, ChronoUnit.DAYS).toString(),
                "travelMode", "BUS", "capacityGrams", capacity, "pricePerKgPaise", 10000));
        assertEquals(HttpStatus.CREATED, r.getStatusCode(), String.valueOf(r.getBody()));
        return ((Number) r.getBody().get("id")).longValue();
    }

    long parcel(Acct s, int grams) {
        long category = listCall(s.token, "/parcels/categories").getBody().stream().filter(c -> "Documents".equals(c.get("name")))
                .map(c -> ((Number) c.get("id")).longValue()).findFirst().orElseThrow();
        return ((Number) call(s.token, HttpMethod.POST, "/parcels", Map.of("originCityId", cityId("Delhi"),
                "destinationCityId", cityId("Lucknow"), "windowStart", Instant.now().plus(1, ChronoUnit.DAYS).toString(),
                "windowEnd", Instant.now().plus(3, ChronoUnit.DAYS).toString(), "categoryId", category,
                "weightGrams", grams, "description", "Papers", "declaredValuePaise", 10000, "recipientName", "Mom")).getBody().get("id")).longValue();
    }

    long book(Acct sender, long tripId, long parcelId) {
        var r = call(sender.token, HttpMethod.POST, "/bookings", Map.of("tripId", tripId, "parcelId", parcelId));
        assertEquals(HttpStatus.CREATED, r.getStatusCode(), String.valueOf(r.getBody()));
        return ((Number) r.getBody().get("id")).longValue();
    }

    long notificationCount(Acct a, String type) {
        var items = (List<?>) call(a.token, HttpMethod.GET, "/notifications", null).getBody().get("items");
        return items.stream().filter(i -> type.equals(((Map<?, ?>) i).get("type"))).count();
    }

    // ------------------------------------------------------------ chat

    @Test
    void thePeopleOnABookingCanChatAndNobodyElseCanSeeIt() {
        Acct trav = traveller("Chatty Traveller");
        Acct sender = register("Chatty Sender");
        Acct stranger = register("Nosy Stranger");
        long bookingId = book(sender, trip(trav, 5000), parcel(sender, 1000));
        String path = "/bookings/" + bookingId + "/messages";

        assertEquals(HttpStatus.CREATED, call(sender.token, HttpMethod.POST, path, Map.of("body", "Hi! Which platform?")).getStatusCode());
        assertEquals(HttpStatus.CREATED, call(sender.token, HttpMethod.POST, path, Map.of("body", "I will wait at gate 2.")).getStatusCode());

        // the traveller sees both, flagged as not mine, and the unread badge counts them
        assertEquals(2, ((Number) call(trav.token, HttpMethod.GET, "/messages/unread", null).getBody().get(String.valueOf(bookingId))).intValue());
        var seen = listCall(trav.token, path).getBody();
        assertEquals(2, seen.size());
        assertEquals("Hi! Which platform?", seen.get(0).get("body"));
        assertEquals(false, seen.get(0).get("mine"));
        assertEquals("Chatty", seen.get(0).get("senderName"));
        assertTrue(call(trav.token, HttpMethod.GET, "/messages/unread", null).getBody().isEmpty(), "reading clears the badge");
        assertEquals(true, listCall(sender.token, path).getBody().get(0).get("mine"));

        // two messages in a row tell the other person once, not twice
        assertEquals(1, notificationCount(trav, "MESSAGE"));
        // a reply notifies the sender
        call(trav.token, HttpMethod.POST, path, Map.of("body", "Platform 4, see you there"));
        assertEquals(1, notificationCount(sender, "MESSAGE"));

        // privacy: strangers can neither read nor write; logged-out users get 401
        assertEquals(HttpStatus.FORBIDDEN, status(stranger.token, path));
        assertEquals(HttpStatus.FORBIDDEN, call(stranger.token, HttpMethod.POST, path, Map.of("body", "hello")).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, status(null, path));

        // an admin handling a dispute can read but not write
        assertEquals(HttpStatus.OK, status(admin(), path));
        assertEquals(HttpStatus.FORBIDDEN, call(admin(), HttpMethod.POST, path, Map.of("body", "hello")).getStatusCode());

        // validation
        assertEquals(HttpStatus.BAD_REQUEST, call(sender.token, HttpMethod.POST, path, Map.of("body", "   ")).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, call(sender.token, HttpMethod.POST, path, Map.of("body", "x".repeat(1001))).getStatusCode());
    }

    @Test
    void aClosedBookingClosesTheConversation() {
        Acct trav = traveller("Closing Traveller");
        Acct sender = register("Closing Sender");
        long bookingId = book(sender, trip(trav, 5000), parcel(sender, 1000));
        call(sender.token, HttpMethod.POST, "/bookings/" + bookingId + "/cancel", null);
        var r = call(sender.token, HttpMethod.POST, "/bookings/" + bookingId + "/messages", Map.of("body", "still there?"));
        assertEquals(HttpStatus.CONFLICT, r.getStatusCode());
        assertEquals(HttpStatus.OK, listCall(sender.token, "/bookings/" + bookingId + "/messages").getStatusCode(), "history stays readable");
    }

    // ------------------------------------------------------------ public search and profiles

    @Test
    void anyoneCanSearchTripsAndSeeAShortProfileWithoutContactDetails() {
        Acct trav = traveller("Priya Singh");
        long tripId = trip(trav, 5000);

        var open = listCall(null, "/trips?from=" + cityId("Delhi") + "&to=" + cityId("Lucknow"));
        assertEquals(HttpStatus.OK, open.getStatusCode());
        assertTrue(open.getBody().stream().anyMatch(t -> ((Number) t.get("id")).longValue() == tripId));
        assertEquals(HttpStatus.OK, call(null, HttpMethod.GET, "/trips/" + tripId, null).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, status(null, "/trips/mine"), "my own list stays private");
        assertEquals(HttpStatus.UNAUTHORIZED, call(null, HttpMethod.GET, "/trips/" + tripId + "/matches", null).getStatusCode());

        var profile = call(null, HttpMethod.GET, "/public/users/" + trav.id, null);
        assertEquals(HttpStatus.OK, profile.getStatusCode());
        assertEquals("Priya S.", profile.getBody().get("displayName"));
        assertEquals(true, profile.getBody().get("verifiedTraveller"));
        assertEquals(1, ((List<?>) profile.getBody().get("upcomingTrips")).size());
        String json = String.valueOf(profile.getBody());
        assertFalse(json.contains(trav.email), "no email on a public page");
        assertFalse(json.contains("Singh"), "no surname on a public page");
        assertEquals(HttpStatus.NOT_FOUND, call(null, HttpMethod.GET, "/public/users/99999999", null).getStatusCode());
    }

    // ------------------------------------------------------------ route alerts

    @Test
    void routeAlertsTellWatchersWhenATripIsPostedOnTheirRoute() {
        Acct watcher = register("Route Watcher");
        Acct trav = traveller("Alert Traveller");
        Map<String, Object> route = Map.of("originCityId", cityId("Delhi"), "destinationCityId", cityId("Lucknow"));

        var created = call(watcher.token, HttpMethod.POST, "/alerts", route);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        long alertId = ((Number) created.getBody().get("id")).longValue();
        // creating the same alert again is harmless and returns the same one
        assertEquals(alertId, ((Number) call(watcher.token, HttpMethod.POST, "/alerts", route).getBody().get("id")).longValue());
        assertEquals(1, listCall(watcher.token, "/alerts").getBody().size());
        assertEquals(HttpStatus.BAD_REQUEST, call(watcher.token, HttpMethod.POST, "/alerts",
                Map.of("originCityId", cityId("Delhi"), "destinationCityId", cityId("Delhi"))).getStatusCode());

        trip(trav, 4000);
        await().atMost(Duration.ofSeconds(8)).untilAsserted(() -> assertEquals(1, notificationCount(watcher, "ROUTE_ALERT")));
        var item = ((List<?>) call(watcher.token, HttpMethod.GET, "/notifications", null).getBody().get("items")).get(0);
        assertTrue(String.valueOf(((Map<?, ?>) item).get("link")).startsWith("/find?from="));
        assertEquals(0, notificationCount(trav, "ROUTE_ALERT"), "the traveller is not told about their own trip");

        // someone else cannot delete my alert; I can
        Acct other = register("Other Person");
        assertEquals(HttpStatus.FORBIDDEN, call(other.token, HttpMethod.DELETE, "/alerts/" + alertId, null).getStatusCode());
        assertEquals(HttpStatus.OK, call(watcher.token, HttpMethod.DELETE, "/alerts/" + alertId, null).getStatusCode());
        assertEquals(0, listCall(watcher.token, "/alerts").getBody().size());
    }

    // ------------------------------------------------------------ analytics and docs

    @Test
    void adminAnalyticsShowTheFunnelAndAreAdminOnly() {
        Acct trav = traveller("Stats Traveller");
        Acct sender = register("Stats Sender");
        book(sender, trip(trav, 5000), parcel(sender, 1000));

        var a = call(admin(), HttpMethod.GET, "/admin/analytics", null);
        assertEquals(HttpStatus.OK, a.getStatusCode(), String.valueOf(a.getBody()));
        assertEquals(14, ((List<?>) a.getBody().get("signups")).size());
        assertEquals(14, ((List<?>) a.getBody().get("bookings")).size());
        @SuppressWarnings("unchecked")
        var funnel = (Map<String, Object>) a.getBody().get("funnel");
        assertTrue(((Number) funnel.get("requested")).intValue() >= 1);
        assertNotNull(a.getBody().get("money"));
        assertTrue(((List<?>) a.getBody().get("topRoutes")).size() >= 1);

        assertEquals(HttpStatus.FORBIDDEN, call(sender.token, HttpMethod.GET, "/admin/analytics", null).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, call(null, HttpMethod.GET, "/admin/analytics", null).getStatusCode());
    }

    @Test
    void theApiIsDocumentedForEveryone() {
        var docs = http.getForEntity("/v3/api-docs", String.class);
        assertEquals(HttpStatus.OK, docs.getStatusCode());
        assertTrue(docs.getBody().contains("ParcelShare API"));
        assertTrue(docs.getBody().contains("/bookings/{id}/messages"));
    }
}
