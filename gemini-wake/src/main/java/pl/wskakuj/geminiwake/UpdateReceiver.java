// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;

public final class UpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (!UpdateClient.RESULT.equals(intent.getAction())) return;
        SharedPreferences p = c.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE);
        int expected = p.getInt("update_session_id", -1);
        int id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -2);
        if (expected < 0 || expected != id) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            UpdateClient.status(c, "System wymaga potwierdzenia instalacji.");
            if (confirm != null && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                PendingIntent action = PendingIntent.getActivity(c, id, confirm,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                c.getSystemService(NotificationManager.class).notify(UpdateClient.NOTICE,
                        UpdateClient.notification(c, "Potwierdź aktualizację GeminiWake",
                                "Dotknij, aby zatwierdzić instalację w Androidzie.")
                                .setContentIntent(action).setAutoCancel(false).build());
            } else {
                // Do not leave an unreachable confirmation session.
                try { c.getPackageManager().getPackageInstaller().abandonSession(id); }
                catch (RuntimeException ignored) {}
                p.edit().remove("update_session_id").remove("update_target_code").apply();
                UpdateClient.status(c, "Nie można pokazać potwierdzenia. Włącz powiadomienia i ponów.");
            }
        } else {
            p.edit().remove("update_session_id").remove("update_target_code").apply();
            if (status == PackageInstaller.STATUS_SUCCESS) {
                UpdateClient.status(c, "Aktualizacja zainstalowana.");
                c.getSystemService(NotificationManager.class).cancel(UpdateClient.NOTICE);
            } else {
                String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                UpdateClient.status(c, "Instalacja nieudana: " + message);
                UpdateClient.notify(c, "Nie udało się zainstalować aktualizacji.");
            }
        }
    }
}
