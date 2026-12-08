// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class UpdateJob extends JobService {
    private final ConcurrentHashMap<Integer, AtomicBoolean> running = new ConcurrentHashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    @Override public boolean onStartJob(JobParameters params) {
        AtomicBoolean cancelled = new AtomicBoolean();
        running.put(params.getJobId(), cancelled);
        new Thread(() -> {
            boolean retry = UpdateClient.run(getApplicationContext(),
                    params.getExtras().getBoolean("manual"), cancelled);
            main.post(() -> {
                if (running.remove(params.getJobId(), cancelled) && !cancelled.get())
                    jobFinished(params, retry);
            });
        }, "geminiwake-update").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        AtomicBoolean stopped = running.remove(params.getJobId());
        if (stopped != null) stopped.set(true);
        return params.getExtras().getBoolean("manual") || UpdateScheduler.enabled(this);
    }
}
