// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.PersistableBundle;
import android.util.Log;

final class UpdateScheduler {
    static final String AUTO = "auto_updates";
    private static final int PERIODIC = 310, SOON = 311, MANUAL = 312;
    private static final long INTERVAL = 6 * 60 * 60 * 1000L;
    static boolean enabled(Context c) {
        return c.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE).getBoolean(AUTO, false);
    }
    static void configure(Context c) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (!enabled(c)) { jobs.cancel(PERIODIC); jobs.cancel(SOON); return; }
        if (jobs.getPendingJob(PERIODIC) == null)
            jobs.schedule(base(c, PERIODIC, false).setPeriodic(INTERVAL).setPersisted(true).build());
    }
    static void checkSoon(Context c) {
        if (!enabled(c)) return;
        long last = c.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE)
                .getLong("update_last_check", 0);
        long now = System.currentTimeMillis();
        if (last > 0 && now >= last && now - last < INTERVAL) return;
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(SOON) == null) jobs.schedule(base(c, SOON, false).build());
    }
    static void manual(Context c) {
        UpdateClient.status(c, "Sprawdzanie aktualizacji zaplanowane…");
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(MANUAL) == null && jobs.schedule(base(c, MANUAL, true).build())
                != JobScheduler.RESULT_SUCCESS)
            UpdateClient.status(c, "System odmówił zaplanowania aktualizacji.");
    }
    private static JobInfo.Builder base(Context c, int id, boolean manual) {
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("manual", manual);
        return new JobInfo.Builder(id, new ComponentName(c, UpdateJob.class))
                .setRequiredNetworkType(manual ? JobInfo.NETWORK_TYPE_ANY : JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresBatteryNotLow(!manual)
                .setExtras(extras);
    }
}
