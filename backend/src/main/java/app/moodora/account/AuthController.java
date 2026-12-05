package app.moodora.account;

import app.moodora.account.AccountDtos.AuthResponse;
import app.moodora.account.AccountDtos.LoginRequest;
import app.moodora.account.AccountDtos.RegisterRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AccountRepository accounts;
    private final TokenService tokens;
    private final PasswordEncoder encoder;
    /** Compared against when the username doesn't exist, so response time doesn't reveal which usernames are taken. */
    private final String dummyHash;

    public AuthController(AccountRepository accounts, TokenService tokens, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.encoder = encoder;
        this.dummyHash = encoder.encode("moodora-timing-equaliser");
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        long id;
        try {
            id = accounts.create(req.username(), encoder.encode(req.password()), req.displayName());
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is taken.");
        }
        var issued = tokens.issue(id, req.client());
        return new AuthResponse(issued.token(), issued.expiresAt(), accounts.me(id));
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest req) {
        var creds = accounts.credentials(req.username());
        boolean ok = encoder.matches(req.password(), creds.map(AccountRepository.Credentials::passwordHash).orElse(dummyHash));
        if (creds.isEmpty() || !ok) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Incorrect username or password.");
        }
        long id = creds.get().id();
        if (encoder.upgradeEncoding(creds.get().passwordHash())) accounts.setPasswordHash(id, encoder.encode(req.password()));
        var issued = tokens.issue(id, req.client());
        return new AuthResponse(issued.token(), issued.expiresAt(), accounts.me(id));
    }

    /** Signs this device out, or every device with {@code ?everywhere=true}. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal AuthUser user, HttpServletRequest req,
                @RequestParam(defaultValue = "false") boolean everywhere) {
        if (everywhere) tokens.revokeAll(user.id(), null);
        else tokens.revoke(BearerTokenFilter.bearer(req));
    }
}
