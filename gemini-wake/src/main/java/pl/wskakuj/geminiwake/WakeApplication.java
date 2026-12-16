// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.PowerManager;

/** Recover promptly on unlock when an earlier restart had to wait for the user. */
public final class WakeApplication extends Application {
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                ColorGoogleJob.afterUnlock(context);
            } else if (PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(intent.getAction())) {
                if (ColorGoogleJob.powerSaving(context)) ColorGoogleJob.markPowerRecovery(context);
                else ColorGoogleJob.resumePending(context);
            }
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        IntentFilter filter = new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(power, filter, Context.RECEIVER_NOT_EXPORTED);
        if (ColorGoogleJob.powerSaving(this)) ColorGoogleJob.markPowerRecovery(this);
        ColorGoogleHealthJob.schedule(this);
    }
}
