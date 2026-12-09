package dev.gegarin.paisaproof.it;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** A tiny HTTP client for the API, so tests read like the calls a real client makes. */
public class Api {

    static final String ADMIN = "admin";
    static final String ADMIN_PASSWORD = "admin-test-password";
    private static final AtomicInteger SEQ = new AtomicInteger();

    private final HttpClient http = HttpClient.newHttpClient();
    private final String base;

    Api(int port) {
        this.base = "http://localhost:" + port;
    }

    public record Response(int status, String body, String replayed) {
        <T> T json(String path) { return JsonPath.read(body, path); }
        long longAt(String path) { return ((Number) JsonPath.read(body, path)).longValue(); }
    }

    /** A user with one funded account. */
    public record Customer(String token, long accountId, String handle) {}

    static String unique(String prefix) {
        return prefix + SEQ.incrementAndGet() + UUID.randomUUID().toString().substring(0, 6);
    }

    static String newKey() {
        return UUID.randomUUID().toString();
    }

    Response call(String method, String path, String token, String idempotencyKey, String json) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json))
                .header("Content-Type", "application/json");
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (idempotencyKey != null) b.header("Idempotency-Key", idempotencyKey);
        try {
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(r.statusCode(), r.body(), r.headers().firstValue("Idempotent-Replayed").orElse(null));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Response register(String username, String password) {
        return call("POST", "/api/auth/register", null, null,
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    Response login(String username, String password) {
        return call("POST", "/api/auth/login", null, null,
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    String token(String username, String password) {
        Response r = login(username, password);
        if (r.status() != 200) throw new IllegalStateException("login failed: " + r);
        return r.json("$.accessToken");
    }

    String adminToken() {
        return token(ADMIN, ADMIN_PASSWORD);
    }

    Response openAccount(String token, String handle) {
        return call("POST", "/api/accounts", token, null,
                "{\"handle\":\"%s\",\"displayName\":\"%s\"}".formatted(handle, handle));
    }

    Response deposit(String adminToken, String key, String toHandle, long paise) {
        return call("POST", "/api/admin/deposits", adminToken, key,
                "{\"toUpiHandle\":\"%s\",\"amountPaise\":%d,\"note\":\"cash\"}".formatted(toHandle, paise));
    }

    Response transfer(String token, String key, long fromAccountId, String toHandle, long paise) {
        return call("POST", "/api/transfers", token, key,
                "{\"fromAccountId\":%d,\"toUpiHandle\":\"%s\",\"amountPaise\":%d,\"note\":\"test\"}"
                        .formatted(fromAccountId, toHandle, paise));
    }

    long balance(String token, long accountId) {
        return call("GET", "/api/accounts/" + accountId, token, null, null).longAt("$.balancePaise");
    }

    /** Registers a user, opens an account and (if paise > 0) funds it with an admin deposit. */
    Customer customer(long paise) {
        String name = unique("u");
        String password = "password-" + name;
        register(name, password);
        String token = token(name, password);
        String handle = name.replace("_", ".");
        long id = openAccount(token, handle).longAt("$.id");
        if (paise > 0) {
            Response d = deposit(adminToken(), newKey(), handle + "@paisaproof", paise);
            if (d.status() != 201) throw new IllegalStateException("deposit failed: " + d);
        }
        return new Customer(token, id, handle + "@paisaproof");
    }
}
