package com.mnjlabs.zoheret.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.UiLanguage;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Talks to a local stand-in that answers as Micropay's documentation describes. */
class MicropayCodeSenderTest {
    private static final String PHONE = "+972501234567";

    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<JsonNode> received = new AtomicReference<>();
    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer micropay;
    private String answer;
    private int status = 200;

    @BeforeEach
    void start() throws Exception {
        micropay = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        micropay.createContext("/", exchange -> {
            calls.incrementAndGet();
            received.set(json.readTree(exchange.getRequestBody()));
            byte[] body = answer.getBytes();
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        micropay.start();
    }

    @AfterEach
    void stop() {
        micropay.stop(0);
    }

    @Test
    void sendsWhatTheDocumentationAsksFor() {
        answer = "{\"status\":1,\"message\":\"CODE_SENT\",\"data\":{\"remoteIP\":\"203.0.113.10\",\"channel\":\"sms\"}}";
        assertThat(sender("secret").send(PHONE, UiLanguage.RU)).isEqualTo(new CodeSender.Sent(CodeSender.Channel.SMS, null));
        JsonNode r = received.get();
        assertThat(r.get("token").asText()).isEqualTo("secret");
        assertThat(r.get("phone").asText()).isEqualTo("0501234567");
        assertThat(r.get("type").asText()).isEqualTo("auto");
        assertThat(r.get("lang").asText()).isEqualTo("ru");
        assertThat(r.get("codelen").asText()).isEqualTo("6");
        assertThat(r.get("clearcodes").asText()).isEqualTo("send");
        assertThat(r.get("smsfrom").asText()).isEqualTo("OrderClean");
        assertThat(r.has("code")).isFalse();
    }

    @Test
    void reportsACallToAKosherPhone() {
        answer = "{\"status\":1,\"message\":\"CODE_SENT\",\"data\":{\"channel\":\"vms\"}}";
        assertThat(sender("secret").send(PHONE, UiLanguage.HE).channel()).isEqualTo(CodeSender.Channel.CALL);
    }

    @Test
    void understandsEveryCheckAnswer() {
        answer = "{\"status\":1,\"message\":\"CODE_VALID\",\"data\":{}}";
        assertThat(sender("secret").check(PHONE, "123456")).isEqualTo(CodeSender.Check.VALID);
        assertThat(received.get().size()).as("token, phone and code only").isEqualTo(3);
        answer = "{\"status\":1,\"message\":\"WRONG_CODE\",\"data\":{\"triesLeft\":4}}";
        assertThat(sender("secret").check(PHONE, "123456")).isEqualTo(CodeSender.Check.WRONG);
        answer = "{\"status\":1,\"message\":\"MAX_TRIES\",\"data\":{}}";
        assertThat(sender("secret").check(PHONE, "123456")).isEqualTo(CodeSender.Check.LOCKED);
    }

    @Test
    void anythingUnexpectedNeverCountsAsValid() {
        for (String odd : List.of("{\"status\":0,\"message\":\"ERROR\",\"data\":{\"description\":\"token\"}}", "{}", "<html>", "")) {
            answer = odd;
            assertThatThrownBy(() -> sender("secret").check(PHONE, "123456")).as(odd).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.code()).isEqualTo(ErrorCode.SMS_UNAVAILABLE));
        }
        status = 500;
        answer = "{\"status\":1,\"message\":\"CODE_VALID\"}";
        assertThatThrownBy(() -> sender("secret").check(PHONE, "123456")).isInstanceOf(ApiException.class);
    }

    @Test
    void refusesToStartWithoutAToken() {
        assertThatThrownBy(() -> sender(" ")).hasMessageContaining("MICROPAY_TOKEN");
    }

    @Test
    void aFailedMessageMayBeRetriedAtOnceButTheDailyLimitHolds() {
        PhoneCodeService codes = new PhoneCodeService(sender("secret"), properties("secret"), Clock.system(ZoneId.of("Asia/Jerusalem")));
        answer = "{\"status\":0,\"message\":\"ERROR\",\"data\":{}}";
        assertThatThrownBy(() -> codes.send(PHONE, UiLanguage.HE)).isInstanceOf(ApiException.class);
        answer = "{\"status\":1,\"message\":\"CODE_SENT\",\"data\":{\"channel\":\"sms\"}}";
        codes.send(PHONE, UiLanguage.HE);
        assertThatThrownBy(() -> codes.send("+972501234568", UiLanguage.HE)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.SMS_UNAVAILABLE));
        assertThat(calls.get()).isEqualTo(2);
    }

    private MicropayCodeSender sender(String token) {
        return new MicropayCodeSender(properties(token), json);
    }

    private AppProperties properties(String token) {
        URI url = URI.create("http://127.0.0.1:" + micropay.getAddress().getPort() + "/extApi/sendOtp.php");
        return new AppProperties(ZoneId.of("Asia/Jerusalem"), List.of(), null, null,
                new AppProperties.Sms("micropay", 2, new AppProperties.Micropay(token, "OrderClean", url, "auto")), null);
    }
}
