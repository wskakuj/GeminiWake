// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;
/** Bounded exponential-ish backoff for microphone reacquisition. */
final class AudioRecoveryPolicy {
    static final int MAX_RETRIES = 5;
    static final long STALL_MS = 5000L;
    static final long WINDOW_MS = 10 * 60 * 1000L;
    private static final long[] DELAYS = {1000L, 2000L, 5000L, 10000L, 30000L};
    private AudioRecoveryPolicy() {}
    static boolean canRetry(int attempt) { return attempt >= 1 && attempt <= MAX_RETRIES; }
    static long delay(int attempt) { return DELAYS[Math.max(0, Math.min(DELAYS.length - 1, attempt - 1))]; }
}
