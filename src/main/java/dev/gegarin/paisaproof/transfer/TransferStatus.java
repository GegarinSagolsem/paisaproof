package dev.gegarin.paisaproof.transfer;

/** REJECTED transfers are stored too, so retrying the same request gets the same answer. */
public enum TransferStatus { COMPLETED, REJECTED }
