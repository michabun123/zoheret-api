package com.mnjlabs.zoheret.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.PushSubscription;
import com.mnjlabs.zoheret.repository.AppUserRepository;
import com.mnjlabs.zoheret.repository.PushSubscriptionRepository;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Sends a really encrypted push to a local stand-in for the push service. */
class PushSenderTest {
    private final PushSubscriptionRepository subscriptions = mock(PushSubscriptionRepository.class);
    private final AtomicReference<Headers> headers = new AtomicReference<>();
    private final AtomicReference<byte[]> body = new AtomicReference<>();
    private HttpServer pushService;
    private int answer = 201;

    @BeforeEach
    void start() throws Exception {
        pushService = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        pushService.createContext("/", exchange -> {
            headers.set(exchange.getRequestHeaders());
            body.set(exchange.getRequestBody().readAllBytes());
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        pushService.start();
    }

    @AfterEach
    void stop() {
        pushService.stop(0);
    }

    @Test
    void sendsAnEncryptedAndSignedMessage() throws Exception {
        sender().send(subscription(), Map.of("title", "secret-title"));

        assertThat(headers.get().getFirst("Content-Encoding")).isEqualTo("aes128gcm");
        assertThat(headers.get().getFirst("Authorization")).startsWith("vapid t=");
        assertThat(headers.get().getFirst("TTL")).isEqualTo("86400");
        assertThat(new String(body.get())).isNotEmpty().doesNotContain("secret-title");
        verify(subscriptions, never()).delete(any());
    }

    @Test
    void forgetsSubscriptionsThatHaveEnded() throws Exception {
        answer = 410;
        PushSubscription s = subscription();
        sender().send(s, Map.of("title", "x"));
        verify(subscriptions).delete(s);
    }

    private PushSender sender() throws Exception {
        KeyPair keys = keys();
        AppProperties properties = new AppProperties(ZoneId.of("Asia/Jerusalem"), List.of(),
                new AppProperties.Jwt("x".repeat(32), Duration.ofDays(1)),
                new AppProperties.Push(point(keys), encode(((ECPrivateKey) keys.getPrivate()).getS(), 32), "https://example.com", List.of()),
                null, new AppProperties.RateLimit(1, 1, 1));
        return new PushSender(mock(AppUserRepository.class), subscriptions, new ObjectMapper(), properties);
    }

    private PushSubscription subscription() throws Exception {
        PushSubscription s = new PushSubscription();
        s.setId(UUID.randomUUID());
        s.setEndpoint("http://127.0.0.1:" + pushService.getAddress().getPort() + "/send/1");
        s.setP256dh(point(keys()));
        s.setAuth(Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]));
        return s;
    }

    private static KeyPair keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    private static String point(KeyPair keys) {
        var w = ((ECPublicKey) keys.getPublic()).getW();
        byte[] raw = new byte[65];
        raw[0] = 4;
        System.arraycopy(fixed(w.getAffineX(), 32), 0, raw, 1, 32);
        System.arraycopy(fixed(w.getAffineY(), 32), 0, raw, 33, 32);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    private static String encode(BigInteger n, int size) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(fixed(n, size));
    }

    private static byte[] fixed(BigInteger n, int size) {
        byte[] bytes = n.toByteArray();
        byte[] out = new byte[size];
        int length = Math.min(bytes.length, size);
        System.arraycopy(bytes, bytes.length - length, out, size - length, length);
        return out;
    }
}
