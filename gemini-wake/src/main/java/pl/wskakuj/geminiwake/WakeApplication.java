// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.PowerManager;

/** Only observes Android's power-saver transition while the process exists. */
public final class WakeApplication extends Application {
    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(intent.getAction())) {
                if (ColorGoogleJob.powerSaving(context)) ColorGoogleJob.markPowerRecovery(context);
                else ColorGoogleJob.resumePending(context);
            }
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        registerReceiver(power,new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),Context.RECEIVER_NOT_EXPORTED);
        if (ColorGoogleJob.powerSaving(this)) ColorGoogleJob.markPowerRecovery(this);
    }
}
