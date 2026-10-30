package com.parcelshare.admin;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Marketplace health at a glance: growth, the delivery funnel, money and the busiest routes. Admin only (see SecurityConfig). */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminAnalyticsController {

    public record Day(String date, long count) {
    }

    public record Route(String from, String to, long bookings) {
    }

    public record Money(long heldPaise, long releasedPaise, long refundedPaise, long commissionEarnedPaise) {
    }

    public record Funnel(long requested, long accepted, long delivered, long disputed, double acceptRatePercent, double deliveryRatePercent) {
    }

    public record Analytics(List<Day> signups, List<Day> bookings, Map<String, Long> bookingStatuses, Funnel funnel, Money money,
                            List<Route> topRoutes, long users, long travellers, long openTrips, long openParcels) {
    }

    private final JdbcTemplate jdbc;

    @GetMapping("/analytics")
    @Transactional(readOnly = true)
    public Analytics analytics() {
        Map<String, Long> statuses = new LinkedHashMap<>();
        jdbc.query("select status, count(*) from booking group by status order by status",
                rs -> {
                    statuses.put(rs.getString(1), rs.getLong(2));
                });
        long requested = statuses.values().stream().mapToLong(Long::longValue).sum();
        long delivered = statuses.getOrDefault("DELIVERED", 0L) + statuses.getOrDefault("RESOLVED", 0L);
        long disputed = statuses.getOrDefault("DISPUTED", 0L);
        long accepted = requested - statuses.getOrDefault("REQUESTED", 0L) - statuses.getOrDefault("REJECTED", 0L);
        Funnel funnel = new Funnel(requested, accepted, delivered, disputed, pct(accepted, requested), pct(delivered, accepted));

        Money money = new Money(
                sum("select coalesce(sum(amount_paise),0) from payment where status in ('HELD','ON_DISPUTE_HOLD')"),
                sum("select coalesce(sum(amount_paise),0) from payment where status in ('RELEASED','PARTIALLY_RELEASED')"),
                sum("select coalesce(sum(amount_paise),0) from payment where status = 'REFUNDED'"),
                sum("select coalesce(sum(commission_paise),0) from payment where status in ('RELEASED','PARTIALLY_RELEASED')"));

        List<Route> routes = jdbc.query("""
                select o.name, d.name, count(*) c
                from booking b join trip t on t.id = b.trip_id
                join city o on o.id = t.origin_city_id join city d on d.id = t.dest_city_id
                group by o.name, d.name order by c desc, o.name limit 5
                """, (rs, i) -> new Route(rs.getString(1), rs.getString(2), rs.getLong(3)));

        return new Analytics(daily("users"), daily("booking"), statuses, funnel, money, routes,
                sum("select count(*) from users"),
                sum("select count(*) from users where traveller_verification = 'APPROVED'"),
                sum("select count(*) from trip where status = 'OPEN'"),
                sum("select count(*) from parcel where status = 'OPEN'"));
    }

    private List<Day> daily(String table) {
        LocalDate today = LocalDate.now();
        Map<String, Long> byDay = new LinkedHashMap<>();
        for (int i = 13; i >= 0; i--) {
            byDay.put(today.minusDays(i).toString(), 0L);
        }
        List<Map.Entry<String, Long>> rows = jdbc.query("select cast(created_at as date), count(*) from " + table
                + " where created_at >= ? group by cast(created_at as date)",
                (rs, i) -> Map.entry(rs.getDate(1).toLocalDate().toString(), rs.getLong(2)),
                java.sql.Timestamp.valueOf(today.minusDays(13).atStartOfDay()));
        rows.forEach(e -> byDay.computeIfPresent(e.getKey(), (k, v) -> e.getValue()));
        List<Day> out = new ArrayList<>();
        byDay.forEach((d, c) -> out.add(new Day(d, c)));
        return out;
    }

    private long sum(String sql) {
        Long v = jdbc.queryForObject(sql, Long.class);
        return v == null ? 0 : v;
    }

    private static double pct(long part, long whole) {
        return whole == 0 ? 0 : Math.round(part * 1000.0 / whole) / 10.0;
    }
}
