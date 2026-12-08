// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import java.util.ArrayList;
import java.util.Arrays;

public final class SpeechGateTest {
    private static void check(boolean yes, String message) {
        if (!yes) throw new AssertionError(message);
    }
    private static short[] frame(int value) {
        short[] pcm = new short[1280];
        Arrays.fill(pcm, (short)value);
        return pcm;
    }
    public static void main(String[] args) {
        SpeechGate gate = new SpeechGate(1280);
        ArrayList<Integer> seen = new ArrayList<>();
        int[] resets = {0};
        SpeechGate.Sink sink = new SpeechGate.Sink() {
            public String feed(short[] pcm) {
                seen.add((int)pcm[0]);
                return pcm[0] == 999 ? "hit" : null;
            }
            public void reset() { resets[0]++; }
        };
        for (int i=0; i<SpeechGate.TAIL; i++) gate.accept(frame(0), sink);
        check(resets[0] == 1, "reset after tail");
        for (int i=1; i<=20; i++) gate.accept(frame(i), sink);
        check(seen.size() == SpeechGate.TAIL, "skip long quiet");
        check("hit".equals(gate.accept(frame(999), sink)), "wake hit propagates");
        check(seen.size() == SpeechGate.TAIL + SpeechGate.PREROLL + 1, "replay + live frame");
        for (int i=0; i<SpeechGate.PREROLL; i++)
            check(seen.get(SpeechGate.TAIL+i) == 9+i, "preroll order");
        for (int i=0; i<SpeechGate.TAIL; i++) gate.accept(frame(0), sink);
        check(resets[0] == 2, "tail retained after speech");
        short[] peak = frame(0); peak[100] = 300;
        gate.accept(peak, sink);
        check(gate.decoded == SpeechGate.TAIL*2 + SpeechGate.PREROLL+2, "peak triggers");
        for (int i=0; i<100; i++) gate.accept(frame(100), sink);
        check(resets[0] == 2, "no gating loud background");
        System.out.println("SpeechGateTest passed");
    }
}
