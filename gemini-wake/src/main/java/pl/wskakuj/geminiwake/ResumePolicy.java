// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

final class ResumePolicy {
    private ResumePolicy() {}
    static boolean shouldResume(boolean enabled, boolean armed, boolean test) {
        return enabled && armed && !test;
    }
    static boolean shouldShellResume(boolean eligible, boolean optedIn, boolean colorGoogleReady) {
        return eligible && optedIn && colorGoogleReady;
    }
    static boolean shouldAutoOpen(boolean eligible, boolean enabled, boolean overlayGranted,
                                  boolean unlocked) {
        return eligible && enabled && overlayGranted && unlocked;
    }
}
