// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;
final class ColorGooglePolicy {
    static boolean validPair(int port,String code){return port>0&&port<=65535&&code!=null&&code.matches("[0-9]{6}");}
    static boolean deferReconnect(boolean pending, boolean powerSaving) { return pending && powerSaving; }
    static boolean needsReconnect(boolean forced, boolean reportsActive) { return forced || !reportsActive; }
    static boolean success(String out){return out!=null&&out.contains("GEMINIWAKE_DONE")&&out.contains("enabled=true")&&out.contains("wakeActive=true")&&!out.contains("Agent not connected");}
}

