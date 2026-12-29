package com.mnjlabs.zoheret.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.AppUser;
import com.mnjlabs.zoheret.domain.PushSubscription;
import com.mnjlabs.zoheret.repository.AppUserRepository;
import com.mnjlabs.zoheret.repository.PushSubscriptionRepository;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.util.EntityUtils;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;

/** Sends encrypted Web Push messages. Best effort: the notification itself is already saved. */
@Component
public class PushSender {
    private static final Logger log = LoggerFactory.getLogger(PushSender.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int KEEP_FOR_SECONDS = 24 * 60 * 60;

    private final AppUserRepository users;
    private final PushSubscriptionRepository subscriptions;
    private final ObjectMapper json;
    private final PushService encryptor;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public PushSender(AppUserRepository users, PushSubscriptionRepository subscriptions, ObjectMapper json,
                      AppProperties properties) throws GeneralSecurityException {
        this.users = users;
        this.subscriptions = subscriptions;
        this.json = json;
        AppProperties.Push push = properties.push();
        if (push.enabled()) {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(new BouncyCastleProvider());
            }
            this.encryptor = new PushService(push.publicKey(), push.privateKey(), push.subject());
        } else {
            this.encryptor = null;
            log.warn("VAPID keys are not set: phone notifications are off, notifications appear only inside the app");
        }
    }

    @Async
    @TransactionalEventListener
    public void onNotification(NotificationService.NotificationCreated event) {
        if (encryptor == null) {
            return;
        }
        AppUser user = users.findById(event.userId()).orElse(null);
        if (user == null) {
            return;
        }
        PushTexts.Text text = PushTexts.of(event.type(), user.getUiLanguage());
        for (PushSubscription s : subscriptions.findByUserId(user.getId())) {
            send(s, Map.of("title", text.title(), "body", text.body(), "url", "/bookings/" + event.bookingId(),
                    "lang", user.getUiLanguage().name().toLowerCase()));
        }
    }

    void send(PushSubscription s, Map<String, String> payload) {
        try {
            HttpResponse<Void> response = http.send(encrypted(s, payload), HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status == 404 || status == 410) {
                subscriptions.delete(s);
                log.info("Push subscription {} has ended and was removed", s.getId());
            } else if (status >= 300) {
                log.warn("Push service answered {} for subscription {}", status, s.getId());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Push to subscription {} failed: {}", s.getId(), e.toString());
        }
    }

    /** The library encrypts and signs; the JDK client sends, because the library offers no timeouts. */
    private HttpRequest encrypted(PushSubscription s, Map<String, String> payload) throws Exception {
        HttpPost post = encryptor.preparePost(new Notification(s.getEndpoint(), s.getP256dh(), s.getAuth(),
                json.writeValueAsBytes(payload), KEEP_FOR_SECONDS), Encoding.AES128GCM);
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(s.getEndpoint())).timeout(TIMEOUT)
                .POST(HttpRequest.BodyPublishers.ofByteArray(EntityUtils.toByteArray(post.getEntity())));
        Arrays.stream(post.getAllHeaders()).forEach(h -> request.header(h.getName(), h.getValue()));
        return request.build();
    }
}
