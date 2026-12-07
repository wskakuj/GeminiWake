// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status, sensitivity, boostLabel;
    private RadioGroup phrases;
    private RadioButton google, gemini;
    private SeekBar threshold, boost;
    private CheckBox test;
    private Button start, stop, manual;
    private SharedPreferences prefs;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { render(); ui.postDelayed(this, 500); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(WakeService.PREFS, MODE_PRIVATE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, p);
        TextView title = new TextView(this);
        title.setTextSize(28);
        title.setText("GeminiWake 0.2.0");
        layout.addView(title);
        TextView desc = new TextView(this);
        desc.setText("Lokalne wykrywanie frazy. Mikrofon jest aktywny tylko po Start; brak zapisu audio i wysylania do sieci. Nasluchuje do Stop. Po wywolaniu Gemini wznawia nasluchiwanie, gdy audio jest wolne. Tryb testowy nie otwiera Gemini. Stale nasluchiwanie moze zwiekszyc zuzycie baterii.");
        layout.addView(desc);
        phrases = new RadioGroup(this);
        google = new RadioButton(this); google.setId(android.view.View.generateViewId());
        google.setText("Hey Google"); phrases.addView(google);
        gemini = new RadioButton(this); gemini.setId(android.view.View.generateViewId());
        gemini.setText("Hey Gemini"); phrases.addView(gemini);
        phrases.check(prefs.getInt("phrase", 0) == 1 ? gemini.getId() : google.getId());
        layout.addView(phrases);
        sensitivity = new TextView(this);
        layout.addView(sensitivity);
        threshold = new SeekBar(this);
        threshold.setMax(75);
        threshold.setProgress(Math.round(prefs.getFloat("threshold", 0.05f) * 100) - 5);
        threshold.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean user) { showThreshold(); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        layout.addView(threshold);
        showThreshold();
        boostLabel = new TextView(this);
        layout.addView(boostLabel);
        boost = new SeekBar(this);
        boost.setMax(30);
        boost.setProgress(Math.round((prefs.getFloat("score", 3.5f) - 1f) * 10));
        boost.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean user) { showBoost(); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        layout.addView(boost);
        showBoost();
        test = new CheckBox(this);
        test.setText("Tryb testowy - licz kolejne trafienia bez otwierania Gemini");
        test.setChecked(prefs.getBoolean("test", false));
        layout.addView(test);
        start = new Button(this); start.setText("Start nasluchiwania");
        start.setOnClickListener(v -> arm());
        layout.addView(start);
        stop = new Button(this); stop.setText("Stop");
        stop.setOnClickListener(v -> {
            try {
                startService(new Intent(this, WakeService.class).setAction(WakeService.STOP));
            } catch (RuntimeException ignored) {}
        });
        layout.addView(stop);
        manual = new Button(this); manual.setText("Test otwarcia Gemini");
        manual.setOnClickListener(v -> {
            CtsProtocol.Result result = CtsProtocol.requestAssistantSession();
            prefs.edit().putString("last_status", "Manual: " + result.detail).apply();
            android.util.Log.i(WakeService.TAG, "MANUAL accepted=" + result.success + " " + result.detail);
            render();
        });
        layout.addView(manual);
        status = new TextView(this);
        status.setTextSize(16);
        layout.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
        render();
    }

    private void showThreshold() {
        sensitivity.setText("Prog detekcji: " + String.format(java.util.Locale.US, "%.2f",
                (threshold.getProgress() + 5) / 100f) + " (nizszy = czulszy)");
    }
    private void showBoost() {
        boostLabel.setText("Waga frazy: " + String.format(java.util.Locale.US, "%.1f",
                1f + boost.getProgress() / 10f) + " (wyzsza = czulsza)");
    }
    private void render() {
        boolean listening = WakeService.active;
        start.setEnabled(!listening); stop.setEnabled(listening); manual.setEnabled(!listening);
        google.setEnabled(!listening); gemini.setEnabled(!listening); threshold.setEnabled(!listening);
        test.setEnabled(!listening); boost.setEnabled(!listening);
        String service = Settings.Secure.getString(getContentResolver(), "voice_interaction_service");
        status.setText((listening ? WakeService.phase : "ZATRZYMANY") + "\n"
                + prefs.getString("last_status", "Gotowy") + "\nWykrycia w sesji: " + prefs.getInt("session_hits", 0)
                + "\nWznowienia mikrofonu w sesji: " + prefs.getInt("session_resumes", 0)
                + "\nWykrycia lacznie: " + prefs.getInt("hits", 0)
                + "\nDomyslny asystent: " + service);
    }
    private void arm() {
        java.util.ArrayList<String> permissions = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            permissions.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!permissions.isEmpty()) {
            requestPermissions(permissions.toArray(new String[0]), 10);
            return; // User presses Start explicitly after granting.
        }
        int phrase = phrases.getCheckedRadioButtonId() == gemini.getId() ? 1 : 0;
        float t = (threshold.getProgress() + 5) / 100f;
        float score = 1f + boost.getProgress() / 10f;
        boolean onlyTest = test.isChecked();
        prefs.edit().putInt("phrase", phrase).putFloat("threshold", t).putFloat("score", score).putBoolean("test", onlyTest).apply();
        try {
            startForegroundService(new Intent(this, WakeService.class).setAction(WakeService.START)
                    .putExtra("phrase", phrase).putExtra("threshold", t).putExtra("score", score).putExtra("test", onlyTest));
        } catch (RuntimeException error) {
            prefs.edit().putString("last_status", "START_ERROR: " + error).apply();
        }
        render();
    }

    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
}
