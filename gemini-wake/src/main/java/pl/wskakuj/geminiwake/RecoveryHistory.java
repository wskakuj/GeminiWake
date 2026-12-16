// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
/** Small local diagnostic ring; audio and private user data are never recorded. */
final class RecoveryHistory {
    private static final String KEY = "recovery_history";
    private RecoveryHistory() {}
    static String read(SharedPreferences prefs) {
        String value = prefs.getString(KEY, "");
        return value.isEmpty() ? "Brak zarejestrowanych napraw" : value;
    }
    static synchronized void record(Context context, String event) {
        SharedPreferences prefs = context.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE);
        String safe = event.replace('\n', ' ').replace('\r', ' ');
        if (safe.length() > 140) safe = safe.substring(0, 140);
        String previous = prefs.getString(KEY, "");
        String[] lines = previous.split("\\n");
        StringBuilder next = new StringBuilder();
        next.append(new java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US)
                .format(new java.util.Date())).append(' ').append(safe);
        for (int i = 0; i < Math.min(19, lines.length); i++) {
            if (!lines[i].isEmpty()) next.append('\n').append(lines[i]);
        }
        prefs.edit().putString(KEY, next.toString())
                .putInt("recovery_count", prefs.getInt("recovery_count", 0) + 1).apply();
        Log.i(WakeService.TAG, "RECOVERY " + safe);
    }
}
