package dev.gegarin.paisaproof.it;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gegarin.paisaproof.it.Api.Customer;
import dev.gegarin.paisaproof.it.Api.Response;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

@IntegrationTest
class TransferApiIT {

    @Value("${local.server.port}") int port;
    Api api;

    @BeforeEach
    void setUp() {
        api = new Api(port);
    }

    @Test
    void customerPaysAnotherCustomerAndBothStatementsShowIt() {
        Customer asha = api.customer(100_000);
        Customer ravi = api.customer(0);

        Response r = api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 25_050);

        assertThat(r.status()).isEqualTo(201);
        assertThat(r.<String>json("$.status")).isEqualTo("COMPLETED");
        assertThat(r.<String>json("$.amount")).isEqualTo("Rs 250.50");
        assertThat(api.balance(asha.token(), asha.accountId())).isEqualTo(74_950);
        assertThat(api.balance(ravi.token(), ravi.accountId())).isEqualTo(25_050);

        Response statement = api.call("GET", "/api/accounts/" + ravi.accountId() + "/statement", ravi.token(), null, null);
        assertThat(statement.<List<String>>json("$[*].direction")).containsExactly("CREDIT");
        assertThat(statement.longAt("$[0].balanceAfterPaise")).isEqualTo(25_050);

        long transferId = r.longAt("$.id");
        assertThat(api.call("GET", "/api/transfers/" + transferId, ravi.token(), null, null).status()).isEqualTo(200);
        Customer stranger = api.customer(0);
        assertThat(api.call("GET", "/api/transfers/" + transferId, stranger.token(), null, null).status()).isEqualTo(404);
        assertThat(api.call("GET", "/api/accounts/" + asha.accountId(), stranger.token(), null, null).status()).isEqualTo(404);
    }

    @Test
    void retryWithTheSameKeyReturnsTheSameTransferAndMovesMoneyOnce() {
        Customer asha = api.customer(10_000);
        Customer ravi = api.customer(0);
        String key = Api.newKey();

        Response first = api.transfer(asha.token(), key, asha.accountId(), ravi.handle(), 4_000);
        Response retry = api.transfer(asha.token(), key, asha.accountId(), ravi.handle(), 4_000);

        assertThat(first.status()).isEqualTo(201);
        assertThat(first.replayed()).isEqualTo("false");
        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.replayed()).isEqualTo("true");
        assertThat(retry.longAt("$.id")).isEqualTo(first.longAt("$.id"));
        assertThat(api.balance(asha.token(), asha.accountId())).isEqualTo(6_000);
        assertThat(api.balance(ravi.token(), ravi.accountId())).isEqualTo(4_000);
    }

    @Test
    void reusingAKeyForADifferentPaymentIsRefused() {
        Customer asha = api.customer(10_000);
        Customer ravi = api.customer(0);
        String key = Api.newKey();
        api.transfer(asha.token(), key, asha.accountId(), ravi.handle(), 1_000);

        Response r = api.transfer(asha.token(), key, asha.accountId(), ravi.handle(), 9_000);

        assertThat(r.status()).isEqualTo(409);
        assertThat(r.<String>json("$.code")).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(api.balance(asha.token(), asha.accountId())).isEqualTo(9_000);
    }

    @Test
    void idempotencyKeysAreScopedPerUser() {
        Customer asha = api.customer(10_000);
        Customer ravi = api.customer(10_000);
        Customer meera = api.customer(0);
        String sharedKey = Api.newKey();

        assertThat(api.transfer(asha.token(), sharedKey, asha.accountId(), meera.handle(), 100).status()).isEqualTo(201);
        assertThat(api.transfer(ravi.token(), sharedKey, ravi.accountId(), meera.handle(), 100).status()).isEqualTo(201);
        assertThat(api.balance(meera.token(), meera.accountId())).isEqualTo(200);
    }

    @Test
    void insufficientFundsIsRejectedAndTheRetryGetsTheSameAnswer() {
        Customer asha = api.customer(1_000);
        Customer ravi = api.customer(0);
        String key = Api.newKey();

        Response r = api.transfer(asha.token(), key, asha.accountId(), ravi.handle(), 1_001);
        Response retry = api.transfer(asha.token(), key, asha.accountId(), ravi.handle(), 1_001);

        assertThat(r.status()).isEqualTo(422);
        assertThat(r.<String>json("$.status")).isEqualTo("REJECTED");
        assertThat(r.<String>json("$.rejectReason")).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(retry.status()).isEqualTo(422);
        assertThat(retry.longAt("$.id")).isEqualTo(r.longAt("$.id"));
        assertThat(api.balance(asha.token(), asha.accountId())).isEqualTo(1_000);
    }

    @Test
    void cannotSpendFromAnotherUsersAccount() {
        Customer asha = api.customer(10_000);
        Customer thief = api.customer(0);

        Response r = api.transfer(thief.token(), Api.newKey(), asha.accountId(), thief.handle(), 5_000);

        assertThat(r.status()).isEqualTo(404);
        assertThat(api.balance(asha.token(), asha.accountId())).isEqualTo(10_000);
    }

    @Test
    void badRequestsAreRefusedBeforeAnyMoneyMoves() {
        Customer asha = api.customer(10_000);
        Customer ravi = api.customer(0);

        Response overLimit = api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 1_00_000_01L);
        Response zero = api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 0);
        Response noKey = api.transfer(asha.token(), null, asha.accountId(), ravi.handle(), 100);
        Response badKey = api.transfer(asha.token(), "short", asha.accountId(), ravi.handle(), 100);
        Response unknown = api.transfer(asha.token(), Api.newKey(), asha.accountId(), "ghost@paisaproof", 100);
        Response self = api.transfer(asha.token(), Api.newKey(), asha.accountId(), asha.handle(), 100);
        Response noToken = api.transfer(null, Api.newKey(), asha.accountId(), ravi.handle(), 100);

        assertThat(overLimit.status()).isEqualTo(400);
        assertThat(overLimit.<String>json("$.code")).isEqualTo("VALIDATION_FAILED");
        assertThat(zero.status()).isEqualTo(400);
        assertThat(noKey.status()).isEqualTo(400);
        assertThat(badKey.<String>json("$.code")).isEqualTo("INVALID_IDEMPOTENCY_KEY");
        assertThat(unknown.<String>json("$.code")).isEqualTo("RECIPIENT_NOT_FOUND");
        assertThat(self.<String>json("$.code")).isEqualTo("SAME_ACCOUNT");
        assertThat(noToken.status()).isEqualTo(401);
        assertThat(api.balance(asha.token(), asha.accountId())).isEqualTo(10_000);
    }

    @Test
    void frozenAccountCannotPayUntilUnfrozen() {
        Customer asha = api.customer(10_000);
        Customer ravi = api.customer(0);
        String admin = api.adminToken();

        api.call("POST", "/api/admin/accounts/" + asha.accountId() + "/freeze", admin, null, null);
        Response blocked = api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 100);
        api.call("POST", "/api/admin/accounts/" + asha.accountId() + "/unfreeze", admin, null, null);
        Response allowed = api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 100);

        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.<String>json("$.rejectReason")).isEqualTo("ACCOUNT_FROZEN");
        assertThat(allowed.status()).isEqualTo(201);
    }

    @Test
    void customersCannotUseAdminEndpoints() {
        Customer asha = api.customer(0);

        assertThat(api.deposit(asha.token(), Api.newKey(), asha.handle(), 1_000_000).status()).isEqualTo(403);
        assertThat(api.call("GET", "/api/admin/audit", asha.token(), null, null).status()).isEqualTo(403);
        assertThat(api.call("POST", "/api/admin/accounts/" + asha.accountId() + "/freeze", asha.token(), null, null)
                .status()).isEqualTo(403);
        assertThat(api.balance(asha.token(), asha.accountId())).isZero();
    }

    @Test
    void forgedOrMissingTokensAreRejected() {
        Customer asha = api.customer(0);
        String[] parts = asha.token().split(java.util.regex.Pattern.quote("."));
        String forged = parts[0] + "." + parts[1] + ".AAAA" + parts[2].substring(4);

        assertThat(api.call("GET", "/api/accounts", forged, null, null).status()).isEqualTo(401);
        assertThat(api.call("GET", "/api/accounts", null, null, null).status()).isEqualTo(401);
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSameAnswer() {
        Customer asha = api.customer(0);
        String username = asha.handle().replace("@paisaproof", "");

        Response wrongPassword = api.login(username, "not-the-password");
        Response unknownUser = api.login("nobody-" + Api.unique("x"), "not-the-password");

        assertThat(wrongPassword.status()).isEqualTo(401).isEqualTo(unknownUser.status());
        assertThat(wrongPassword.<String>json("$.detail")).isEqualTo(unknownUser.json("$.detail"));
    }

    @Test
    void paymentsAndFailedLoginsLandInTheMongoAuditTrail() {
        Customer asha = api.customer(10_000);
        Customer ravi = api.customer(0);
        long transferId = api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 700).longAt("$.id");
        String probe = Api.unique("probe");
        api.login(probe, "wrong-password");
        String admin = api.adminToken();

        Response completed = api.call("GET", "/api/admin/audit?type=TRANSFER_COMPLETED&limit=500", admin, null, null);
        Response failedLogins = api.call("GET", "/api/admin/audit?type=LOGIN_FAILED&limit=500", admin, null, null);

        assertThat(completed.<List<Number>>json("$[*].details.transferId"))
                .extracting(Number::longValue).contains(transferId);
        assertThat(failedLogins.<List<String>>json("$[*].details.username")).contains(probe);
    }

    @Test
    void booksBalanceAfterActivity() {
        Customer asha = api.customer(50_000);
        Customer ravi = api.customer(20_000);
        api.transfer(asha.token(), Api.newKey(), asha.accountId(), ravi.handle(), 12_345);
        api.transfer(ravi.token(), Api.newKey(), ravi.accountId(), asha.handle(), 999);
        api.transfer(ravi.token(), Api.newKey(), ravi.accountId(), asha.handle(), 1_000_000); // rejected

        Response report = api.call("GET", "/api/admin/reconciliation", api.adminToken(), null, null);

        assertThat(report.<Boolean>json("$.balanced")).isTrue();
        assertThat(report.<List<Map<String, Object>>>json("$.mismatches")).isEmpty();
        assertThat(report.longAt("$.totalDebitsPaise")).isEqualTo(report.longAt("$.totalCreditsPaise"));
    }

    @Test
    void healthProbesArePublic() {
        assertThat(api.call("GET", "/actuator/health/liveness", null, null, null).status()).isEqualTo(200);
        assertThat(api.call("GET", "/actuator/health/readiness", null, null, null).status()).isEqualTo(200);
    }
}
