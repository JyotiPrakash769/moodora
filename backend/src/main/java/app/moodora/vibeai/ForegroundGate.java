package app.moodora.vibeai;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * The local model serves one request at a time. While someone is using VibeAI (and for a short while after,
 * since people often refine a request) background enrichment pauses instead of queueing ahead of them.
 */
@Component
public class ForegroundGate {
    static final long QUIET_MILLIS = 20_000;
    private final AtomicInteger inFlight = new AtomicInteger();
    private volatile long lastEnd;

    public <T> T run(Supplier<T> work) {
        inFlight.incrementAndGet();
        try {
            return work.get();
        } finally {
            inFlight.decrementAndGet();
            lastEnd = System.currentTimeMillis();
        }
    }

    public boolean busy() {
        return inFlight.get() > 0 || System.currentTimeMillis() - lastEnd < QUIET_MILLIS;
    }

    /** Blocks the calling background thread until nobody has used VibeAI for a while. */
    public void waitForQuiet() {
        try {
            while (busy()) Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
