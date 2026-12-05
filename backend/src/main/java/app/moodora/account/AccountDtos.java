package app.moodora.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AccountDtos {
    private AccountDtos() {}

    static final String USERNAME = "[A-Za-z0-9_.-]{3,30}";
    static final String CLIENT = "web|android";

    public record Me(UUID id, String username, String displayName, Instant createdAt) {}

    public record AuthResponse(String token, Instant expiresAt, Me user) {}

    /** No email, no real name: a username and a password are enough (spec §6.7, §17). */
    public record RegisterRequest(
            @NotNull @Pattern(regexp = USERNAME, message = "3–30 letters, digits, dots, dashes or underscores") String username,
            @NotNull @Size(min = 8, max = 128, message = "must be 8–128 characters") String password,
            @Size(max = 60) String displayName,
            @Pattern(regexp = CLIENT) String client) {}

    public record LoginRequest(
            @NotBlank @Size(max = 30) String username,
            @NotBlank @Size(max = 128) String password,
            @Pattern(regexp = CLIENT) String client) {}

    public record UpdateMe(@NotNull @Size(max = 60) String displayName) {}

    public record ChangePassword(
            @NotBlank @Size(max = 128) String currentPassword,
            @NotNull @Size(min = 8, max = 128, message = "must be 8–128 characters") String newPassword) {}

    public record DeleteAccount(@NotBlank @Size(max = 128) String password) {}

    public record Preferences(
            boolean personalisationEnabled,
            boolean saveMoodHistory,
            @NotNull @Size(max = 20) List<@Pattern(regexp = "[a-z]{2,3}") String> preferredLanguages,
            @NotNull @Size(max = 20) List<@Pattern(regexp = "[A-Za-z]{2}") String> favouriteCountries,
            @NotNull @Size(max = 20) List<@Pattern(regexp = "[a-z][a-z-]{1,29}") String> favouriteGenres,
            @Pattern(regexp = "happy|bittersweet|tragic|ambiguous") String endingPreference,
            @Pattern(regexp = "[A-Za-z]{2}") String region,
            boolean reducedMotion) {}

    public record Session(String client, Instant createdAt, Instant lastUsedAt, boolean current) {}
}
