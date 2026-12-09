package dev.gegarin.paisaproof.account;

import dev.gegarin.paisaproof.common.Paise;
import java.time.Instant;

public record AccountView(Long id, String upiHandle, String displayName, AccountStatus status,
                          long balancePaise, String balance, Instant createdAt) {

    public static AccountView of(Account a) {
        return new AccountView(a.getId(), a.getUpiHandle(), a.getDisplayName(), a.getStatus(),
                a.getBalancePaise(), Paise.format(a.getBalancePaise()), a.getCreatedAt());
    }
}
