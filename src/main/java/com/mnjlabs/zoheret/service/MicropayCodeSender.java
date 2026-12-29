package com.mnjlabs.zoheret.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.zoheret.config.AppProperties;
import com.mnjlabs.zoheret.domain.UiLanguage;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Micropay Verify creates, sends and checks the codes. Documentation: https://site.micropay.co.il/api/otp.php */
@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "micropay")
public class MicropayCodeSender implements CodeSender {
    private static final Logger log = LoggerFactory.getLogger(MicropayCodeSender.class);

    private final AppProperties.Micropay settings;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public MicropayCodeSender(AppProperties properties, ObjectMapper json) {
        this.settings = properties.sms().micropay();
        this.json = json;
        if (settings == null || settings.token() == null || settings.token().isBlank()) {
            throw new IllegalStateException("MICROPAY_TOKEN is required when SMS_PROVIDER is micropay");
        }
    }

    @Override
    public Sent send(String phone, UiLanguage language) {
        Map<String, String> request = request(phone);
        request.put("type", settings.channel());
        request.put("lang", language.name().toLowerCase());
        request.put("codelen", String.valueOf(CODE_LENGTH));
        request.put("minvalid", String.valueOf(VALID_MINUTES));
        request.put("maxtries", String.valueOf(MAX_TRIES));
        request.put("maxsms", "5");
        // Only the newest code works
        request.put("clearcodes", "send");
        if (settings.sender() != null && !settings.sender().isBlank()) {
            request.put("smsfrom", settings.sender());
        }
        JsonNode answer = call(request);
        return switch (answer.path("message").asText()) {
            case "CODE_SENT" -> new Sent("vms".equals(answer.at("/data/channel").asText()) ? Channel.CALL : Channel.SMS, null);
            case "MAX_SENT" -> throw new ApiException(ErrorCode.RATE_LIMITED, "Too many codes were sent, wait a few minutes");
            default -> throw unavailable(answer);
        };
    }

    @Override
    public Check check(String phone, String code) {
        Map<String, String> request = request(phone);
        request.put("code", code);
        JsonNode answer = call(request);
        return switch (answer.path("message").asText()) {
            case "CODE_VALID" -> Check.VALID;
            case "WRONG_CODE" -> Check.WRONG;
            case "MAX_TRIES" -> Check.LOCKED;
            default -> throw unavailable(answer);
        };
    }

    private Map<String, String> request(String phone) {
        Map<String, String> request = new LinkedHashMap<>();
        request.put("token", settings.token());
        request.put("phone", "0" + phone.substring("+972".length()));
        return request;
    }

    private JsonNode call(Map<String, String> body) {
        try {
            HttpRequest request = HttpRequest.newBuilder(settings.url()).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("HTTP status " + response.statusCode());
            }
            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException e) {
            // Only the type: the text of a JSON error may quote the answer
            log.error("Micropay cannot be reached: {}", e.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private static ApiException unavailable(JsonNode answer) {
        log.error("Micropay refused the request: {} {}", answer.path("message").asText(), answer.at("/data/description").asText());
        return unavailable();
    }

    private static ApiException unavailable() {
        return new ApiException(ErrorCode.SMS_UNAVAILABLE, "The code could not be sent or checked, try again later");
    }
}
