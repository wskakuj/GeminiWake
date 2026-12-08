// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

public final class SessionMetricsTest {
    private static void equal(long actual, long expected, String label) {
        if (actual != expected) throw new AssertionError(label + ": " + actual + " != " + expected);
    }
    private static void check(boolean actual, boolean expected, String label) {
        if (actual != expected) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        SessionMetrics m = new SessionMetrics(1000, 100);
        m.captureStarted(2000);
        m.captureStarted(2500); // repeated start must not reset start time
        SessionMetrics.Snapshot s = m.snapshot(3000, 300);
        equal(s.elapsedMs, 2000, "wall time");
        equal(s.captureMs, 1000, "current capture");
        equal(s.cpuMs, 200, "process CPU time");
        check(Math.abs(s.cpuPercent() - 10.0) < 0.001, true, "CPU core percent");
        m.captureEnded(4000);
        m.captureEnded(4500); // repeated stop must not count twice
        m.captureStarted(5000);
        s = m.finish(7000, 700);
        equal(s.elapsedMs, 6000, "final wall time");
        equal(s.captureMs, 4000, "sum of capture periods");
        equal(s.cpuMs, 600, "final CPU");
        equal(m.snapshot(9000, 1000).captureMs, 4000, "frozen last session");
        equal(m.snapshot(9000, 1000).elapsedMs, 6000, "frozen elapsed time");
        for (int mask = 0; mask < 8; mask++) {
            boolean enabled = (mask & 1) != 0, armed = (mask & 2) != 0, test = (mask & 4) != 0;
            check(ResumePolicy.shouldResume(enabled, armed, test), mask == 3, "resume mask " + mask);
        }
        for (int mask = 0; mask < 16; mask++) {
            check(ResumePolicy.shouldAutoOpen((mask & 1) != 0, (mask & 2) != 0,
                    (mask & 4) != 0, (mask & 8) != 0), mask == 15, "auto open mask " + mask);
        }
        for(int mask=0;mask<8;mask++)check(ResumePolicy.shouldShellResume((mask&1)!=0,(mask&2)!=0,(mask&4)!=0),mask==7,"shell resume mask "+mask);
        System.out.println("SessionMetricsTest and ResumePolicy passed");
    }
}
