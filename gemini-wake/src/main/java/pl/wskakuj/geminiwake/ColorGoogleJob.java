// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.KeyguardManager;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

/** Event-driven recovery. Waiting for Wi-Fi or unlock does not consume an ADB attempt. */
public final class ColorGoogleJob extends JobService {
    private static final int ID = 23973;
    private static final String PENDING = "color_google_reconnect_pending";
    private static final String UNLOCK = "color_google_wait_unlock";
    private static final String ATTEMPTS = "color_google_attempts";
    private static final String CHECKED = "color_google_saver_checked";
    private final Handler main = new Handler(Looper.getMainLooper());
    private Thread thread;

    static boolean powerSaving(Context c) {
        PowerManager manager = c.getSystemService(PowerManager.class);
        return manager != null && manager.isPowerSaveMode();
    }

    private static boolean pending(Context c) {
        return ColorGoogleRepair.prefs(c).getBoolean(PENDING, false);
    }

    static void schedule(Context c) {
        enqueue(c, 8000);
    }

    static void force(Context c) {
        if (!ColorGoogleRepair.enabled(c)) return;
        ColorGoogleRepair.prefs(c).edit().putBoolean(PENDING, true).apply();
        enqueue(c, 8000);
    }

    static void markPowerRecovery(Context c) {
        if (!ColorGoogleRepair.enabled(c)) return;
        ColorGoogleRepair.prefs(c).edit().putBoolean(PENDING, true).apply();
        if (c.getSystemService(JobScheduler.class).getPendingJob(ID) == null)
            enqueue(c, 60000);
    }

    static void resumePending(Context c) {
        if (pending(c) && !powerSaving(c)) enqueue(c, 8000);
    }

    static void resumePendingIfIdle(Context c) {
        if (c.getSystemService(JobScheduler.class).getPendingJob(ID) == null)
            resumePending(c);
    }

    static void afterUnlock(Context c) {
        if (ColorGoogleRepair.prefs(c).getBoolean(UNLOCK, false)) enqueue(c, 2000);
    }

    private static void enqueue(Context c, long delay) {
        if (!ColorGoogleRepair.enabled(c)) return;
        ColorGoogleRepair.prefs(c).edit().remove(ATTEMPTS).remove(UNLOCK).remove(CHECKED).apply();
        // A deadline can run the job on cellular before wireless debugging is available.
        NetworkRequest wifi = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
        JobInfo job = new JobInfo.Builder(ID, new ComponentName(c, ColorGoogleJob.class))
                .setRequiredNetwork(wifi)
                .setMinimumLatency(delay)
                .setBackoffCriteria(60000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build();
        if (c.getSystemService(JobScheduler.class).schedule(job) != JobScheduler.RESULT_SUCCESS)
            ColorGoogleRepair.status(c, "System odrzucił zaplanowanie przywracania");
    }

    static void cancel(Context c) {
        ColorGoogleRepair.prefs(c).edit().remove(PENDING).remove(UNLOCK).remove(ATTEMPTS).remove(CHECKED).apply();
        c.getSystemService(JobScheduler.class).cancel(ID);
        ColorGoogleRepair.cleanupIfIdle(c);
    }

    private boolean waitForUnlock() {
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        return BootReceiver.shellEligible(this) && !WakeService.active
                && (keyguard == null || keyguard.isKeyguardLocked());
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (!ColorGoogleRepair.enabled(this)) return false;
        SharedPreferences prefs = ColorGoogleRepair.prefs(this);
        if ((prefs.getBoolean(UNLOCK, false) && waitForUnlock())
                || (prefs.getBoolean(CHECKED, false) && powerSaving(this))) {
            jobFinished(params, true);
            return true;
        }
        prefs.edit().remove(UNLOCK).apply();
        // Check a missing agent even in saver. Reserve a forced restart for saver exit.
        boolean force = pending(this) && !powerSaving(this);
        thread = new Thread(() -> {
            Thread current = Thread.currentThread();
            if (AssistantRepair.enabled(this)) AssistantRepair.restoreIfMissing(this, "colorgoogle_recovery");
            boolean connected = ColorGoogleRepair.restore(this, force);
            main.post(() -> {
                if (thread != current) return;
                thread = null;
                if (!ColorGoogleRepair.enabled(this)) {
                    jobFinished(params, false);
                    return;
                }
                if (connected && force) prefs.edit().remove(PENDING).apply();
                if (connected && waitForUnlock()) {
                    prefs.edit().putBoolean(UNLOCK, true).remove(ATTEMPTS).apply();
                    jobFinished(params, true);
                    return;
                }
                boolean completed = connected && (!BootReceiver.shellEligible(this) || WakeService.active);
                int attempts = prefs.getInt(ATTEMPTS, 0) + 1;
                boolean retry = ColorGooglePolicy.retry(attempts, true, completed);
                boolean waitForExit = pending(this) && powerSaving(this) && !retry;
                prefs.edit().putInt(ATTEMPTS, retry ? attempts : 0).putBoolean(CHECKED, waitForExit).apply();
                if (!connected && !retry) ColorGoogleRepair.warn(this);
                // Keep the deferred exit check if the app dies while saver is still on.
                jobFinished(params, retry || waitForExit);
            });
        }, "colorgoogle-restore");
        thread.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (thread != null) thread.interrupt();
        thread = null;
        return ColorGoogleRepair.enabled(this);
    }
}
