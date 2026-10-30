package com.parcelshare.message;

import com.parcelshare.booking.Booking;
import com.parcelshare.booking.BookingRepository;
import com.parcelshare.booking.BookingStatus;
import com.parcelshare.common.ApiException;
import com.parcelshare.identity.AppUser;
import com.parcelshare.identity.AuthUser;
import com.parcelshare.identity.UserRepository;
import com.parcelshare.notification.NotificationService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Chat between the two people on a booking. Only they (and, read-only, an admin handling a dispute) can see it. */
@Service
@RequiredArgsConstructor
public class MessageService {

    public record MessageView(Long id, Long senderId, boolean mine, String senderName, String body, Instant createdAt, boolean read) {
    }

    private final MessageRepository repo;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final NotificationService notifications;

    @Transactional
    public List<MessageView> list(AuthUser me, Long bookingId) {
        Booking b = party(me, bookingId);
        if (!me.isAdmin()) {
            repo.markRead(bookingId, me.id(), Instant.now());
        }
        List<BookingMessage> msgs = new ArrayList<>(repo.findTop200ByBookingIdOrderByIdDesc(bookingId));
        Collections.reverse(msgs);
        Map<Long, String> names = new HashMap<>();
        names.put(b.senderId(), first(b.getParcel().getSender()));
        names.put(b.travellerId(), first(b.getTrip().getTraveller()));
        return msgs.stream().map(m -> new MessageView(m.getId(), m.getSenderId(), m.getSenderId().equals(me.id()),
                names.getOrDefault(m.getSenderId(), "A user"), m.getBody(), m.getCreatedAt(), m.getReadAt() != null)).toList();
    }

    @Transactional
    public MessageView send(AuthUser me, Long bookingId, String body) {
        Booking b = party(me, bookingId);
        if (!b.senderId().equals(me.id()) && !b.travellerId().equals(me.id())) {
            throw ApiException.forbidden("Admins can read a conversation but not write in it");
        }
        if (b.getStatus() == BookingStatus.REJECTED || b.getStatus() == BookingStatus.CANCELLED) {
            throw ApiException.conflict("This booking is closed, so the conversation is closed too");
        }
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) {
            throw ApiException.bad("Write a message first");
        }
        if (text.length() > 1000) {
            throw ApiException.bad("Messages can be up to 1000 characters");
        }
        // One notification (and email) per burst: if my earlier message is still unread, the other person was already told.
        boolean alreadyTold = repo.existsByBookingIdAndSenderIdAndReadAtIsNull(bookingId, me.id());
        BookingMessage saved = repo.save(new BookingMessage(bookingId, me.id(), text));
        AppUser self = users.findById(me.id()).orElseThrow();
        if (!alreadyTold) {
            AppUser other = users.findById(me.id().equals(b.senderId()) ? b.travellerId() : b.senderId()).orElseThrow();
            notifications.notify(other, "MESSAGE", "New message from " + first(self),
                    first(self) + ": " + (text.length() > 120 ? text.substring(0, 120) + "..." : text), "/bookings/" + bookingId);
        }
        return new MessageView(saved.getId(), me.id(), true, first(self), text, saved.getCreatedAt(), false);
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> unread(Long userId) {
        Map<Long, Long> out = new HashMap<>();
        for (Object[] row : repo.unreadByBooking(userId)) {
            out.put((Long) row[0], (Long) row[1]);
        }
        return out;
    }

    private Booking party(AuthUser me, Long bookingId) {
        Booking b = bookings.findById(bookingId).orElseThrow(() -> ApiException.notFound("Booking not found"));
        if (!me.isAdmin() && !b.senderId().equals(me.id()) && !b.travellerId().equals(me.id())) {
            throw ApiException.forbidden("Not your booking");
        }
        return b;
    }

    private static String first(AppUser u) {
        String n = u.getFullName() == null ? "" : u.getFullName().trim();
        return n.isEmpty() ? "A user" : n.split(" ")[0];
    }
}
