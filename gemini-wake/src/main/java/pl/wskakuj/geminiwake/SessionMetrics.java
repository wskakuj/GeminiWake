// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

/** Thread-safe monotonic session counters. No audio samples, network or periodic disk writes. */
final class SessionMetrics {
    static final class Snapshot {
        final long elapsedMs, captureMs, cpuMs;
        Snapshot(long elapsedMs, long captureMs, long cpuMs) {
            this.elapsedMs = Math.max(0, elapsedMs);
            this.captureMs = Math.min(this.elapsedMs, Math.max(0, captureMs));
            this.cpuMs = Math.max(0, cpuMs);
        }
        double cpuPercent() {
            return elapsedMs > 0 ? 100.0 * cpuMs / elapsedMs : 0.0;
        }
    }
    private final long started, cpuStart;
    private long captureStart = -1;
    private long captureTotal;
    private Snapshot finished;

    SessionMetrics(long started, long cpuStart) {
        this.started = started;
        this.cpuStart = cpuStart;
    }
    synchronized void captureStarted(long now) {
        if (finished == null && captureStart < 0) captureStart = now;
    }
    synchronized void captureEnded(long now) {
        if (captureStart >= 0) {
            captureTotal += Math.max(0, now - captureStart);
            captureStart = -1;
        }
    }
    synchronized Snapshot snapshot(long now, long cpu) {
        if (finished != null) return finished;
        long capture = captureTotal + (captureStart < 0 ? 0 : Math.max(0, now - captureStart));
        return new Snapshot(now - started, capture, cpu - cpuStart);
    }
    synchronized Snapshot finish(long now, long cpu) {
        if (finished == null) {
            captureEnded(now);
            finished = snapshot(now, cpu);
        }
        return finished;
    }
}
