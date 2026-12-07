// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake.probe;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;

/** Explicit user-triggered feasibility test; no recording, service, or root access. */
public final class MainActivity extends Activity {
    private static final String TAG = "GeminiWakeProbe";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private Button now, delayed, cancel;
    private boolean pending;
    private boolean executing;
    private final Runnable request = () -> {
        pending = false;
        execute();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, p);
        TextView title = new TextView(this);
        title.setTextSize(25);
        title.setText("GeminiWake Probe 0.0.1");
        layout.addView(title);
        TextView explanation = new TextView(this);
        explanation.setText("Test wywolania domyslnego asystenta. Nie zmienia ustawien i nie uzywa mikrofonu. W tescie opoznionym wroc do pulpitu lub wygas ekran przed uplywem 8 sekund. Wynik accepted oznacza tylko zaakceptowanie zadania przez Androida; sprawdz faktyczne okno Gemini.");
        layout.addView(explanation);
        status = new TextView(this);
        status.setTextSize(16);
        String service = Settings.Secure.getString(getContentResolver(), "voice_interaction_service");
        status.setText("Assistant: " + service + "\nReady");
        layout.addView(status);
        now = new Button(this);
        now.setText("Otworz Gemini teraz");
        now.setOnClickListener(v -> execute());
        layout.addView(now);
        delayed = new Button(this);
        delayed.setText("Test za 8 sekund");
        delayed.setOnClickListener(v -> {
            pending = true;
            status.setText("Test za 8 sekund. Wroc do pulpitu lub wygas ekran.");
            refreshButtons();
            handler.postDelayed(request, 8000);
            Log.i(TAG, "DELAYED_REQUEST_SCHEDULED");
        });
        layout.addView(delayed);
        cancel = new Button(this);
        cancel.setText("Anuluj test");
        cancel.setOnClickListener(v -> {
            handler.removeCallbacks(request);
            pending = false;
            status.setText("Cancelled");
            refreshButtons();
        });
        layout.addView(cancel);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
        refreshButtons();
    }
    private void refreshButtons() {
        now.setEnabled(!pending && !executing);
        delayed.setEnabled(!pending && !executing);
        cancel.setEnabled(pending && !executing);
    }
    private void execute() {
        if (executing || isFinishing() || isDestroyed()) return;
        executing = true;
        refreshButtons();
        status.setText("Requesting...");
        new Thread(() -> {
            CtsProtocol.Result result = CtsProtocol.requestAssistantSession();
            String message = "accepted=" + result.success + " | " + result.detail;
            Log.i(TAG, message);
            handler.post(() -> {
                if (isDestroyed()) return;
                executing = false;
                status.setText(message + "\nCzy Gemini rzeczywiscie pojawil sie na ekranie?");
                refreshButtons();
            });
        }, "gemini-probe").start();
    }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
