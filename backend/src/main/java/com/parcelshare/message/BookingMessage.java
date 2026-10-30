package com.parcelshare.message;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One chat message between the sender and the traveller of a booking. */
@Entity
@Table(name = "booking_message")
@Getter
@Setter
@NoArgsConstructor
public class BookingMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long bookingId;
    private Long senderId;
    private String body;
    private Instant readAt;
    private Instant createdAt = Instant.now();

    public BookingMessage(Long bookingId, Long senderId, String body) {
        this.bookingId = bookingId;
        this.senderId = senderId;
        this.body = body;
    }
}
