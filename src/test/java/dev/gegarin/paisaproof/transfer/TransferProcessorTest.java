package dev.gegarin.paisaproof.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import dev.gegarin.paisaproof.account.Account;
import dev.gegarin.paisaproof.account.AccountRepository;
import dev.gegarin.paisaproof.account.AccountType;
import dev.gegarin.paisaproof.audit.AuditEvent;
import dev.gegarin.paisaproof.common.ApiException;
import dev.gegarin.paisaproof.ledger.Direction;
import dev.gegarin.paisaproof.ledger.LedgerEntry;
import dev.gegarin.paisaproof.ledger.LedgerEntryRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransferProcessorTest {

    static final long ALICE = 10L;
    static final long BOB = 20L;

    @Mock AccountRepository accounts;
    @Mock TransferRepository transfers;
    @Mock LedgerEntryRepository entries;
    @Mock ApplicationEventPublisher events;

    TransferProcessor processor;
    Account treasury;
    Account alice;
    Account bob;

    @BeforeEach
    void setUp() {
        processor = new TransferProcessor(accounts, transfers, entries, events);
        treasury = account(1L, null, "treasury@paisaproof", AccountType.SYSTEM, 0);
        alice = account(7L, ALICE, "alice@paisaproof", AccountType.CUSTOMER, 50_000);
        bob = account(3L, BOB, "bob@paisaproof", AccountType.CUSTOMER, 1_000);
        for (Account a : List.of(treasury, alice, bob)) {
            when(accounts.findIdByUpiHandle(a.getUpiHandle())).thenReturn(Optional.of(a.getId()));
            when(accounts.findByIdForUpdate(a.getId())).thenReturn(Optional.of(a));
        }
        when(transfers.findByRequestedByAndIdempotencyKey(anyLong(), any())).thenReturn(Optional.empty());
        when(transfers.save(any(Transfer.class))).thenAnswer(inv -> {
            Transfer t = inv.getArgument(0);
            ReflectionTestUtils.setField(t, "id", 99L);
            return t;
        });
    }

    @Test
    void completedTransferMovesMoneyAndWritesBalancedEntries() {
        TransferResult result = processor.execute(aliceSends(20_000, "bob@paisaproof"));

        assertThat(result.replayed()).isFalse();
        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(alice.getBalancePaise()).isEqualTo(30_000);
        assertThat(bob.getBalancePaise()).isEqualTo(21_000);

        ArgumentCaptor<LedgerEntry> saved = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(entries, times(2)).save(saved.capture());
        LedgerEntry debit = saved.getAllValues().get(0);
        LedgerEntry credit = saved.getAllValues().get(1);
        assertThat(debit.getDirection()).isEqualTo(Direction.DEBIT);
        assertThat(debit.getAccountId()).isEqualTo(7L);
        assertThat(debit.getBalanceAfterPaise()).isEqualTo(30_000);
        assertThat(credit.getDirection()).isEqualTo(Direction.CREDIT);
        assertThat(credit.getAccountId()).isEqualTo(3L);
        assertThat(credit.getBalanceAfterPaise()).isEqualTo(21_000);
        assertThat(debit.getAmountPaise()).isEqualTo(credit.getAmountPaise()).isEqualTo(20_000);
        assertThat(debit.getTransferId()).isEqualTo(99L);
    }

    @Test
    void locksTheLowerAccountIdFirstToAvoidDeadlocks() {
        processor.execute(aliceSends(100, "bob@paisaproof")); // alice is id 7, bob is id 3

        InOrder order = inOrder(accounts);
        order.verify(accounts).findByIdForUpdate(3L);
        order.verify(accounts).findByIdForUpdate(7L);
    }

    @Test
    void spendingTheExactBalanceIsAllowed() {
        processor.execute(aliceSends(50_000, "bob@paisaproof"));

        assertThat(alice.getBalancePaise()).isZero();
    }

    @Test
    void insufficientFundsIsRecordedAsRejectedAndMovesNothing() {
        TransferResult result = processor.execute(aliceSends(50_001, "bob@paisaproof"));

        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.REJECTED);
        assertThat(result.transfer().getRejectReason()).isEqualTo(RejectReason.INSUFFICIENT_FUNDS);
        assertThat(alice.getBalancePaise()).isEqualTo(50_000);
        assertThat(bob.getBalancePaise()).isEqualTo(1_000);
        verify(entries, never()).save(any());
    }

    @Test
    void frozenRecipientIsRejected() {
        bob.freeze();

        TransferResult result = processor.execute(aliceSends(100, "bob@paisaproof"));

        assertThat(result.transfer().getRejectReason()).isEqualTo(RejectReason.ACCOUNT_FROZEN);
        assertThat(alice.getBalancePaise()).isEqualTo(50_000);
        verify(entries, never()).save(any());
    }

    @Test
    void frozenSenderIsRejected() {
        alice.freeze();

        TransferResult result = processor.execute(aliceSends(100, "bob@paisaproof"));

        assertThat(result.transfer().getRejectReason()).isEqualTo(RejectReason.ACCOUNT_FROZEN);
    }

    @Test
    void cannotSpendFromSomeoneElsesAccount() {
        TransferCommand bobTriesAlicesMoney = TransferCommand.of(BOB, "key-12345678", 7L, "bob@paisaproof",
                100, null, false);

        assertApiError(() -> processor.execute(bobTriesAlicesMoney), HttpStatus.NOT_FOUND, "NOT_FOUND");
        assertThat(alice.getBalancePaise()).isEqualTo(50_000);
        verify(transfers, never()).save(any());
    }

    @Test
    void customerCannotSpendFromTheTreasury() {
        TransferCommand c = TransferCommand.of(ALICE, "key-12345678", 1L, "alice@paisaproof", 100, null, false);

        assertApiError(() -> processor.execute(c), HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    @Test
    void unknownRecipientIsRefused() {
        assertApiError(() -> processor.execute(aliceSends(100, "nobody@paisaproof")),
                HttpStatus.NOT_FOUND, "RECIPIENT_NOT_FOUND");
        verify(accounts, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void sendingToYourselfIsRefusedBeforeAnyLock() {
        assertApiError(() -> processor.execute(aliceSends(100, "alice@paisaproof")),
                HttpStatus.UNPROCESSABLE_CONTENT, "SAME_ACCOUNT");
        verify(accounts, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void treasuryCannotReceiveCustomerTransfers() {
        assertApiError(() -> processor.execute(aliceSends(100, "treasury@paisaproof")),
                HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_RECIPIENT");
    }

    @Test
    void depositsComeFromTheTreasuryWhichMayGoNegative() {
        TransferCommand deposit = TransferCommand.of(1L, "dep-12345678", null, "bob@paisaproof", 75_000, "cash",
                true);

        TransferResult result = processor.execute(deposit);

        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(treasury.getBalancePaise()).isEqualTo(-75_000);
        assertThat(bob.getBalancePaise()).isEqualTo(76_000);
        ArgumentCaptor<AuditEvent> audit = ArgumentCaptor.forClass(AuditEvent.class);
        verify(events).publishEvent(audit.capture());
        assertThat(audit.getValue().type()).isEqualTo("DEPOSIT_COMPLETED");
    }

    @Test
    void sameKeyAndSameRequestReplaysTheStoredResultWithoutMovingMoney() {
        TransferCommand c = aliceSends(500, "bob@paisaproof");
        Transfer stored = Transfer.completed(c, 7L, 3L);
        when(transfers.findByRequestedByAndIdempotencyKey(ALICE, c.idempotencyKey())).thenReturn(Optional.of(stored));

        TransferResult result = processor.execute(c);

        assertThat(result.replayed()).isTrue();
        assertThat(result.transfer()).isSameAs(stored);
        assertThat(alice.getBalancePaise()).isEqualTo(50_000);
        verify(accounts, never()).findByIdForUpdate(anyLong());
        verify(transfers, never()).save(any());
    }

    @Test
    void sameKeyWithADifferentRequestIsAConflict() {
        TransferCommand original = aliceSends(500, "bob@paisaproof");
        when(transfers.findByRequestedByAndIdempotencyKey(ALICE, original.idempotencyKey()))
                .thenReturn(Optional.of(Transfer.completed(original, 7L, 3L)));

        assertApiError(() -> processor.execute(aliceSends(900, "bob@paisaproof")),
                HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED");
        assertThat(alice.getBalancePaise()).isEqualTo(50_000);
    }

    @Test
    void retryThatWaitedOnTheLockSeesTheCommittedTransfer() {
        TransferCommand c = aliceSends(500, "bob@paisaproof");
        Transfer committedMeanwhile = Transfer.completed(c, 7L, 3L);
        when(transfers.findByRequestedByAndIdempotencyKey(ALICE, c.idempotencyKey()))
                .thenReturn(Optional.empty())                  // first look: nothing yet
                .thenReturn(Optional.of(committedMeanwhile));  // after the lock: the other request won

        TransferResult result = processor.execute(c);

        assertThat(result.replayed()).isTrue();
        assertThat(alice.getBalancePaise()).isEqualTo(50_000);
        verify(transfers, never()).save(any());
    }

    private static TransferCommand aliceSends(long paise, String to) {
        return TransferCommand.of(ALICE, "key-12345678", 7L, to, paise, "rent", false);
    }

    private static Account account(long id, Long owner, String handle, AccountType type, long balance) {
        Account a = new Account(owner, handle, handle, type);
        ReflectionTestUtils.setField(a, "id", id);
        a.credit(balance);
        return a;
    }

    private static void assertApiError(Runnable call, HttpStatus status, String code) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(status);
                    assertThat(e.code()).isEqualTo(code);
                });
    }
}
