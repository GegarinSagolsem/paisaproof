package dev.gegarin.paisaproof.transfer;

import dev.gegarin.paisaproof.common.ApiException;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

public final class IdempotencyKeys {

    public static final String HEADER = "Idempotency-Key";
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private IdempotencyKeys() {}

    public static String require(String key) {
        if (key == null || !VALID.matcher(key).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    HEADER + " must be 8-64 characters: letters, digits, - or _ (a UUID works)");
        }
        return key;
    }
}
