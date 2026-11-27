package com.parcelshare.notification;

import com.parcelshare.common.AppProps;
import com.parcelshare.common.ApiException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends email through Brevo HTTPS or SMTP. Verification reports delivery errors to the signup flow.
 * Other notifications are sent asynchronously.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final AppProps props;

    @Value("${BREVO_API_KEY:}")
    private String brevoApiKey = "";

    private final RestClient brevo = createBrevoClient();

    private static RestClient createBrevoClient() {
        var client = java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().baseUrl("https://api.brevo.com").requestFactory(factory).build();
    }

    public MailService(ObjectProvider<JavaMailSender> sender, AppProps props) {
        this.sender = sender;
        this.props = props;
    }

    public void sendVerification(String to, String body) {
        JavaMailSender mailer = sender.getIfAvailable();
        if (!configured(mailer)) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Verification email is temporarily unavailable.");
        }
        try {
            deliver(mailer, to, "Verify your ParcelShare email", body);
        } catch (Exception e) {
            log.warn("Verification email delivery failed ({})", e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Could not send your verification email. Please try again.");
        }
    }

    @Async
    public void send(String to, String subject, String body) {
        JavaMailSender s = sender.getIfAvailable();
        if (!configured(s)) {
            log.info("[mail not configured] subject={}", subject);
            return;
        }
        try {
            deliver(s, to, subject, body);
        } catch (Exception e) {
            log.warn("Email delivery failed ({})", e.getClass().getSimpleName());
        }
    }

    private boolean configured(JavaMailSender mailer) {
        return !props.mailFrom().isBlank() && (!brevoApiKey.isBlank() || mailer != null);
    }

    private void deliver(JavaMailSender mailer, String to, String subject, String body) {
        if (!brevoApiKey.isBlank()) {
            brevo.post().uri("/v3/smtp/email")
                    .header("api-key", brevoApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sender", Map.of("name", "ParcelShare", "email", props.mailFrom()),
                            "to", List.of(Map.of("email", to)), "subject", subject, "textContent", body))
                    .retrieve().toBodilessEntity();
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(props.mailFrom());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailer.send(message);
    }
}
