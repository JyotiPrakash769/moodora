package app.moodora.account;

import java.util.UUID;

/** The signed-in person, as resolved from a bearer token. Injected with {@code @AuthenticationPrincipal}. */
public record AuthUser(long id, UUID publicId, String username) {}
