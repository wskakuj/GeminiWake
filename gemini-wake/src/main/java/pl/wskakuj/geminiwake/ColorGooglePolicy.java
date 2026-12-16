// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;
final class ColorGooglePolicy {
    static boolean validPair(int port,String code){return port>0&&port<=65535&&code!=null&&code.matches("[0-9]{6}");}
    static final int MAX_ATTEMPTS = 3;
    static boolean retry(int attempts, boolean enabled, boolean completed) {
        return enabled && !completed && attempts < MAX_ATTEMPTS;
    }
    static boolean needsReconnect(boolean forced, boolean reportsActive) { return forced || !reportsActive; }
    static boolean success(String out) {
        // The optional desktop redirect flag and its 'error' are independent
        // from the wake log listener. Keep working wake logs connected even
        // when desktop search is deliberately disabled.
        return out != null && out.contains("GEMINIWAKE_DONE")
                && out.contains("wakeActive=true")
                && !out.contains("Agent not connected")
                && !out.contains("agentConnected=false")
                && !out.contains("runEnabled=false")
                && !java.util.regex.Pattern.compile("wakeError=[^,}\\s]").matcher(out).find();
    }
}

