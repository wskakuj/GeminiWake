// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;

/** No microphone or foreground-service start from BOOT_COMPLETED. */
public final class BootReceiver extends BroadcastReceiver {
    static final int NOTICE = 18;
    private static final String CHANNEL = "wake_resume";

    static boolean eligible(Context context) {
        SharedPreferences p = context.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE);
        return ResumePolicy.shouldResume(p.getBoolean("boot_resume", false),
                p.getBoolean("armed", false), p.getBoolean("test", false));
    }
    static void cancelNotice(Context context) {
        context.getSystemService(NotificationManager.class).cancel(NOTICE);
    }
    private static Intent resumeIntent(Context context) {
        return new Intent(context, BootResumeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!eligible(context)) {
            Log.i(WakeService.TAG, "BOOT_RESUME_SKIPPED");
            return;
        }
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Wznowienie po restarcie",
                NotificationManager.IMPORTANCE_DEFAULT));
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            PendingIntent open = PendingIntent.getActivity(context, 18, resumeIntent(context),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(NOTICE, new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setContentTitle("Wznów GeminiWake")
                    .setContentText("Dotknij, aby ponownie rozpocząć nasłuchiwanie.")
                    .setContentIntent(open)
                    .setAutoCancel(false)
                    .build());
        }
        SharedPreferences p = context.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE);
        UserManager user = context.getSystemService(UserManager.class);
        if (ResumePolicy.shouldAutoOpen(eligible(context), p.getBoolean("boot_auto", false),
                Settings.canDrawOverlays(context), user != null && user.isUserUnlocked())) {
            try {
                context.startActivity(resumeIntent(context));
                Log.i(WakeService.TAG, "BOOT_VISIBLE_ACTIVITY_REQUEST");
            } catch (RuntimeException error) {
                Log.w(WakeService.TAG, "BOOT_AUTO_OPEN_FAILED; tap notification", error);
            }
        } else Log.i(WakeService.TAG, "BOOT_RESUME_NOTIFICATION");
    }
}
