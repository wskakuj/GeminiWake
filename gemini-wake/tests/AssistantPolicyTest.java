// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

public final class AssistantPolicyTest {
    private static void expect(boolean v, boolean expected, String message) {
        if (v != expected) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        String google = "com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService";
        if (!google.equals(AssistantPolicy.GOOGLE)) throw new AssertionError("Wrong service component");
        String[] assistants = { null, "", google, "other/.Service" };
        String[] services = { null, "", google, "other/.Service", "null", " " };
        for (String assistant : assistants) {
            for (String service : services) {
                for (int mask = 0; mask < 8; mask++) {
                    boolean optIn = (mask & 1) != 0;
                    boolean permission = (mask & 2) != 0;
                    boolean available = (mask & 4) != 0;
                    boolean expected = mask == 7 && google.equals(assistant)
                            && (service == null || service.equals(""));
                    expect(AssistantPolicy.mayRestore(optIn, permission, assistant, service, available),
                            expected, "assistant=" + assistant + " service=" + service + " mask=" + mask);
                }
            }
        }
        System.out.println("AssistantPolicyTest passed");
    }
}
