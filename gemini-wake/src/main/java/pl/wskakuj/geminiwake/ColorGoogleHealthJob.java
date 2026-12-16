// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;

/**
 * Low-frequency, Wi-Fi-only health inspection using existing recovery logic.
 * Android batches this job; it does not start the microphone or a UI.
 */
public final class ColorGoogleHealthJob extends JobService {
    private static final int ID = 23974;
    private static final long INTERVAL = 60 * 60 * 1000L;
    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (!ColorGoogleRepair.enabled(context)) {
            scheduler.cancel(ID);
            return;
        }
        if (scheduler.getPendingJob(ID) != null) return;
        NetworkRequest wifi = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
        JobInfo info = new JobInfo.Builder(ID, new ComponentName(context, ColorGoogleHealthJob.class))
                .setPeriodic(INTERVAL, 15 * 60 * 1000L)
                .setRequiredNetwork(wifi)
                .setPersisted(true)
                .build();
        scheduler.schedule(info);
    }
    @Override public boolean onStartJob(JobParameters params) {
        if (ColorGoogleRepair.enabled(this) && !ColorGoogleJob.powerSaving(this))
            ColorGoogleJob.schedule(this);
        return false;
    }
    @Override public boolean onStopJob(JobParameters params) { return false; }
}
