// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Runs once after boot, or on explicit request. Never loops or launches an activity. */
public final class ColorGoogleJob extends JobService {
    private static final int ID=23973;
    private volatile Thread thread;
    static void schedule(Context c) {
        if(!ColorGoogleRepair.enabled(c))return;
        c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(ID,new ComponentName(c,ColorGoogleJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setMinimumLatency(8000).setOverrideDeadline(60000).build());
    }
    static void cancel(Context c) {
        c.getSystemService(JobScheduler.class).cancel(ID);
        ColorGoogleRepair.cleanup(c);
    }
    @Override public boolean onStartJob(JobParameters params) {
        thread=new Thread(()->{try{ColorGoogleRepair.restore(this);}finally{jobFinished(params,false);}},"colorgoogle-restore");
        thread.start();return true;
    }
    @Override public boolean onStopJob(JobParameters params) {Thread t=thread;if(t!=null)t.interrupt();ColorGoogleRepair.cleanup(this);return false;}
}
