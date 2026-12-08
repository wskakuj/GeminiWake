// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

/** Conservative energy gate for 80 ms PCM frames, with RAM-only pre-roll.
 * This is an experimental speech-energy heuristic, not a trained VAD.
 * Loud background noise keeps the full detector running (fail open).
 */
final class SpeechGate {
    static final int PREROLL = 12; // 960 ms
    static final int TAIL = 25; // 2 seconds after last energetic frame
    interface Sink {
        String feed(short[] frame);
        void reset();
    }
    private final short[][] ring;
    private int next, size, remaining = TAIL;
    private boolean awake = true;
    private double noise = 12;
    long frames, decoded;
    SpeechGate(int frameSize) { ring = new short[PREROLL][frameSize]; }

    String accept(short[] pcm, Sink sink) {
        frames++;
        long squares = 0;
        int peak = 0;
        for (short sample : pcm) {
            int v = sample;
            squares += (long)v * v;
            peak = Math.max(peak, Math.abs(v));
        }
        double rms = Math.sqrt((double)squares / pcm.length);
        double threshold = Math.max(25, Math.min(80, noise * 2.5));
        boolean speech = rms >= threshold || peak >= 260;
        if (!speech) noise = 0.98 * noise + 0.02 * rms;
        if (speech) remaining = TAIL;
        if (awake) {
            String hit = feed(pcm, sink);
            if (!speech && --remaining <= 0) {
                awake = false;
                sink.reset();
            }
            return hit;
        }
        if (!speech) {
            System.arraycopy(pcm, 0, ring[next], 0, pcm.length);
            next = (next + 1) % PREROLL;
            size = Math.min(PREROLL, size + 1);
            return null;
        }
        awake = true;
        int first = (next - size + PREROLL) % PREROLL;
        int count = size;
        size = 0;
        for (int i = 0; i < count; i++) {
            String hit = feed(ring[(first + i) % PREROLL], sink);
            if (hit != null) return hit;
        }
        return feed(pcm, sink);
    }

    private String feed(short[] pcm, Sink sink) {
        decoded++;
        return sink.feed(pcm);
    }
}
