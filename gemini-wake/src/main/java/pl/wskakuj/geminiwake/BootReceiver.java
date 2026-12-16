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
    static boolean shellEligible(Context context) {
        SharedPreferences p=context.getSharedPreferences(WakeService.PREFS,Context.MODE_PRIVATE);
        return ResumePolicy.shouldShellResume(eligible(context),p.getBoolean("boot_shell",false),ColorGoogleRepair.enabled(context));
    }
    static void cancelNotice(Context context) {
        context.getSystemService(NotificationManager.class).cancel(NOTICE);
    }
    private static Intent resumeIntent(Context context) {
        return new Intent(context, BootResumeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    static void showResumeNotice(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Wznowienie po restarcie",
                NotificationManager.IMPORTANCE_DEFAULT));
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            PendingIntent open = PendingIntent.getActivity(context, 18, resumeIntent(context),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            PendingIntent start = PendingIntent.getForegroundService(context, 19,
                    WakeService.internal(context, WakeService.BOOT_START),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Action resume = new Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(context, android.R.drawable.ic_btn_speak_now),
                    "Wznów bez okna", start).setAuthenticationRequired(true).build();
            nm.notify(NOTICE, new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_wake_notification)
                    .setContentTitle("Wznów GeminiWake")
                    .setContentText("Wznowienie nasłuchu wymaga potwierdzenia.")
                    .setContentIntent(open)
                    .addAction(resume)
                    .setAutoCancel(false)
                    .build());
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        boolean replaced = Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction());
        if (!replaced && !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        UpdateScheduler.configure(context);
        ColorGoogleRepair.cleanupIfIdle(context);
        ColorGoogleJob.schedule(context);
        ColorGoogleHealthJob.schedule(context);
        if (replaced) {
            UpdateClient.afterReplacement(context);
            if (WakeService.active) return;
        }
        // Repair can run without opening any window or starting a microphone service.
        if (AssistantRepair.enabled(context)) AssistantRepair.restoreIfMissing(context, "boot_completed");
        if (!eligible(context)) {
            Log.i(WakeService.TAG, "BOOT_RESUME_SKIPPED");
            return;
        }
        showResumeNotice(context);
        SharedPreferences p = context.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE);
        UserManager user = context.getSystemService(UserManager.class);
        if (!shellEligible(context) && ResumePolicy.shouldAutoOpen(eligible(context), p.getBoolean("boot_auto", false),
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
