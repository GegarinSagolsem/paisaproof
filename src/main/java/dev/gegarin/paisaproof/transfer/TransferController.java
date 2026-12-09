package dev.gegarin.paisaproof.transfer;

import dev.gegarin.paisaproof.auth.CurrentUser;
import dev.gegarin.paisaproof.common.Paise;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    public record TransferRequest(
            @NotNull Long fromAccountId,
            @NotBlank @Size(max = 80) String toUpiHandle,
            @Positive @Max(value = Paise.PER_TRANSFER_LIMIT, message = "must not exceed the Rs 1,00,000 UPI limit")
            long amountPaise,
            @Size(max = 140) String note) {}

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<TransferView> create(@AuthenticationPrincipal Jwt jwt,
                                               @RequestHeader(IdempotencyKeys.HEADER) String idempotencyKey,
                                               @Valid @RequestBody TransferRequest req) {
        CurrentUser user = CurrentUser.from(jwt);
        TransferCommand command = TransferCommand.of(user.id(), IdempotencyKeys.require(idempotencyKey),
                req.fromAccountId(), req.toUpiHandle(), req.amountPaise(), req.note(), false);
        return TransferResponses.of(service.submit(command));
    }

    @GetMapping("/{id}")
    public TransferView get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return TransferView.of(service.visibleTo(CurrentUser.from(jwt), id));
    }
}
