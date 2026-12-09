package dev.gegarin.paisaproof.admin;

import dev.gegarin.paisaproof.account.AccountService;
import dev.gegarin.paisaproof.account.AccountView;
import dev.gegarin.paisaproof.audit.AuditEvent;
import dev.gegarin.paisaproof.audit.AuditEventRepository;
import dev.gegarin.paisaproof.auth.CurrentUser;
import dev.gegarin.paisaproof.common.Paise;
import dev.gegarin.paisaproof.transfer.IdempotencyKeys;
import dev.gegarin.paisaproof.transfer.TransferCommand;
import dev.gegarin.paisaproof.transfer.TransferResponses;
import dev.gegarin.paisaproof.transfer.TransferService;
import dev.gegarin.paisaproof.transfer.TransferView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/** Bank-staff operations. SecurityConfig restricts /api/admin/** to ROLE_ADMIN. */
@RestController
@RequestMapping("/api/admin")
@Validated
public class AdminController {

    public record DepositRequest(
            @NotBlank @Size(max = 80) String toUpiHandle,
            @Positive @Max(Paise.PER_TRANSFER_LIMIT) long amountPaise,
            @Size(max = 140) String note) {}

    private final TransferService transfers;
    private final AccountService accounts;
    private final AuditEventRepository audit;
    private final ReconciliationService reconciliation;

    public AdminController(TransferService transfers, AccountService accounts, AuditEventRepository audit,
                           ReconciliationService reconciliation) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.audit = audit;
        this.reconciliation = reconciliation;
    }

    /** Cash deposit: a transfer from the treasury, so it goes through the same ledger and idempotency rules. */
    @PostMapping("/deposits")
    public ResponseEntity<TransferView> deposit(@AuthenticationPrincipal Jwt jwt,
                                                @RequestHeader(IdempotencyKeys.HEADER) String idempotencyKey,
                                                @Valid @RequestBody DepositRequest req) {
        TransferCommand command = TransferCommand.of(CurrentUser.from(jwt).id(),
                IdempotencyKeys.require(idempotencyKey), null, req.toUpiHandle(), req.amountPaise(), req.note(),
                true);
        return TransferResponses.of(transfers.submit(command));
    }

    @PostMapping("/accounts/{id}/freeze")
    public AccountView freeze(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return AccountView.of(accounts.setFrozen(CurrentUser.from(jwt), id, true));
    }

    @PostMapping("/accounts/{id}/unfreeze")
    public AccountView unfreeze(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return AccountView.of(accounts.setFrozen(CurrentUser.from(jwt), id, false));
    }

    @GetMapping("/audit")
    public List<AuditEvent> audit(@RequestParam(required = false) String type,
                                  @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit) {
        PageRequest page = PageRequest.of(0, limit);
        return type == null ? audit.findAllByOrderByAtDesc(page) : audit.findByTypeOrderByAtDesc(type, page);
    }

    @GetMapping("/reconciliation")
    public ReconciliationService.Report reconcile() {
        return reconciliation.run();
    }
}
