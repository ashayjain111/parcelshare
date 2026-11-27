package com.parcelshare.identity;

import com.parcelshare.common.ApiException;
import com.parcelshare.common.AppProps;
import com.parcelshare.notification.MailService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    public record RegisterRequest(@NotBlank @Email String email,
                                  @NotBlank @Size(min = 8, max = 72) String password,
                                  @NotBlank @Size(max = 120) String fullName,
                                  @Size(max = 20) String phone) {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record AuthResponse(String token, UserDto user) {
    }

    public record VerifyRequest(@NotBlank @Size(max = 64) String token) {
    }

    public record ForgotRequest(@NotBlank @Email String email) {
    }

    public record ResetRequest(@NotBlank String token, @NotBlank @Size(min = 8, max = 72) String password) {
    }

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AppProps props;
    private final MailService mail;

    @PostMapping("/register")
    @Transactional
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        boolean verificationRequired = EmailAccess.required(props);
        if (verificationRequired && !EmailAccess.isGmail(email)) {
            throw ApiException.bad("Use a Gmail address ending in @gmail.com.");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        AppUser u = new AppUser();
        u.setEmail(email);
        u.setFullName(req.fullName().trim());
        u.setPhone(req.phone());
        u.setPasswordHash(encoder.encode(req.password()));
        u.setEmailVerified(!verificationRequired);
        users.save(u);
        if (verificationRequired) {
            sendVerification(u);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new AuthResponse(verificationRequired ? null : jwt.issue(u), UserDto.of(u)));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        AppUser u = authenticate(req, users.findByEmailIgnoreCase(req.email().trim()));
        if (!EmailAccess.canSignIn(u, props)) {
            if (!EmailAccess.isGmail(u.getEmail())) {
                throw ApiException.forbidden("ParcelShare requires an account with a Gmail address.");
            }
            throw ApiException.forbidden("Verify your Gmail inbox before signing in. You can resend the verification link below.");
        }
        return new AuthResponse(jwt.issue(u), UserDto.of(u));
    }

    @PostMapping("/resend-verification")
    @Transactional
    public Map<String, String> resendVerification(@Valid @RequestBody LoginRequest req) {
        AppUser u = authenticate(req, users.findForVerification(req.email().trim()));
        if (!EmailAccess.canSignIn(u, props) && EmailAccess.isGmail(u.getEmail())) {
            sendVerification(u);
        }
        return Map.of("status", "If this Gmail address needs verification, a fresh link is on its way.");
    }

    private AppUser authenticate(LoginRequest req, java.util.Optional<AppUser> account) {
        AppUser u = account
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (u.getStatus() != AppUser.Status.ACTIVE) {
            throw ApiException.forbidden("This account is suspended");
        }
        return u;
    }

    private void sendVerification(AppUser user) {
        // Keep a recently sent link valid if the user clicks resend again immediately.
        if (user.getVerifyExpiresAt() != null
                && user.getVerifyExpiresAt().isAfter(Instant.now().plus(1439, ChronoUnit.MINUTES))) {
            return;
        }
        String token = Tokens.random();
        user.setEmailVerified(false);
        user.setVerifyToken(Tokens.sha256(token));
        user.setVerifyExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));
        String link = props.frontendUrl() + "/verify?token=" + token;
        mail.sendVerification(user.getEmail(), "Welcome to ParcelShare. Confirm your Gmail address within 24 hours:\n"
                + link + "\n\nIf you did not sign up, you can ignore this message.");
    }

    /**
     * Always answers the same way, whether or not the address exists, so the endpoint cannot be used to discover
     * who has an account. The emailed link is single-use and valid for one hour; only its hash is stored.
     */
    @PostMapping("/forgot")
    @Transactional
    public Map<String, String> forgot(@Valid @RequestBody ForgotRequest req) {
        users.findByEmailIgnoreCase(req.email().trim()).filter(u -> u.getStatus() == AppUser.Status.ACTIVE).ifPresent(u -> {
            String token = Tokens.random();
            u.setResetTokenHash(Tokens.sha256(token));
            u.setResetExpiresAt(java.time.Instant.now().plus(1, java.time.temporal.ChronoUnit.HOURS));
            String link = props.frontendUrl() + "/reset?token=" + token;
            mail.send(u.getEmail(), "Reset your ParcelShare password",
                    "Hi " + u.getFullName() + ",\n\nUse this link to choose a new password (valid for 1 hour):\n" + link
                            + "\n\nIf you did not ask for this, you can ignore this message. Your password has not changed.");
        });
        return Map.of("status", "If that address has an account, a reset link is on its way.");
    }

    @PostMapping("/reset")
    @Transactional
    public Map<String, String> reset(@Valid @RequestBody ResetRequest req) {
        AppUser u = users.findByResetTokenHash(Tokens.sha256(req.token()))
                .filter(x -> x.getResetExpiresAt() != null && x.getResetExpiresAt().isAfter(java.time.Instant.now()))
                .orElseThrow(() -> ApiException.bad("This reset link is invalid or has expired"));
        u.setPasswordHash(encoder.encode(req.password()));
        u.setResetTokenHash(null);
        u.setResetExpiresAt(null);
        u.setTokenVersion(u.getTokenVersion() + 1);
        return Map.of("status", "Password updated. You can log in now.");
    }

    @PostMapping("/verify")
    @Transactional
    public Map<String, String> verify(@Valid @RequestBody VerifyRequest req) {
        AppUser u = users.findByVerifyToken(Tokens.sha256(req.token()))
                .filter(user -> user.getStatus() == AppUser.Status.ACTIVE && EmailAccess.isGmail(user.getEmail()))
                .filter(user -> user.getVerifyExpiresAt() != null && user.getVerifyExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.bad("This verification link is invalid or has expired."));
        u.setEmailVerified(true);
        u.setVerifyToken(null);
        u.setVerifyExpiresAt(null);
        return Map.of("status", "verified");
    }
}
