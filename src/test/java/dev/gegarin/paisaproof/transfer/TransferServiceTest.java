package dev.gegarin.paisaproof.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.gegarin.paisaproof.account.AccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class TransferServiceTest {

    TransferProcessor processor = mock(TransferProcessor.class);
    TransferService service = new TransferService(processor, mock(TransferRepository.class),
            mock(AccountRepository.class));
    TransferCommand command = TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 100, null, false);

    @Test
    void lostUniqueKeyRaceAnswersWithTheWinnersResult() {
        TransferResult winner = new TransferResult(Transfer.completed(command, 7L, 3L), true);
        when(processor.execute(command)).thenThrow(new DataIntegrityViolationException("uk_transfer_idempotency"));
        when(processor.replayExisting(command)).thenReturn(Optional.of(winner));

        assertThat(service.submit(command)).isSameAs(winner);
    }

    @Test
    void otherConstraintFailuresAreNotHidden() {
        DataIntegrityViolationException failure = new DataIntegrityViolationException("fk_transfer_to");
        when(processor.execute(command)).thenThrow(failure);
        when(processor.replayExisting(command)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(command)).isSameAs(failure);
    }
}
