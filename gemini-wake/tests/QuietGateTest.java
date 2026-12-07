// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

public final class QuietGateTest {
    private static void expect(boolean v, boolean expected, String message) {
        if (v != expected) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        QuietGate g = new QuietGate(1000, 8000, 4000);
        expect(g.ready(1000, false), false, "No immediate rearm");
        expect(g.ready(8999, false), false, "Minimum wait");
        expect(g.ready(9000, false), true, "No audio case");
        g = new QuietGate(0, 8000, 4000);
        expect(g.ready(0, false), false, "Initial wait");
        expect(g.ready(6000, true), false, "External audio begins");
        expect(g.ready(99999, true), false, "Never steal active audio");
        expect(g.ready(100000, false), false, "Quiet timer begins");
        expect(g.ready(103999, false), false, "Debounce");
        expect(g.ready(104000, true), true, "Rearm after quiet");
        g = new QuietGate(0, 0, 2000);
        expect(g.ready(0, true), false, "Call active");
        expect(g.ready(10, false), false, "Call ends");
        expect(g.ready(2009, false), false, "Wait");
        expect(g.ready(2010, true), false, "Call returns");
        expect(g.ready(5000, false), false, "Reset quiet");
        expect(g.ready(7000, false), true, "Rearm");
        System.out.println("QuietGateTest passed");
    }
}
