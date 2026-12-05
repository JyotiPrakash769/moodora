package app.moodora.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Opaque bearer tokens: 256 random bits, handed to the client once, stored only as a SHA-256 hash.
 * Unlike self-contained JWTs they can be revoked instantly (sign out, password change, account deletion).
 */
@Service
public class TokenService {
    static final int TTL_DAYS = 30;
    private static final Pattern SHAPE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final SecureRandom random = new SecureRandom();
    private final JdbcClient jdbc;

    public TokenService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Issued(String token, Instant expiresAt) {}

    public Issued issue(long userId, String client) {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        Instant expires = Instant.now().plus(TTL_DAYS, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        jdbc.sql("INSERT INTO auth_tokens (user_id, token_hash, client, expires_at) VALUES (:u, :h, :c, :e)")
                .param("u", userId).param("h", hash(token)).param("c", client)
                .param("e", OffsetDateTime.ofInstant(expires, java.time.ZoneOffset.UTC)).update();
        return new Issued(token, expires);
    }

    /** Resolves a live token. Active sessions slide forward, at most one write per hour per token. */
    public Optional<AuthUser> resolve(String token) {
        if (token == null || !SHAPE.matcher(token).matches()) return Optional.empty();
        byte[] h = hash(token);
        Optional<AuthUser> user = jdbc.sql("""
                SELECT u.id, u.public_id, u.username FROM auth_tokens t JOIN users u ON u.id = t.user_id
                WHERE t.token_hash = :h AND t.expires_at > now()
                """).param("h", h)
                .query((rs, n) -> new AuthUser(rs.getLong(1), rs.getObject(2, UUID.class), rs.getString(3)))
                .optional();
        if (user.isPresent()) {
            jdbc.sql("""
                    UPDATE auth_tokens SET last_used_at = now(), expires_at = now() + make_interval(days => :ttl)
                    WHERE token_hash = :h AND last_used_at < now() - interval '1 hour'
                    """).param("h", h).param("ttl", TTL_DAYS).update();
        }
        return user;
    }

    public void revoke(String token) {
        if (token != null) jdbc.sql("DELETE FROM auth_tokens WHERE token_hash = :h").param("h", hash(token)).update();
    }

    /** Signs out every device, optionally keeping the one making the request. */
    public void revokeAll(long userId, String keepToken) {
        jdbc.sql("DELETE FROM auth_tokens WHERE user_id = :u AND (CAST(:keep AS BYTEA) IS NULL OR token_hash <> :keep)")
                .param("u", userId).param("keep", keepToken == null ? null : hash(keepToken)).update();
    }

    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
