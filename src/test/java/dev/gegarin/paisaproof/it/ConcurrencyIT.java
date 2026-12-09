package dev.gegarin.paisaproof.it;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gegarin.paisaproof.it.Api.Customer;
import dev.gegarin.paisaproof.it.Api.Response;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

/** Fires requests at the same instant to prove the locking, not just the happy path. */
@IntegrationTest
class ConcurrencyIT {

    @Value("${local.server.port}") int port;
    Api api;

    @BeforeEach
    void setUp() {
        api = new Api(port);
    }

    @Test
    void twentyParallelPaymentsCanNeverOverspend() throws Exception {
        Customer payer = api.customer(1_000);
        Customer payee = api.customer(0);

        List<Response> results = inParallel(20,
                i -> () -> api.transfer(payer.token(), Api.newKey(), payer.accountId(), payee.handle(), 100));

        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(10);
        assertThat(results).filteredOn(r -> r.status() == 422).hasSize(10)
                .allSatisfy(r -> assertThat(r.<String>json("$.rejectReason")).isEqualTo("INSUFFICIENT_FUNDS"));
        assertThat(api.balance(payer.token(), payer.accountId())).isZero();
        assertThat(api.balance(payee.token(), payee.accountId())).isEqualTo(1_000);
        assertBooksBalance();
    }

    @Test
    void tenParallelRetriesOfOnePaymentChargeOnce() throws Exception {
        Customer payer = api.customer(5_000);
        Customer payee = api.customer(0);
        String key = Api.newKey();

        List<Response> results = inParallel(10,
                i -> () -> api.transfer(payer.token(), key, payer.accountId(), payee.handle(), 1_500));

        assertThat(results).allSatisfy(r -> assertThat(r.status()).isIn(200, 201));
        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(1);
        assertThat(results).extracting(r -> r.longAt("$.id")).containsOnly(results.getFirst().longAt("$.id"));
        assertThat(api.balance(payer.token(), payer.accountId())).isEqualTo(3_500);
        assertThat(api.balance(payee.token(), payee.accountId())).isEqualTo(1_500);
    }

    @Test
    void paymentsInBothDirectionsAtOnceDoNotDeadlock() throws Exception {
        Customer a = api.customer(10_000);
        Customer b = api.customer(10_000);

        List<Response> results = inParallel(40, i -> i % 2 == 0
                ? () -> api.transfer(a.token(), Api.newKey(), a.accountId(), b.handle(), 100 + i)
                : () -> api.transfer(b.token(), Api.newKey(), b.accountId(), a.handle(), 100 + i));

        assertThat(results).allSatisfy(r -> assertThat(r.status()).isEqualTo(201));
        long total = api.balance(a.token(), a.accountId()) + api.balance(b.token(), b.accountId());
        assertThat(total).isEqualTo(20_000); // money only moved between them: none created or lost
        assertBooksBalance();
    }

    private void assertBooksBalance() {
        Response report = api.call("GET", "/api/admin/reconciliation", api.adminToken(), null, null);
        assertThat(report.<Boolean>json("$.balanced")).as(report.body()).isTrue();
    }

    interface TaskFactory {
        Callable<Response> task(int i);
    }

    /** Starts every request behind one latch so they hit the server together. */
    private static List<Response> inParallel(int n, TaskFactory factory) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(n)) {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Response>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<Response> call = factory.task(i);
                futures.add(pool.submit(() -> {
                    go.await();
                    return call.call();
                }));
            }
            go.countDown();
            List<Response> results = new ArrayList<>();
            for (Future<Response> f : futures) results.add(f.get());
            return results;
        }
    }
}
