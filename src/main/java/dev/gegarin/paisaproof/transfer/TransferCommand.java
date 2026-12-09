package dev.gegarin.paisaproof.transfer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * A validated request to move money. {@code requestHash} fingerprints what was asked for, so a reused
 * idempotency key with a different body is caught instead of silently returning the old result.
 *
 * @param fromTreasury true for admin deposits, which are paid out of the SYSTEM treasury account
 */
public record TransferCommand(long requestedBy, String idempotencyKey, Long fromAccountId, String toUpiHandle,
                              long amountPaise, String note, boolean fromTreasury, String requestHash) {

    public static TransferCommand of(long requestedBy, String idempotencyKey, Long fromAccountId,
                                     String toUpiHandle, long amountPaise, String note, boolean fromTreasury) {
        String canonical = String.join("\u001f", String.valueOf(fromAccountId), toUpiHandle,
                Long.toString(amountPaise), note == null ? "" : note, Boolean.toString(fromTreasury));
        return new TransferCommand(requestedBy, idempotencyKey, fromAccountId, toUpiHandle, amountPaise, note,
                fromTreasury, sha256(canonical));
    }

    static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
