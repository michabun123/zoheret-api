package com.mnjlabs.zoheret;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** The whole API over a real PostgreSQL: registration, search, request, answer, and who sees what. */
@SpringBootTest(properties = {"app.jwt.secret=test-secret-test-secret-test-secret", "app.rate-limit.auth-per-minute=10000",
        "app.rate-limit.writes-per-minute=10000", "app.rate-limit.codes-per-hour=10000", "app.sms.provider=test",
        "app.sms.daily-limit=10000"})
@AutoConfigureMockMvc
@Testcontainers
class ApiFlowTest {
    private static final AtomicInteger PHONES = new AtomicInteger(1_000_000);
    private static final LocalDate SUNDAY = LocalDate.now(ZoneId.of("Asia/Jerusalem"))
            .with(TemporalAdjusters.next(DayOfWeek.SUNDAY));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate database;

    private String cleaner;
    private String client;
    private String cleanerId;
    /** Every test works in its own city, so the tests cannot see each other's cleaning ladies. */
    private String city;

    record Reply(int status, JsonNode body) {
        JsonNode data() {
            return body.get("data");
        }

        String code() {
            return body.path("code").asText();
        }
    }

    @BeforeEach
    void people() throws Exception {
        JsonNode c = register("CLEANER", "Olena");
        cleaner = c.get("token").asText();
        cleanerId = c.at("/user/id").asText();
        client = register("CLIENT", "Dana").get("token").asText();
        city = post("/cities", cleaner, "{\"name\":\"" + letters() + "\"}").data().get("code").asText();
        assertThat(saveProfile(cleaner, 60, 20, true).status()).isEqualTo(200);
    }

    @Test
    void acceptedRequestOpensContactsToBothSides() throws Exception {
        JsonNode sent = ask(SUNDAY, "09:00", "WEEKLY").data();
        String id = sent.get("id").asText();
        assertThat(sent.get("visitTotal").asInt()).isEqualTo(200);
        assertThat(sent.get("contact").isNull()).isTrue();

        Reply before = get("/bookings/" + id, cleaner);
        assertThat(before.body().get("contact").isNull()).isTrue();
        assertThat(before.body().get("location").isNull()).isTrue();
        assertThat(before.body().toString()).doesNotContain("Dana").doesNotContain("Herzl");
        assertThat(get("/notifications", cleaner).body().at("/0/type").asText()).isEqualTo("NEW_REQUEST");

        JsonNode accepted = post("/bookings/" + id + "/accept", cleaner, null).data();
        assertThat(accepted.at("/contact/name").asText()).isEqualTo("Dana");
        assertThat(accepted.at("/contact/phone").asText()).startsWith("+97250");
        assertThat(accepted.at("/location/address").asText()).isEqualTo("Herzl 1");
        assertThat(accepted.at("/location/googleMapsUrl").asText()).startsWith("https://www.google.com/maps/search/?api=1&query=Herzl+1");

        assertThat(get("/notifications/unread-count", client).body().get("unread").asInt()).isEqualTo(1);
        assertThat(get("/bookings/" + id, client).body().at("/contact/preferredMethod").asText()).isEqualTo("WHATSAPP");

        post("/bookings/" + id + "/cancel", client, null);
        JsonNode cancelled = get("/bookings/" + id, cleaner).body();
        assertThat(cancelled.get("contact").isNull()).isTrue();
        assertThat(cancelled.get("location").isNull()).isTrue();
    }

    @Test
    void addressIsAskedForOnlyAfterSheAgrees() throws Exception {
        String path = "/bookings/" + post("/bookings", client, """
                {"cleanerId":"%s","cityCode":"%s","startDate":"%s","startTime":"09:00","durationMinutes":180,"frequency":"ONE_TIME"}"""
                .formatted(cleanerId, city, SUNDAY)).data().get("id").asText();
        String address = "{\"address\":\" Herzl 1, apt 2 \"}";
        assertThat(get(path, client).body().get("addressNeeded").asBoolean()).isFalse();
        assertThat(call(HttpMethod.PUT, path + "/address", client, address).code()).isEqualTo("STATUS_CHANGED");

        JsonNode accepted = post(path + "/accept", cleaner, null).data();
        assertThat(accepted.get("addressNeeded").asBoolean()).isTrue();
        assertThat(accepted.get("location").isNull()).isTrue();
        assertThat(accepted.at("/contact/name").asText()).isEqualTo("Dana");
        JsonNode waiting = get(path, client).body();
        assertThat(waiting.get("addressNeeded").asBoolean()).isTrue();
        assertThat(waiting.at("/contact/phone").asText()).as("her phone does not wait for the address").startsWith("+97250");
        assertThat(waiting.at("/contact/whatsapp").asText()).startsWith("+97250");

        assertThat(call(HttpMethod.PUT, path + "/address", client, "{\"address\":\" \"}").code()).isEqualTo("VALIDATION");
        assertThat(call(HttpMethod.PUT, path + "/address", cleaner, address).status()).isEqualTo(403);
        String stranger = register("CLIENT", "Eve").get("token").asText();
        assertThat(call(HttpMethod.PUT, path + "/address", stranger, address).status()).isEqualTo(404);

        JsonNode saved = call(HttpMethod.PUT, path + "/address", client, address).data();
        assertThat(saved.get("addressNeeded").asBoolean()).isFalse();
        assertThat(saved.at("/contact/phone").asText()).startsWith("+97250");
        assertThat(get(path, cleaner).body().at("/location/address").asText()).isEqualTo("Herzl 1, apt 2");
        assertThat(get("/notifications", cleaner).body().at("/0/type").asText()).isEqualTo("ADDRESS_ADDED");
    }

    @Test
    void waitingRequestCanBeSentAgain() throws Exception {
        String body = """
                {"cleanerId":"%s","cityCode":"%s","startDate":"%s","startTime":"09:00","durationMinutes":%d,"frequency":"ONE_TIME","resend":%s}""";
        String id = post("/bookings", client, body.formatted(cleanerId, city, SUNDAY, 180, true)).data().get("id").asText();
        assertThat(post("/bookings", client, body.formatted(cleanerId, city, SUNDAY, 240, false)).code()).isEqualTo("DUPLICATE_REQUEST");

        Reply again = post("/bookings", client, body.formatted(cleanerId, city, SUNDAY, 240, true));
        assertThat(again.status()).isEqualTo(201);
        assertThat(again.data().get("id").asText()).isEqualTo(id);
        assertThat(get("/bookings", cleaner).body()).hasSize(1);
        assertThat(get("/bookings/" + id, cleaner).body().get("durationMinutes").asInt()).isEqualTo(240);
        assertThat(get("/notifications/unread-count", cleaner).body().get("unread").asInt()).isEqualTo(2);
    }

    @Test
    void bothSidesRateEachOtherAfterTheVisit() throws Exception {
        String id = ask(SUNDAY, "09:00", "WEEKLY").data().get("id").asText();
        String path = "/bookings/" + id;
        assertThat(rate(path, client, 5).code()).as("not agreed").isEqualTo("RATING_NOT_OPEN");
        post(path + "/accept", cleaner, null);
        assertThat(get(path, client).body().get("canRate").asBoolean()).isFalse();
        assertThat(rate(path, client, 5).code()).as("not visited yet").isEqualTo("RATING_NOT_OPEN");

        database.update("update booking set start_date = current_date - 7 where id = ?::uuid", id);
        assertThat(get(path, client).body().get("canRate").asBoolean()).isTrue();
        assertThat(rate(path, client, 0).code()).isEqualTo("VALIDATION");
        assertThat(rate(path, client, 6).code()).isEqualTo("VALIDATION");
        assertThat(rate(path, register("CLIENT", "Eve").get("token").asText(), 1).status()).isEqualTo(404);
        assertThat(rate(path, client, 2).data().get("myRating").asInt()).isEqualTo(2);
        assertThat(rate(path, client, 4).data().get("myRating").asInt()).isEqualTo(4);
        assertThat(rate(path, cleaner, 5).data().at("/otherRating/average").asDouble()).isEqualTo(5.0);

        JsonNode found = get("/cleaners?city=" + city, null).body().at("/0/cleaner/rating");
        assertThat(found.get("average").asDouble()).isEqualTo(4.0);
        assertThat(found.get("count").asInt()).as("a changed rating counts once").isEqualTo(1);
        assertThat(get("/cleaners?minRating=4&city=" + city, null).body()).hasSize(1);
        assertThat(get("/cleaners?minRating=4.5&city=" + city, null).body()).isEmpty();
        assertThat(get("/cleaners?minRating=6&city=" + city, null).code()).isEqualTo("VALIDATION");
        assertThat(get("/me/rating", client).body().get("average").asDouble()).isEqualTo(5.0);
        JsonNode listed = get("/bookings", cleaner).body().get(0);
        assertThat(listed.get("myRating").asInt()).isEqualTo(5);
        assertThat(listed.at("/otherRating/count").asInt()).isEqualTo(1);

        post(path + "/cancel", cleaner, null);
        assertThat(rate(path, client, 1).status()).as("cancelling later does not avoid a rating").isEqualTo(200);
    }

    @Test
    void visitCancelledInAdvanceCannotBeRated() throws Exception {
        String id = ask(SUNDAY, "09:00", "ONE_TIME").data().get("id").asText();
        post("/bookings/" + id + "/accept", cleaner, null);
        post("/bookings/" + id + "/cancel", client, null);
        database.update("update booking set start_date = current_date - 1, updated_at = now() - interval '3 days' where id = ?::uuid", id);
        assertThat(rate("/bookings/" + id, client, 1).code()).isEqualTo("RATING_NOT_OPEN");
    }

    private Reply rate(String path, String who, int stars) throws Exception {
        return call(HttpMethod.PUT, path + "/rating", who, "{\"stars\":" + stars + "}");
    }

    @Test
    void searchRespectsTimeDaysOffVisibilityLanguagesAndBookings() throws Exception {
        String at9 = "&date=" + SUNDAY + "&time=09:00&durationMinutes=180";
        assertThat(found("")).isEqualTo(1);
        assertThat(found(at9)).isEqualTo(1);
        assertThat(found("&languages=RUSSIAN,FRENCH")).isEqualTo(1);
        assertThat(found("&languages=FRENCH")).isZero();
        assertThat(found("&date=" + SUNDAY + "&time=15:00&durationMinutes=180")).isZero();
        assertThat(found("&date=" + SUNDAY.plusDays(1) + "&time=09:00")).isZero();

        post("/me/days-off", cleaner, "{\"day\":\"" + SUNDAY + "\"}");
        assertThat(found(at9)).isZero();
        call(HttpMethod.DELETE, "/me/days-off/" + SUNDAY, cleaner, null);
        assertThat(found(at9)).isEqualTo(1);

        String id = ask(SUNDAY, "09:00", "BIWEEKLY").data().get("id").asText();
        assertThat(found(at9)).as("a waiting request does not block others").isEqualTo(1);
        post("/bookings/" + id + "/accept", cleaner, null);
        assertThat(found(at9)).isZero();
        assertThat(found("&time=09:00&date=" + SUNDAY.plusDays(7))).isEqualTo(1);
        assertThat(found("&time=09:00&date=" + SUNDAY.plusDays(14))).isZero();

        saveProfile(cleaner, 60, 20, false);
        assertThat(found("")).isZero();
        assertThat(get("/cleaners/" + cleanerId, null).status()).isEqualTo(404);
    }

    @Test
    void searchNeverShowsPhones() throws Exception {
        Reply r = get("/cleaners?city=" + city, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().toString()).contains("Olena").doesNotContain("+972").doesNotContain("phone").doesNotContain("whatsapp");
    }

    @Test
    void twoSimultaneousAnswersCannotDoubleBook() throws Exception {
        String other = register("CLIENT", "Yossi").get("token").asText();
        String a = ask(SUNDAY, "09:00", "WEEKLY").data().get("id").asText();
        String b = ask(other, SUNDAY.plusDays(7), "10:00", "ONE_TIME").data().get("id").asText();
        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Callable<Integer>> calls = List.of(
                    () -> post("/bookings/" + a + "/accept", cleaner, null).status(),
                    () -> post("/bookings/" + b + "/accept", cleaner, null).status());
            List<Integer> statuses = new java.util.ArrayList<>();
            for (var f : pool.invokeAll(calls)) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    void clockTimesAreStoredAsEntered() throws Exception {
        String id = ask(SUNDAY, "09:00", "ONE_TIME").data().get("id").asText();
        assertThat(database.queryForObject("select start_time::text || ' ' || start_date from booking where id = ?::uuid",
                String.class, id)).isEqualTo("09:00:00 " + SUNDAY);
        assertThat(database.queryForObject("select abs(extract(epoch from now() - created_at)) < 60 from booking where id = ?::uuid",
                Boolean.class, id)).isTrue();
    }

    @Test
    void priceIsFixedWhenTheRequestIsSent() throws Exception {
        String id = ask(SUNDAY, "09:00", "ONE_TIME").data().get("id").asText();
        saveProfile(cleaner, 90, 50, true);
        assertThat(get("/bookings/" + id, client).body().get("pricePerHour").asInt()).isEqualTo(60);
    }

    @Test
    void refusesWhatMakesNoSense() throws Exception {
        assertThat(ask(SUNDAY.minusDays(14), "09:00", "ONE_TIME").code()).isEqualTo("DATE_IN_PAST");
        assertThat(ask(SUNDAY.plusDays(2), "09:00", "ONE_TIME").code()).isEqualTo("CLEANER_UNAVAILABLE");
        assertThat(ask(SUNDAY, "09:00", "ONE_TIME").status()).isEqualTo(201);
        assertThat(ask(SUNDAY, "09:00", "ONE_TIME").code()).isEqualTo("DUPLICATE_REQUEST");
    }

    @Test
    void strangersAndWrongRolesAreKeptOut() throws Exception {
        String id = ask(SUNDAY, "09:00", "ONE_TIME").data().get("id").asText();
        String stranger = register("CLIENT", "Eve").get("token").asText();
        String otherCleaner = register("CLEANER", "Ira").get("token").asText();
        assertThat(get("/bookings/" + id, stranger).status()).isEqualTo(404);
        assertThat(post("/bookings/" + id + "/cancel", stranger, null).status()).isEqualTo(404);
        assertThat(post("/bookings/" + id + "/accept", otherCleaner, null).status()).isEqualTo(404);
        assertThat(post("/bookings/" + id + "/accept", client, null).status()).isEqualTo(403);
        assertThat(get("/me/cleaner-profile", client).status()).isEqualTo(403);
        assertThat(get("/bookings", null).status()).isEqualTo(401);
        assertThat(get("/me", "not-a-token").status()).isEqualTo(401);
    }

    @Test
    void anAnswerIsFinal() throws Exception {
        String id = ask(SUNDAY, "09:00", "ONE_TIME").data().get("id").asText();
        assertThat(post("/bookings/" + id + "/decline", cleaner, null).status()).isEqualTo(200);
        assertThat(post("/bookings/" + id + "/accept", cleaner, null).code()).isEqualTo("STATUS_CHANGED");
        assertThat(post("/bookings/" + id + "/cancel", client, null).code()).isEqualTo("STATUS_CHANGED");
    }

    @Test
    void calendarShowsRepeatingVisits() throws Exception {
        String id = ask(SUNDAY, "09:00", "WEEKLY").data().get("id").asText();
        post("/bookings/" + id + "/accept", cleaner, null);
        JsonNode calendar = get("/me/calendar?from=" + SUNDAY + "&to=" + SUNDAY.plusDays(20), cleaner).body();
        assertThat(calendar.get("visits")).hasSize(3);
        assertThat(calendar.at("/visits/0/confirmed").asBoolean()).isTrue();
        assertThat(get("/me/calendar?from=2027-01-01&to=2099-01-01", cleaner).status()).isEqualTo(400);
    }

    @Test
    void registrationChecksInput() throws Exception {
        String phone = nextPhone();
        assertThat(registerRaw("CLIENT", "A", phone, "password1").status()).isEqualTo(201);
        assertThat(registerRaw("CLIENT", "A", phone.replace("050", "+972 50-"), "password1").code()).isEqualTo("PHONE_TAKEN");
        assertThat(registerRaw("CLIENT", "A", "12", "password1").code()).isEqualTo("PHONE_INVALID");
        Reply shortPassword = registerRaw("CLIENT", "A", nextPhone(), "abc");
        assertThat(shortPassword.status()).isEqualTo(400);
        assertThat(shortPassword.body().at("/fields/password").isMissingNode()).isFalse();
        assertThat(registerRaw("ADMIN", "A", nextPhone(), "password1").status()).isEqualTo(400);
    }

    @Test
    void tooManyWrongPasswordsLockTheNumber() throws Exception {
        String phone = nextPhone();
        registerRaw("CLIENT", "A", phone, "password1");
        for (int i = 0; i < 10; i++) {
            assertThat(login(phone, "wrong-password").code()).isEqualTo("BAD_CREDENTIALS");
        }
        assertThat(login(phone, "password1").status()).isEqualTo(429);
    }

    @Test
    void registrationNeedsTheCodeFromThatPhone() throws Exception {
        String phone = nextPhone();
        String other = nextPhone();
        assertThat(registerWithCode("CLIENT", "Eve", phone, "password1", "123456").code()).isEqualTo("CODE_WRONG");
        String code = sendCode(phone, "REGISTER").data().get("testCode").asText();
        assertThat(sendCode(phone, "REGISTER").code()).as("no second paid message at once").isEqualTo("RATE_LIMITED");
        assertThat(registerWithCode("CLIENT", "Eve", other, "password1", code).code()).isEqualTo("CODE_WRONG");
        assertThat(registerWithCode("CLIENT", "Eve", phone, "password1", "12").code()).isEqualTo("VALIDATION");
        assertThat(registerWithCode("CLIENT", "Eve", phone, "password1", code).status()).isEqualTo(201);
        assertThat(sendCode(phone, "REGISTER").code()).isEqualTo("PHONE_TAKEN");
    }

    @Test
    void codesCannotBeGuessed() throws Exception {
        String phone = nextPhone();
        String code = sendCode(phone, "REGISTER").data().get("testCode").asText();
        for (int i = 0; i < 5; i++) {
            assertThat(registerWithCode("CLIENT", "Eve", phone, "password1", wrong(code)).code()).isEqualTo("CODE_WRONG");
        }
        assertThat(registerWithCode("CLIENT", "Eve", phone, "password1", code).code()).isEqualTo("CODE_LOCKED");
    }

    @Test
    void passwordResetSignsOutOtherDevices() throws Exception {
        String phone = nextPhone();
        String oldToken = registerRaw("CLIENT", "Dana", phone, "password1").data().get("token").asText();
        assertThat(get("/me", oldToken).status()).isEqualTo(200);
        assertThat(sendCode(nextPhone(), "RESET_PASSWORD").code()).isEqualTo("PHONE_UNKNOWN");

        String code = sendCode(phone, "RESET_PASSWORD").data().get("testCode").asText();
        assertThat(reset(phone, wrong(code), "password2").code()).isEqualTo("CODE_WRONG");
        assertThat(login(phone, "password1").status()).isEqualTo(200);
        Thread.sleep(1100); // the time inside a token has whole seconds
        Reply done = reset(phone, code, "password2");
        assertThat(done.status()).isEqualTo(200);

        assertThat(get("/me", oldToken).status()).isEqualTo(401);
        assertThat(get("/me", done.data().get("token").asText()).status()).isEqualTo(200);
        assertThat(login(phone, "password1").status()).isEqualTo(401);
        assertThat(login(phone, "password2").status()).isEqualTo(200);
        assertThat(reset(phone, code, "password3").code()).as("a code works once").isEqualTo("CODE_WRONG");
    }

    @Test
    void codesGoToIsraeliPhonesOnly() throws Exception {
        assertThat(sendCode("+15551234567", "REGISTER").code()).isEqualTo("PHONE_NOT_SUPPORTED");
        assertThat(get("/auth/settings", null).body().get("smsTestMode").asBoolean()).isTrue();
    }

    @Test
    void citiesCanBeAddedOnlyOnce() throws Exception {
        String name = letters();
        String code = post("/cities", client, "{\"name\":\"" + name + "\"}").data().get("code").asText();
        assertThat(post("/cities", cleaner, "{\"name\":\" " + name.toUpperCase() + " \"}").data().get("code").asText()).isEqualTo(code);
        assertThat(post("/cities", client, "{\"name\":\"ashdod\"}").data().get("code").asText()).isEqualTo("ashdod");
        assertThat(post("/cities", client, "{\"name\":\"<b>x</b>\"}").status()).isEqualTo(400);
        assertThat(post("/cities", null, "{\"name\":\"Somewhere\"}").status()).isEqualTo(401);
    }

    @Test
    void pushAcceptsOnlyRealPushServices() throws Exception {
        String body = "{\"endpoint\":\"%s\",\"p256dh\":\"k\",\"auth\":\"a\"}";
        assertThat(post("/push/subscriptions", client, body.formatted("https://fcm.googleapis.com/fcm/send/1")).status()).isEqualTo(201);
        for (String bad : List.of("http://fcm.googleapis.com/x", "https://localhost/x", "https://evilfcm.googleapis.com.example.com/x",
                "https://fcm.googleapis.com@10.0.0.1/x", "https://fcm.googleapis.com:8443/x")) {
            assertThat(post("/push/subscriptions", client, body.formatted(bad)).status()).as(bad).isEqualTo(400);
        }
    }

    @Test
    void nameMayFollowRegistrationButComesBeforeFirstContact() throws Exception {
        String newClient = register("CLIENT", "").get("token").asText();
        assertThat(ask(newClient, SUNDAY, "09:00", "ONE_TIME").code()).isEqualTo("NAME_MISSING");
        String account = "{\"name\":\"%s\",\"whatsapp\":\"\",\"uiLanguage\":\"RU\"}";
        assertThat(call(HttpMethod.PUT, "/me", newClient, account.formatted("")).status()).isEqualTo(200);
        assertThat(call(HttpMethod.PUT, "/me", newClient, account.formatted("Noa")).data().get("name").asText()).isEqualTo("Noa");
        assertThat(call(HttpMethod.PUT, "/me", newClient, account.formatted(" ")).data().get("name").asText()).isEqualTo("Noa");
        assertThat(ask(newClient, SUNDAY, "09:00", "ONE_TIME").status()).isEqualTo(201);

        String newCleaner = register("CLEANER", "").get("token").asText();
        assertThat(saveProfile(newCleaner, 60, 0, true).code()).isEqualTo("NAME_MISSING");
    }

    @Test
    void phoneCheckTellsNewNumbersFromKnownOnes() throws Exception {
        String known = register("CLIENT", "Noa").get("user").get("phone").asText();
        String body = "{\"phone\":\"%s\"}";
        assertThat(call(HttpMethod.POST, "/auth/phone", null, body.formatted(known)).data().get("registered").asBoolean()).isTrue();
        assertThat(call(HttpMethod.POST, "/auth/phone", null, body.formatted("0" + known.substring(4))).data().get("registered").asBoolean()).isTrue();
        assertThat(call(HttpMethod.POST, "/auth/phone", null, body.formatted("050-0000009")).data().get("registered").asBoolean()).isFalse();
        assertThat(call(HttpMethod.POST, "/auth/phone", null, body.formatted("12")).status()).isEqualTo(400);
        assertThat(call(HttpMethod.POST, "/auth/phone", null, body.formatted("")).status()).isEqualTo(400);
    }

    @Test
    void clientProfileIsSaved() throws Exception {
        String body = """
                {"cityCode":"ashdod","address":"Herzl 1","latitude":31.8,"longitude":34.6,"preferredDay":"SUNDAY",
                 "preferredTime":"09:00","durationMinutes":180,"frequency":"WEEKLY"}""";
        assertThat(call(HttpMethod.PUT, "/me/client-profile", client, body).status()).isEqualTo(200);
        assertThat(get("/me/client-profile", client).body()).isEqualTo(json.readTree(body));
        assertThat(call(HttpMethod.PUT, "/me/client-profile", client, body.replace("ashdod", "atlantis")).code()).isEqualTo("CITY_UNKNOWN");
    }

    @Test
    void healthAndDocsWork() throws Exception {
        assertThat(mvc.perform(MockMvcRequestBuilders.get("/actuator/health/readiness")).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(mvc.perform(MockMvcRequestBuilders.get("/v3/api-docs")).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    // ---- helpers

    private Reply ask(LocalDate date, String time, String frequency) throws Exception {
        return ask(client, date, time, frequency);
    }

    private Reply ask(String who, LocalDate date, String time, String frequency) throws Exception {
        return post("/bookings", who, """
                {"cleanerId":"%s","cityCode":"%s","address":"Herzl 1","startDate":"%s","startTime":"%s",
                 "durationMinutes":180,"frequency":"%s","note":""}""".formatted(cleanerId, city, date, time, frequency));
    }

    private Reply saveProfile(String who, int price, int transport, boolean visible) throws Exception {
        return call(HttpMethod.PUT, "/me/cleaner-profile", who, """
                {"about":"","languages":["RUSSIAN","HEBREW"],"cities":[{"cityCode":"%s","pricePerHour":%d,"transportPrice":%d}],
                 "workDays":[{"dayOfWeek":"SUNDAY","startTime":"08:00","endTime":"16:00"}],"contactMethod":"WHATSAPP",
                 "contactFrom":"09:00","contactTo":"20:00","visible":%s}""".formatted(city, price, transport, visible));
    }

    private int found(String filter) throws Exception {
        return get("/cleaners?city=" + city + filter, null).body().size();
    }

    private JsonNode register(String role, String name) throws Exception {
        return registerRaw(role, name, nextPhone(), "password1").data();
    }

    private Reply registerRaw(String role, String name, String phone, String password) throws Exception {
        Reply sent = sendCode(phone, "REGISTER");
        return registerWithCode(role, name, phone, password, sent.status() == 200 ? sent.data().get("testCode").asText() : "000000");
    }

    private Reply sendCode(String phone, String purpose) throws Exception {
        return post("/auth/codes", null, "{\"phone\":\"%s\",\"purpose\":\"%s\",\"uiLanguage\":\"HE\"}".formatted(phone, purpose));
    }

    private static String wrong(String code) {
        return code.equals("111111") ? "222222" : "111111";
    }

    private Reply reset(String phone, String code, String password) throws Exception {
        return post("/auth/password-reset", null, "{\"phone\":\"%s\",\"code\":\"%s\",\"password\":\"%s\"}".formatted(phone, code, password));
    }

    private Reply registerWithCode(String role, String name, String phone, String password, String code) throws Exception {
        return post("/auth/register", null, """
                {"role":"%s","name":"%s","phone":"%s","whatsapp":"","password":"%s","uiLanguage":"HE","code":"%s"}"""
                .formatted(role, name, phone, password, code));
    }

    private Reply login(String phone, String password) throws Exception {
        return post("/auth/login", null, "{\"phone\":\"%s\",\"password\":\"%s\"}".formatted(phone, password));
    }

    private static String nextPhone() {
        return "050" + PHONES.incrementAndGet();
    }

    private static String letters() {
        StringBuilder s = new StringBuilder("City ");
        for (char c : String.valueOf(PHONES.incrementAndGet()).toCharArray()) {
            s.append((char) ('a' + c - '0'));
        }
        return s.toString();
    }

    private Reply get(String path, String token) throws Exception {
        return call(HttpMethod.GET, path, token, null);
    }

    private Reply post(String path, String token, String body) throws Exception {
        return call(HttpMethod.POST, path, token, body);
    }

    private Reply call(HttpMethod method, String path, String token, String body) throws Exception {
        var request = MockMvcRequestBuilders.request(method, "/api/v1" + path);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        var response = mvc.perform(request).andReturn().getResponse();
        String text = response.getContentAsString(StandardCharsets.UTF_8);
        return new Reply(response.getStatus(), text.isEmpty() ? json.createObjectNode() : json.readTree(text));
    }
}
