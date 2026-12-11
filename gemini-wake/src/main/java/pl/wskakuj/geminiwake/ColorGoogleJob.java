// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.PowerManager;

/** One-shot repair; no periodic polling. A pending power-saver recovery survives ordinary process death. */
public final class ColorGoogleJob extends JobService {
    private static final int ID=23973;
    private static final String PENDING="color_google_reconnect_pending";
    private volatile Thread thread;
    static boolean powerSaving(Context c) {
        PowerManager manager=c.getSystemService(PowerManager.class);
        return manager!=null && manager.isPowerSaveMode();
    }
    static boolean pending(Context c) { return ColorGoogleRepair.prefs(c).getBoolean(PENDING,false); }
    static void schedule(Context c) { enqueue(c,pending(c),false); }
    static void force(Context c) {
        if(!ColorGoogleRepair.enabled(c))return;
        ColorGoogleRepair.prefs(c).edit().putBoolean(PENDING,true).apply();
        enqueue(c,true,false);
    }
    static void markPowerRecovery(Context c) {
        if(!ColorGoogleRepair.enabled(c))return;
        if(!pending(c))ColorGoogleRepair.prefs(c).edit().putBoolean(PENDING,true).apply();
        // Queue one deferred job in case ColorOS kills the app before the exit broadcast.
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(scheduler.getPendingJob(ID)==null)enqueue(c,true,true);
    }
    static void resumePending(Context c) {
        if(ColorGoogleRepair.enabled(c)&&pending(c)&&!powerSaving(c))enqueue(c,true,false);
    }
    static void resumePendingIfIdle(Context c) {
        if(c.getSystemService(JobScheduler.class).getPendingJob(ID)==null)resumePending(c);
    }
    private static void enqueue(Context c,boolean force,boolean deferred) {
        if(!ColorGoogleRepair.enabled(c))return;
        JobInfo.Builder job=new JobInfo.Builder(ID,new ComponentName(c,ColorGoogleJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setMinimumLatency(deferred?60000:8000)
                .setBackoffCriteria(60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL);
        if(!force)job.setOverrideDeadline(60000);
        c.getSystemService(JobScheduler.class).schedule(job.build());
    }
    static void cancel(Context c) {
        ColorGoogleRepair.prefs(c).edit().remove(PENDING).apply();
        c.getSystemService(JobScheduler.class).cancel(ID);
        ColorGoogleRepair.cleanup(c);
    }
    @Override public boolean onStartJob(JobParameters params) {
        final boolean force=pending(this);
        thread=new Thread(()->{
            boolean retry=false;
            try {
                if(!ColorGoogleRepair.enabled(this))return;
                if(ColorGooglePolicy.deferReconnect(force,powerSaving(this))) { retry=true; return; }
                if(AssistantRepair.enabled(this))AssistantRepair.restoreIfMissing(this,"colorgoogle_recovery");
                boolean ok=ColorGoogleRepair.restore(this,force);
                if(force && ok)ColorGoogleRepair.prefs(this).edit().remove(PENDING).apply();
            } finally { jobFinished(params,retry); }
        },"colorgoogle-restore");
        thread.start();return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        Thread t=thread;if(t!=null)t.interrupt();
        ColorGoogleRepair.cleanup(this);
        return pending(this)&&ColorGoogleRepair.enabled(this);
    }
}
