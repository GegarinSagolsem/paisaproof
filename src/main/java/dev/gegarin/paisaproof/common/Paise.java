package dev.gegarin.paisaproof.common;

/** Money helpers. Amounts are whole paise in a long, so there is no rounding anywhere. */
public final class Paise {

    /** UPI's standard per-transaction limit: Rs 1,00,000. */
    public static final long PER_TRANSFER_LIMIT = 1_00_000_00L;

    private Paise() {}

    public static String format(long paise) {
        String sign = paise < 0 ? "-" : "";
        long abs = Math.abs(paise);
        return String.format("%sRs %d.%02d", sign, abs / 100, abs % 100);
    }
}
