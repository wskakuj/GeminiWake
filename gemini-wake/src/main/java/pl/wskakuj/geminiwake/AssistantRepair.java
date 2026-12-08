// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.provider.Settings;
import android.util.Log;

/** Explicit opt-in; only fills an empty voice_interaction_service when Google is selected. */
final class AssistantRepair {
    static final String PREF = "repair_google_service";
    static final String KEY = "voice_interaction_service";
    private AssistantRepair() {}

    static boolean permitted(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }
    static boolean enabled(Context c) {
        return c.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE)
                .getBoolean(PREF, false);
    }
    static String current(Context c) {
        return Settings.Secure.getString(c.getContentResolver(), KEY);
    }
    static boolean googleAvailable(Context c) {
        try {
            ComponentName name = ComponentName.unflattenFromString(AssistantPolicy.GOOGLE);
            ServiceInfo info = c.getPackageManager().getServiceInfo(name, 0);
            return info.enabled && info.applicationInfo.enabled && info.exported
                    && "android.permission.BIND_VOICE_INTERACTION".equals(info.permission);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
    }

    /** Readback confirms the configured component, not a live Binder session. */
    static synchronized boolean restoreIfMissing(Context c, String trigger) {
        try {
            String service = current(c);
            if (!AssistantPolicy.missing(service)) return true;
            String assistant = Settings.Secure.getString(c.getContentResolver(), "assistant");
            boolean opt = enabled(c), permission = permitted(c);
            if (!AssistantPolicy.mayRestore(opt, permission, assistant, service, googleAvailable(c))) {
                Log.i(WakeService.TAG, "ASSISTANT_REPAIR_SKIPPED " + trigger
                        + " optIn=" + opt + " permission=" + permission
                        + " googleSelected=" + AssistantPolicy.GOOGLE.equals(assistant));
                return false;
            }
            if (!AssistantPolicy.missing(current(c))) return true;
            if (!AssistantPolicy.GOOGLE.equals(Settings.Secure.getString(c.getContentResolver(), "assistant"))
                    || !enabled(c) || !permitted(c)) return false;
            boolean wrote = Settings.Secure.putString(c.getContentResolver(), KEY, AssistantPolicy.GOOGLE);
            boolean configured = AssistantPolicy.GOOGLE.equals(current(c));
            Log.i(WakeService.TAG, "ASSISTANT_REPAIR " + trigger + " write=" + wrote
                    + " configured=" + configured);
            return configured;
        } catch (RuntimeException error) {
            Log.w(WakeService.TAG, "ASSISTANT_REPAIR_ERROR " + trigger, error);
            return false;
        }
    }
}
