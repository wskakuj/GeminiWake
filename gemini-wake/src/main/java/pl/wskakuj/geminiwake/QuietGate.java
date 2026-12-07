// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

/** Monotonic, deterministic audio-inactivity gate; does not claim to know Gemini's UI state. */
final class QuietGate {
    private final long start, minimum, quiet;
    private long quietSince = -1;
    QuietGate(long start, long minimum, long quiet) {
        this.start = start;
        this.minimum = minimum;
        this.quiet = quiet;
    }
    boolean ready(long now, boolean busy) {
        if (busy) {
            quietSince = -1;
            return false;
        }
        if (quietSince < 0) quietSince = now;
        return now - start >= minimum && now - quietSince >= quiet;
    }
}
