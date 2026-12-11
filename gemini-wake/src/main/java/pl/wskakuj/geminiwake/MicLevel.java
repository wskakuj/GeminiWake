// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;
final class MicLevel {
    static double rms(short[] pcm) {
        if (pcm.length == 0) return 0;
        double sum = 0;
        for (short sample : pcm) sum += (double) sample * sample;
        return Math.sqrt(sum / pcm.length);
    }
    static float normalize(double rms) {
        if (!(rms > 0)) return 0;
        return (float) Math.max(0, Math.min(1, (20 * Math.log10(rms / 32768.0) + 60) / 54));
    }
}
