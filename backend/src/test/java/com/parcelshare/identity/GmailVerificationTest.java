package com.parcelshare.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.parcelshare.notification.MailService;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:gmail;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "parcelshare.allow-dev-defaults=true",
        "parcelshare.require-email-verification=true"
})
class GmailVerificationTest {
    @Autowired
    TestRestTemplate http;

    @MockitoBean
    MailService mail;

    @Test
    void gmailInboxMustBeVerifiedBeforeLogin() {
        String gmail = "parcelshare.test@gmail.com";
        String password = "test-password";
        assertEquals(HttpStatus.BAD_REQUEST, http.postForEntity("/auth/register",
                Map.of("email", "parcelshare.test@example.com", "password", password, "fullName", "Demo User"),
                Map.class).getStatusCode());

        var registration = http.postForEntity("/auth/register",
                Map.of("email", gmail, "password", password, "fullName", "Demo User"), Map.class);
        assertEquals(HttpStatus.CREATED, registration.getStatusCode());
        assertNull(registration.getBody().get("token"));

        var login = Map.of("email", gmail, "password", password);
        assertEquals(HttpStatus.FORBIDDEN, http.postForEntity("/auth/login", login, Map.class).getStatusCode());

        var body = ArgumentCaptor.forClass(String.class);
        verify(mail).sendVerification(eq(gmail), body.capture());
        var token = Pattern.compile("token=([a-f0-9]{64})").matcher(body.getValue());
        org.junit.jupiter.api.Assertions.assertTrue(token.find());
        var confirmation = Map.of("token", token.group(1));
        assertEquals(HttpStatus.OK, http.postForEntity("/auth/verify", confirmation, Map.class).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, http.postForEntity("/auth/verify", confirmation, Map.class).getStatusCode());
        assertEquals(HttpStatus.OK, http.postForEntity("/auth/login", login, Map.class).getStatusCode());
    }
}
