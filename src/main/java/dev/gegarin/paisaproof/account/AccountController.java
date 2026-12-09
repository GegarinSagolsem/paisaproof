package dev.gegarin.paisaproof.account;

import dev.gegarin.paisaproof.auth.CurrentUser;
import dev.gegarin.paisaproof.ledger.LedgerEntry;
import dev.gegarin.paisaproof.ledger.LedgerEntryRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
@Validated
public class AccountController {

    public record OpenAccountRequest(
            @NotBlank @Pattern(regexp = "[a-z0-9.]{3,30}", message = "3-30 lowercase letters, digits or dots")
            String handle,
            @NotBlank @Size(max = 80) String displayName) {}

    private final AccountService service;
    private final LedgerEntryRepository entries;

    public AccountController(AccountService service, LedgerEntryRepository entries) {
        this.service = service;
        this.entries = entries;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenAccountRequest req) {
        return AccountView.of(service.open(CurrentUser.from(jwt), req.handle(), req.displayName()));
    }

    @GetMapping
    public List<AccountView> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(CurrentUser.from(jwt)).stream().map(AccountView::of).toList();
    }

    @GetMapping("/{id}")
    public AccountView get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return AccountView.of(service.visibleTo(CurrentUser.from(jwt), id));
    }

    /** Newest entries first, each with the running balance after it: a bank statement. */
    @GetMapping("/{id}/statement")
    public List<StatementLine> statement(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                         @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        service.visibleTo(CurrentUser.from(jwt), id);
        return entries.findByAccountIdOrderByIdDesc(id, PageRequest.of(0, limit)).stream()
                .map(StatementLine::of).toList();
    }

    public record StatementLine(Long entryId, Long transferId, String direction, long amountPaise,
                                long balanceAfterPaise, java.time.Instant at) {
        static StatementLine of(LedgerEntry e) {
            return new StatementLine(e.getId(), e.getTransferId(), e.getDirection().name(), e.getAmountPaise(),
                    e.getBalanceAfterPaise(), e.getCreatedAt());
        }
    }
}
