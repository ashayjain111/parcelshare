package com.parcelshare.message;

import com.parcelshare.identity.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MessageController {

    public record SendRequest(@NotBlank @Size(max = 1000) String body) {
    }

    private final MessageService service;

    @GetMapping("/bookings/{id}/messages")
    public List<MessageService.MessageView> list(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.list(me, id);
    }

    @PostMapping("/bookings/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageService.MessageView send(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                           @Valid @RequestBody SendRequest req) {
        return service.send(me, id, req.body());
    }

    /** Unread message counts per booking id, for the badges on the bookings list. */
    @GetMapping("/messages/unread")
    public Map<Long, Long> unread(@AuthenticationPrincipal AuthUser me) {
        return service.unread(me.id());
    }
}
