// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

final class AssistantPolicy {
    static final String GOOGLE = "com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService";
    private AssistantPolicy() {}
    static boolean missing(String service) {
        return service == null || service.isEmpty();
    }
    static boolean mayRestore(boolean optedIn, boolean permission, String assistant,
                              String service, boolean googleServiceAvailable) {
        return optedIn && permission && GOOGLE.equals(assistant)
                && missing(service) && googleServiceAvailable;
    }
}
