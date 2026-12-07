package app.moodora.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Under the {@code prod} profile, refuses to start with development settings that would be unsafe on the
 * public internet: the default database password, local CORS origins, or rate limits switched off.
 */
@Component
@Profile("prod")
public class ProductionGuard implements ApplicationRunner {
    private final MoodoraProperties props;
    private final String dbPassword;

    public ProductionGuard(MoodoraProperties props, @Value("${spring.datasource.password:}") String dbPassword) {
        this.props = props;
        this.dbPassword = dbPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> problems = problems(props, dbPassword);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Unsafe production settings: " + String.join("; ", problems));
        }
    }

    static List<String> problems(MoodoraProperties props, String dbPassword) {
        List<String> out = new ArrayList<>();
        if (dbPassword == null || dbPassword.length() < 16 || dbPassword.equals("moodora")) {
            out.add("MOODORA_DB_PASSWORD must be set to a random value of at least 16 characters");
        }
        List<String> origins = props.cors() == null ? List.of() : props.cors().allowedOrigins();
        if (origins == null || origins.isEmpty()) {
            out.add("MOODORA_CORS_ORIGINS must name the website's address");
        } else {
            for (String o : origins) {
                if (o.equals("*") || !o.startsWith("https://")) {
                    out.add("CORS origin '" + o + "' must be an https:// address, not a wildcard or local address");
                }
            }
        }
        if (props.rateLimit() == null || !props.rateLimit().enabled()) {
            out.add("rate limits must stay on (MOODORA_RATE_LIMIT=true)");
        }
        return out;
    }
}
