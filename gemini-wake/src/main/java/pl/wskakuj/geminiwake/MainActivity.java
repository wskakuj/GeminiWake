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
    private TextView status, sensitivity, boostLabel, bootInfo, stats, repairInfo;
    private RadioGroup phrases;
    private RadioButton google, gemini;
    private SeekBar threshold, boost;
    private CheckBox test, eco, bootResume, bootAuto, repairGoogle, autoUpdates;
    private TextView updateInfo;
    private android.widget.ProgressBar updateProgress;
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
        title.setText("GeminiWake 0.3.2");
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
        eco = new CheckBox(this);
        eco.setText("Tryb energooszczędny (eksperymentalny)");
        eco.setChecked(prefs.getBoolean("eco", false));
        layout.addView(eco);
        TextView ecoDesc = new TextView(this);
        ecoDesc.setText("Rzadsze odpytywanie mikrofonu i stanu audio. Model i czułość bez zmian. Może zwiększyć opóźnienie.");
        layout.addView(ecoDesc);
        bootResume = new CheckBox(this);
        bootResume.setText("Wznów po restarcie, jeśli nasłuchiwanie było włączone");
        bootResume.setChecked(prefs.getBoolean("boot_resume", false));
        layout.addView(bootResume);
        bootAuto = new CheckBox(this);
        bootAuto.setText("Automatyczne wznowienie po odblokowaniu (mały panel)");
        bootAuto.setChecked(prefs.getBoolean("boot_auto", false));
        layout.addView(bootAuto);
        Button overlay = new Button(this);
        overlay.setText("Ustaw uprawnienie do wyświetlania nad innymi aplikacjami");
        overlay.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException error) {
                android.widget.Toast.makeText(this, "Otwórz ustawienia specjalnych uprawnień ręcznie.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
        layout.addView(overlay);
        bootInfo = new TextView(this);
        layout.addView(bootInfo);
        bootResume.setOnCheckedChangeListener((b, enabled) -> {
            prefs.edit().putBoolean("boot_resume", enabled).apply();
            if (!enabled) BootReceiver.cancelNotice(this);
            render();
        });
        bootAuto.setOnCheckedChangeListener((b, enabled) -> {
            prefs.edit().putBoolean("boot_auto", enabled).apply();
            render();
        });
        repairGoogle = new CheckBox(this);
        repairGoogle.setText("Napraw brakującą usługę Google po restarcie");
        repairGoogle.setChecked(AssistantRepair.enabled(this));
        layout.addView(repairGoogle);
        repairInfo = new TextView(this);
        layout.addView(repairInfo);
        repairGoogle.setOnCheckedChangeListener((b, enabled) -> {
            prefs.edit().putBoolean(AssistantRepair.PREF, enabled).apply();
            if (enabled) AssistantRepair.restoreIfMissing(this, "opt_in");
            render();
        });
        Button repairNow = new Button(this);
        repairNow.setText("Sprawdź / przywróć usługę Google");
        repairNow.setOnClickListener(v -> {
            boolean configured = AssistantRepair.restoreIfMissing(this, "manual_repair");
            android.widget.Toast.makeText(this, configured ? "Usługa głosowa skonfigurowana"
                    : "Brak usługi lub warunków naprawy. Sprawdź uprawnienie ADB i domyślnego asystenta.",
                    android.widget.Toast.LENGTH_LONG).show();
            render();
        });
        layout.addView(repairNow);
        start = new Button(this); start.setText("Start nasluchiwania");
        start.setOnClickListener(v -> arm());
        layout.addView(start);
        stop = new Button(this); stop.setText("Stop");
        stop.setOnClickListener(v -> {
            prefs.edit().putBoolean("armed", false).apply();
            BootReceiver.cancelNotice(this);
            try {
                startService(new Intent(this, WakeService.class).setAction(WakeService.STOP));
            } catch (RuntimeException ignored) {}
        });
        layout.addView(stop);
        manual = new Button(this); manual.setText("Test otwarcia Gemini");
        manual.setOnClickListener(v -> {
            boolean missing = AssistantPolicy.missing(AssistantRepair.current(this));
            if (!AssistantRepair.restoreIfMissing(this, "manual_assistant")) {
                android.widget.Toast.makeText(this, "Brak usługi głosowej. Sprawdź ustawienie naprawy.",
                        android.widget.Toast.LENGTH_LONG).show();
                render();
                return;
            }
            if (missing) {
                android.widget.Toast.makeText(this, "Przywrócono konfigurację. Ponów test za chwilę.",
                        android.widget.Toast.LENGTH_LONG).show();
                render();
                return;
            }
            CtsProtocol.Result result = CtsProtocol.requestAssistantSession();
            prefs.edit().putString("last_status", "Manual: " + result.detail).apply();
            android.util.Log.i(WakeService.TAG, "MANUAL accepted=" + result.success + " " + result.detail);
            render();
        });
        layout.addView(manual);
        status = new TextView(this);
        status.setTextSize(16);
        layout.addView(status);
        stats = new TextView(this);
        stats.setTextSize(15);
        layout.addView(stats);
        TextView updateTitle = new TextView(this);
        updateTitle.setText("Aktualizacje z GitHub");
        updateTitle.setTextSize(20);
        layout.addView(updateTitle);
        autoUpdates = new CheckBox(this);
        autoUpdates.setText("Automatycznie pobieraj i instaluj podpisane aktualizacje (Wi-Fi)");
        autoUpdates.setChecked(prefs.getBoolean(UpdateScheduler.AUTO, false));
        layout.addView(autoUpdates);
        autoUpdates.setOnCheckedChangeListener((b, enabled) -> {
            prefs.edit().putBoolean(UpdateScheduler.AUTO, enabled).apply();
            UpdateScheduler.configure(this);
            if (enabled) UpdateScheduler.checkSoon(this);
        });
        Button permission = new Button(this);
        permission.setText("Zezwól na instalowanie aktualizacji");
        permission.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException error) {
                android.widget.Toast.makeText(this, "Otwórz ustawienia instalowania nieznanych aplikacji.",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
        layout.addView(permission);
        Button checkUpdate = new Button(this);
        checkUpdate.setText("Sprawdź i zainstaluj aktualizację");
        checkUpdate.setOnClickListener(v -> UpdateScheduler.manual(this));
        layout.addView(checkUpdate);
        updateInfo = new TextView(this);
        layout.addView(updateInfo);
        updateProgress = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        updateProgress.setMax(100);
        layout.addView(updateProgress);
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
        test.setEnabled(!listening); boost.setEnabled(!listening); eco.setEnabled(!listening);
        bootAuto.setEnabled(bootResume.isChecked());
        bootInfo.setText("Po restarcie: " + (!bootResume.isChecked() ? "wyłączone"
                : bootAuto.isChecked() && Settings.canDrawOverlays(this)
                    ? "mały panel po pierwszym odblokowaniu; powiadomienie awaryjne"
                    : "przycisk Wznów bez okna w powiadomieniu")
                + "\nStop anuluje automatyczne wznowienie. Tryb testowy nie wznawia się po restarcie.");
        String service = AssistantRepair.current(this);
        repairInfo.setText("Usługa głosowa: " + (AssistantPolicy.missing(service) ? "BRAK"
                : AssistantPolicy.GOOGLE.equals(service) ? "Google skonfigurowany" : "Inna usługa (bez zmian)")
                + "\nUprawnienie ADB WRITE_SECURE_SETTINGS: "
                + (AssistantRepair.permitted(this) ? "nadane" : "brak")
                + "\nNaprawa tylko pustego ustawienia, gdy Google jest domyślnym asystentem.");
        status.setText((listening ? WakeService.phase : "ZATRZYMANY") + "\n"
                + prefs.getString("last_status", "Gotowy") + "\nWykrycia w sesji: " + prefs.getInt("session_hits", 0)
                + "\nWznowienia mikrofonu w sesji: " + prefs.getInt("session_resumes", 0)
                + "\nWykrycia lacznie: " + prefs.getInt("hits", 0)
                + "\nDomyslny asystent: " + service);
        if (updateInfo != null) {
            updateInfo.setText((getPackageManager().canRequestPackageInstalls()
                    ? "Instalowanie aktualizacji: dozwolone" : "Instalowanie aktualizacji: wymaga zezwolenia")
                    + "\n" + prefs.getString("update_status", "Nie sprawdzano aktualizacji"));
            int percent = UpdateClient.progress;
            updateProgress.setVisibility(percent >= 0 ? android.view.View.VISIBLE : android.view.View.GONE);
            if (percent >= 0) updateProgress.setProgress(percent);
        }
        SessionMetrics m = WakeService.metrics;
        SessionMetrics.Snapshot s = m != null
                ? m.snapshot(android.os.SystemClock.elapsedRealtime(), android.os.Process.getElapsedCpuTime())
                : new SessionMetrics.Snapshot(prefs.getLong("last_elapsed_ms", 0),
                        prefs.getLong("last_capture_ms", 0), prefs.getLong("last_cpu_ms", 0));
        stats.setText("STATYSTYKI SESJI\nCzas usługi: " + duration(s.elapsedMs)
                + "\nCzas nasłuchiwania: " + duration(s.captureMs)
                + "\nCzas CPU procesu: " + duration(s.cpuMs)
                + String.format(java.util.Locale.US, "\nŚrednie CPU: %.1f%% jednego rdzenia", s.cpuPercent())
                + "\nTo czas CPU, nie pomiar poboru baterii.");
    }
    private static String duration(long ms) {
        long seconds = Math.max(0, ms / 1000);
        return String.format(java.util.Locale.US, "%02d:%02d:%02d",
                seconds / 3600, (seconds / 60) % 60, seconds % 60);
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
        boolean energySaving = eco.isChecked();
        prefs.edit().putInt("phrase", phrase).putFloat("threshold", t).putFloat("score", score).putBoolean("test", onlyTest).putBoolean("eco", energySaving).apply();
        try {
            startForegroundService(new Intent(this, WakeService.class).setAction(WakeService.START)
                    .putExtra("phrase", phrase).putExtra("threshold", t).putExtra("score", score).putExtra("test", onlyTest).putExtra("eco", energySaving));
        } catch (RuntimeException error) {
            prefs.edit().putString("last_status", "START_ERROR: " + error).apply();
        }
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        if (AssistantRepair.enabled(this)) AssistantRepair.restoreIfMissing(this, "app_resume");
        UpdateScheduler.configure(this);
        UpdateScheduler.checkSoon(this);
        ui.post(refresh);
    }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
}
