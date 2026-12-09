package dev.gegarin.paisaproof.transfer;

/** @param replayed true when this is the stored outcome of an earlier request with the same idempotency key */
public record TransferResult(Transfer transfer, boolean replayed) {}
