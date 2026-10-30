package com.parcelshare.message;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MessageRepository extends JpaRepository<BookingMessage, Long> {

    List<BookingMessage> findTop200ByBookingIdOrderByIdDesc(Long bookingId);

    List<BookingMessage> findTop500BySenderIdOrderByIdDesc(Long senderId);

    boolean existsByBookingIdAndSenderIdAndReadAtIsNull(Long bookingId, Long senderId);

    @Modifying
    @Query("update BookingMessage m set m.readAt = :now where m.bookingId = :bookingId and m.senderId <> :userId and m.readAt is null")
    int markRead(Long bookingId, Long userId, Instant now);

    /** Unread messages per booking for one user: [bookingId, count]. */
    @Query("select m.bookingId, count(m) from BookingMessage m where m.readAt is null and m.senderId <> :uid "
            + "and m.bookingId in (select b.id from Booking b where b.parcel.sender.id = :uid or b.trip.traveller.id = :uid) "
            + "group by m.bookingId")
    List<Object[]> unreadByBooking(Long uid);

    @Modifying
    @Query("delete from BookingMessage m where m.senderId = :uid")
    int deleteBySender(Long uid);
}
