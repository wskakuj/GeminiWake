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
import android.widget.SeekBar;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView sensitivity, boostLabel, bootInfo, stats, repairInfo;

    private SeekBar threshold, boost;
    private CheckBox test, eco, bootResume, bootAuto, bootShell, repairGoogle, autoUpdates;
    private CheckBox driverMode;
    private Button driverDevice;
    private TextView updateInfo;
    private android.widget.ProgressBar updateProgress;
    private Button toggle, manual, pairButton;
    private TextView colorGoogleInfo;
    private CheckBox colorGoogleAuto;
    private WakeDashboard dashboard;
    private WakeDashboard.Section mode, appearance, detection, startup, assistant, diagnostics, updates;
    private TextView modeHint, detectionHint;
    private long lastToggle;
    private SharedPreferences prefs;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { render(); ui.postDelayed(this, 500); }
    };

    private boolean visualRunning;
    private final android.graphics.Rect orbVisible = new android.graphics.Rect();
    private final android.view.Choreographer.FrameCallback visual = new android.view.Choreographer.FrameCallback() {
        @Override public void doFrame(long time) {
            if (!visualRunning) return;
            boolean visible=dashboard.orb.isShown() && dashboard.orb.getGlobalVisibleRect(orbVisible)
                    && hasWindowFocus();
            WakeService.levelWanted=visible && WakeService.active && "LISTENING".equals(WakeService.phase);
            if(visible) dashboard.orb.frame(WakeService.micLevel, WakeService.lastHitAt);
            else WakeService.micLevel=0;
            android.view.Choreographer.getInstance().postFrameCallback(this);
        }
    };
    @Override public void onCreate(Bundle state) {
        setTheme(WakeDashboard.isDark(this)
                ? (WakeDashboard.isSystemTheme(this) ? R.style.WakeDashboardSystemDark : R.style.WakeDashboard)
                : R.style.WakeDashboardLight);
        super.onCreate(state);
        prefs = getSharedPreferences(WakeService.PREFS, MODE_PRIVATE);
        dashboard = new WakeDashboard(this, state == null ? null : state.getBundle("sections"));
        toggle = dashboard.toggle;
        toggle.setOnClickListener(v -> {
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastToggle < 750) return;
            lastToggle = now;
            if (WakeService.active) disarm(); else arm();
        });
        mode = dashboard.new Section(dashboard.page, "mode", "Tryb pracy", "", R.drawable.gw_car);
        LinearLayout layout = mode.body;
        driverMode = new CheckBox(this);
        driverMode.setId(R.id.gw_driver);
        driverMode.setText("Nasłuch tylko w samochodzie");
        driverMode.setChecked(prefs.getBoolean("driver_mode", false));
        layout.addView(driverMode);
        driverDevice = new Button(this);
        driverDevice.setAllCaps(false);
        driverDevice.setText(prefs.getString("driver_name", "Wybierz sparowane urządzenie Bluetooth"));
        driverDevice.setOnClickListener(v -> chooseCar());
        layout.addView(driverDevice);
        TextView driverHelp = new TextView(this);
        driverHelp.setText("Wybierz zestaw używany do rozmów. Po rozłączeniu mikrofon wyłączy się automatycznie.");
        layout.addView(driverHelp);
        modeHint = new TextView(this);
        modeHint.setText("Aby zmienić tryb lub samochód, najpierw wyłącz GeminiWake.");
        layout.addView(modeHint);
        WakeDashboard.Section settings = dashboard.new Section(dashboard.page, "settings",
                "Ustawienia", "Nasłuch, integracje i aktualizacje", R.drawable.gw_settings);
        settings.body.setPadding(0, 0, 0, 0);
        appearance = dashboard.new Section(settings.body, "appearance", "Wygląd", "", R.drawable.gw_settings);
        RadioGroup themes = new RadioGroup(this);
        String[] keys = {"dark", "light", "system"};
        String[] titles = {"Ciemny OLED", "Jasny", "Systemowy"};
        String chosen = prefs.getString("ui_theme", "dark");
        for (int i=0;i<keys.length;i++) {
            RadioButton radio = new RadioButton(this); radio.setId(android.view.View.generateViewId());
            radio.setText(titles[i]); radio.setTag(keys[i]); themes.addView(radio);
            if (keys[i].equals(chosen)) radio.setChecked(true);
        }
        appearance.body.addView(themes);
        appearance.describe("light".equals(chosen) ? "Jasny" : "system".equals(chosen) ? "Systemowy · "+(WakeDashboard.isDark(this)?"ciemny":"jasny") : "Ciemny OLED");
        themes.setOnCheckedChangeListener((group,id)->{
            android.view.View v=group.findViewById(id);
            if(v != null && !v.getTag().equals(prefs.getString("ui_theme","dark"))) {
                prefs.edit().putString("ui_theme",(String)v.getTag()).apply(); recreate();
            }
        });
        detection = dashboard.new Section(settings.body, "detection", "Nasłuch",
                "Czułość i ECO", R.drawable.gw_wave);
        layout = detection.body;
        detectionHint = new TextView(this);
        detectionHint.setText("Aby zmienić ustawienia nasłuchu, najpierw wyłącz GeminiWake.");
        layout.addView(detectionHint);
        sensitivity = new TextView(this);
        layout.addView(sensitivity);
        threshold = new SeekBar(this);
        threshold.setId(R.id.gw_threshold);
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
        boost.setId(R.id.gw_boost);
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
        test.setId(R.id.gw_test);
        test.setText("Tryb testowy · wykrywaj frazę bez otwierania Gemini");
        test.setChecked(prefs.getBoolean("test", false));
        layout.addView(test);
        eco = new CheckBox(this);
        eco.setId(R.id.gw_eco);
        eco.setText("Oszczędzanie energii (ECO)");
        eco.setChecked(prefs.getBoolean("eco", false));
        layout.addView(eco);
        TextView ecoDesc = new TextView(this);
        ecoDesc.setText("Eksperymentalnie ogranicza pracę modelu podczas ciszy. Mikrofon pozostaje aktywny. Jeśli pomija frazę, wyłącz ECO.");
        layout.addView(ecoDesc);
        startup = dashboard.new Section(settings.body, "startup", "Po restarcie",
                "Wznawianie nasłuchu", R.drawable.gw_clock);
        layout = startup.body;
        bootResume = new CheckBox(this);
        bootResume.setText("Wznów po restarcie telefonu lub przerwaniu nasłuchu przez system");
        bootResume.setChecked(prefs.getBoolean("boot_resume", false));
        layout.addView(bootResume);
        bootAuto = new CheckBox(this);
        bootAuto.setText("Automatyczne wznowienie po odblokowaniu (mały panel)");
        bootAuto.setChecked(prefs.getBoolean("boot_auto", false));
        layout.addView(bootAuto);
        bootShell=new CheckBox(this);bootShell.setText("Wznawiaj bez okna przez lokalne ADB (eksperymentalne)");
        bootShell.setChecked(prefs.getBoolean("boot_shell",false));layout.addView(bootShell);
        bootShell.setOnCheckedChangeListener((v,enabled)->{if(enabled&&!ColorGoogleRepair.enabled(this)){v.setChecked(false);toast("Najpierw włącz przywracanie ColorGoogle.");return;} prefs.edit().putBoolean("boot_shell",enabled).apply();render();});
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
        assistant = dashboard.new Section(settings.body, "assistant", "Asystent i ColorGoogle",
                "Przycisk zasilania i lokalne ADB", R.drawable.gw_power);
        layout = assistant.body;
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
        Button chooseAssistant = new Button(this);
        chooseAssistant.setText("Wybierz domyślnego asystenta");
        chooseAssistant.setOnClickListener(v -> {
            try {
                startActivity(new Intent("android.settings.VOICE_INPUT_SETTINGS"));
            } catch (android.content.ActivityNotFoundException | SecurityException e) {
                toast("Otwórz ustawienia domyślnego asystenta w systemie.");
            }
        });
        layout.addView(chooseAssistant);
        TextView colorTitle=new TextView(this); colorTitle.setText("ColorGoogle"); colorTitle.setTextSize(20); layout.addView(colorTitle);
        colorGoogleAuto=new CheckBox(this); colorGoogleAuto.setText("Przywracaj ColorGoogle po restarcie i oszczędzaniu energii"); layout.addView(colorGoogleAuto);
        colorGoogleAuto.setChecked(ColorGoogleRepair.enabled(this));
        colorGoogleAuto.setOnCheckedChangeListener((b,enabled)->{
            if(enabled && !ColorGoogleRepair.paired(this)){b.setChecked(false);toast("Najpierw sparuj lokalne ADB.");return;}
            prefs.edit().putBoolean(ColorGoogleRepair.AUTO,enabled).apply();
            if(enabled) ColorGoogleJob.schedule(this); else ColorGoogleJob.cancel(this);
            ColorGoogleHealthJob.schedule(this);
            render();
        });
        pairButton=new Button(this); pairButton.setText("Sparuj lokalne ADB"); pairButton.setOnClickListener(v->pairDialog()); layout.addView(pairButton);
        colorGoogleInfo=new TextView(this); layout.addView(colorGoogleInfo);
        Button repairColor=new Button(this); repairColor.setText("Przywróć ColorGoogle teraz");
        repairColor.setOnClickListener(v->{if(ColorGoogleRepair.enabled(this))ColorGoogleJob.force(this);else toast("Włącz przywracanie po sparowaniu.");}); layout.addView(repairColor);
        diagnostics = dashboard.new Section(settings.body, "diagnostics", "Diagnostyka",
                "Test asystenta i czas pracy", R.drawable.gw_chart);
        layout = diagnostics.body;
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
            prefs.edit().putString("last_status", "Manual: " + result.detail)
                    .putBoolean("assistant_failed", !result.success).apply();
            android.util.Log.i(WakeService.TAG, "MANUAL accepted=" + result.success + " " + result.detail);
            render();
        });
        layout.addView(manual);
        stats = new TextView(this);
        stats.setTextSize(15);
        layout.addView(stats);
        updates = dashboard.new Section(settings.body, "updates", "Aktualizacje",
                "Wersja 0.4.6 · GitHub", R.drawable.gw_update);
        layout = updates.body;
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
        for (WakeDashboard.Section group : new WakeDashboard.Section[]{mode, appearance, detection, startup,
                assistant, diagnostics, updates}) dashboard.styleControls(group.body);
        driverMode.setOnCheckedChangeListener((button, checked) -> render());
        setContentView(dashboard.root);
        if (state != null) dashboard.scroll.post(() -> dashboard.scroll.scrollTo(0, state.getInt("scroll")));
        render();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBundle("sections", dashboard.expandedSections());
        out.putInt("scroll", dashboard.scroll.getScrollY());
    }

    private void showThreshold() {
        sensitivity.setText("Próg detekcji: " + String.format(java.util.Locale.US, "%.2f",
                (threshold.getProgress() + 5) / 100f) + " (niższy = większa czułość)");
    }
    private void showBoost() {
        boostLabel.setText("Waga frazy: " + String.format(java.util.Locale.US, "%.1f",
                1f + boost.getProgress() / 10f) + " (wyższa = większa czułość)");
    }
    private void render() {
        boolean listening = WakeService.active;
        boolean driver = driverMode.isChecked();
        String device = prefs.getString("driver_name", "Wybierz zestaw Bluetooth");
        String phrase = "Hey Google";
        dashboard.state(listening, WakeService.phase, test.isChecked(), phrase,
                prefs.getString("driver_name", "wybrany w ustawieniach"), driver);
        mode.describe(driver ? "Tylko w samochodzie · " + device : "Nasłuch ciągły");
        mode.setStatus(driver && !android.bluetooth.BluetoothAdapter.checkBluetoothAddress(prefs.getString("driver_address","")) ? -1 : 1);
        detection.describe(String.format(java.util.Locale.forLanguageTag("pl-PL"),"Próg %.2f · waga %.1f",
                (threshold.getProgress()+5)/100f,1f+boost.getProgress()/10f)
                +(eco.isChecked()?" · ECO":"")+(test.isChecked()?" · test":""));
        detection.setStatus(test.isChecked()?-1:1);
        startup.describe(bootResume.isChecked()?"Wznowienie włączone":"Wyłączone");
        startup.setStatus(!bootResume.isChecked()?0:bootShell.isChecked()&&!ColorGoogleRepair.enabled(this)
                ||bootAuto.isChecked()&&!bootShell.isChecked()&&!Settings.canDrawOverlays(this)?-1:1);
        String currentService=AssistantRepair.current(this);
        boolean googleOk=AssistantPolicy.GOOGLE.equals(currentService);
        boolean failed = prefs.getBoolean("assistant_failed", false);
        assistant.describe((failed ? "Ostatnia próba nieudana" : googleOk?"Wybrano Google":AssistantPolicy.missing(currentService)?"Brak usługi głosowej":"Inna usługa głosowa")
                +(ColorGoogleRepair.paired(this)?" · ADB sparowane":""));
        assistant.setStatus(googleOk && !failed ? 1 : -1);
        updates.describe("Wersja 0.4.6 · automatyczne "+(autoUpdates.isChecked()?"wł.":"wył."));
        updates.setStatus(autoUpdates.isChecked()?1:0);
        modeHint.setVisibility(listening ? android.view.View.VISIBLE : android.view.View.GONE);
        detectionHint.setVisibility(listening ? android.view.View.VISIBLE : android.view.View.GONE);
        manual.setEnabled(!listening);
        threshold.setEnabled(!listening);
        test.setEnabled(!listening); boost.setEnabled(!listening); eco.setEnabled(!listening);
        driverMode.setEnabled(!listening); driverDevice.setEnabled(!listening && driverMode.isChecked());
        bootShell.setEnabled(bootResume.isChecked() && ColorGoogleRepair.enabled(this));
        bootAuto.setEnabled(bootResume.isChecked() && !bootShell.isChecked());
        if (startup.body.isShown()) bootInfo.setText("Po restarcie: " + (!bootResume.isChecked() ? "wyłączone"
                : BootReceiver.shellEligible(this) || (bootShell.isChecked() && ColorGoogleRepair.enabled(this))
                    ? "próba bez okna przez lokalne ADB; powiadomienie awaryjne"
                    : bootAuto.isChecked() && Settings.canDrawOverlays(this)
                    ? "mały panel po pierwszym odblokowaniu; powiadomienie awaryjne"
                    : "przycisk Wznów bez okna w powiadomieniu")
                + "\nStop anuluje automatyczne wznowienie. Tryb testowy nie wznawia się po restarcie.");
        if (assistant.body.isShown()) {
            String service = AssistantRepair.current(this);
            repairInfo.setText("Usługa głosowa: " + (AssistantPolicy.missing(service) ? "BRAK"
                    : AssistantPolicy.GOOGLE.equals(service) ? "Google skonfigurowany" : "Inna usługa (bez zmian)")
                    + "\nUprawnienie ADB WRITE_SECURE_SETTINGS: "
                    + (AssistantRepair.permitted(this) ? "nadane" : "brak")
                    + "\nNaprawa tylko pustego ustawienia, gdy Google jest domyślnym asystentem."
                    + (failed && googleOk ? "\nJeśli błąd się powtarza, wybierz Brak, a następnie ponownie Google." : ""));
            colorGoogleInfo.setText((ColorGoogleRepair.paired(this)?"Sparowano lokalne ADB":"Nie sparowano lokalnego ADB")
                    +"\n"+prefs.getString("color_google_status","Nie konfigurowano")
                    +"\n"+prefs.getString("boot_shell_status","Wznowienie bez okna: nie testowano")
                    +"\nADB Wi-Fi jest włączane tylko na czas próby. W przypadku awarii sprawdź je w ustawieniach.");
        }
        if (updates.body.isShown()) {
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
        dashboard.setStats(duration(s.captureMs),prefs.getInt("session_hits",0),s.cpuPercent());
        diagnostics.describe("Sesja "+duration(s.captureMs)+String.format(java.util.Locale.forLanguageTag("pl-PL")," · CPU %.1f%%",s.cpuPercent()));
        if (!diagnostics.body.isShown()) return;
        stats.setText("Czas usługi: " + duration(s.elapsedMs)
                + "\nCzas nasłuchiwania: " + duration(s.captureMs)
                + "\nCzas CPU procesu: " + duration(s.cpuMs)
                + String.format(java.util.Locale.US, "\nŚrednie CPU: %.1f%% jednego rdzenia", s.cpuPercent())
                + "\nTo czas CPU, nie pomiar poboru baterii."
                + "\nNaprawy: " + prefs.getInt("recovery_count", 0)
                + "\nOstatnie zdarzenia:\n" + RecoveryHistory.read(prefs));
    }
    private static String duration(long ms) {
        long seconds = Math.max(0, ms / 1000);
        return String.format(java.util.Locale.US, "%02d:%02d:%02d",
                seconds / 3600, (seconds / 60) % 60, seconds % 60);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void toast(String text){android.widget.Toast.makeText(this,text,android.widget.Toast.LENGTH_LONG).show();}
    private void disarm(){
        prefs.edit().putBoolean("armed",false).apply(); BootReceiver.cancelNotice(this);
        try{startService(WakeService.internal(this,WakeService.STOP));}catch(RuntimeException ignored){}
    }
    private void pairDialog(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(8),dp(20),dp(8));
        TextView help=new TextView(this);
        help.setText("Włącz debugowanie bezprzewodowe. W podzielonym ekranie otwórz opcję parowania kodem w ustawieniach Androida. Wpisz port PAROWANIA (nie port połączenia) i sześciocyfrowy kod. To daje GeminiWake uprawnienia ADB shell; używane tylko do przywracania ColorGoogle.");
        panel.addView(help);
        android.widget.EditText port=new android.widget.EditText(this);port.setHint("Port parowania");port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);panel.addView(port);
        android.widget.EditText code=new android.widget.EditText(this);code.setHint("Kod parowania");code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);panel.addView(code);
        new android.app.AlertDialog.Builder(this).setTitle("Lokalne ADB").setView(panel)
                .setNeutralButton("Opcje programisty",(d,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)))
                .setNegativeButton("Anuluj",null).setPositiveButton("Sparuj",(d,w)->{
                    try{int number=Integer.parseInt(port.getText().toString());String secret=code.getText().toString();
                        code.setText("");new Thread(()->ColorGoogleRepair.pair(getApplicationContext(),number,secret),"colorgoogle-pair").start();}
                    catch(NumberFormatException e){toast("Nieprawidłowy port");}
                }).show();
    }
    private void chooseCar() {
        if (!DriverMonitor.permitted(this)) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 11);
            return;
        }
        try {
            android.bluetooth.BluetoothManager bm = getSystemService(android.bluetooth.BluetoothManager.class);
            android.bluetooth.BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            if (adapter == null || !adapter.isEnabled()) { toast("Włącz Bluetooth i wybierz urządzenie ponownie"); return; }
            java.util.ArrayList<android.bluetooth.BluetoothDevice> devices = new java.util.ArrayList<>(adapter.getBondedDevices());
            if (devices.isEmpty()) { toast("Brak sparowanych urządzeń Bluetooth"); return; }
            devices.sort(java.util.Comparator.comparing(d -> java.util.Objects.toString(d.getName(), d.getAddress()), String.CASE_INSENSITIVE_ORDER));
            String[] labels = new String[devices.size()];
            for (int i=0;i<devices.size();i++) labels[i] = java.util.Objects.toString(devices.get(i).getName(), devices.get(i).getAddress()) + " • " + devices.get(i).getAddress();
            new android.app.AlertDialog.Builder(this).setTitle("Zestaw głośnomówiący").setItems(labels,(d,which)->{
                android.bluetooth.BluetoothDevice device=devices.get(which);
                String name=java.util.Objects.toString(device.getName(),device.getAddress());
                prefs.edit().putString("driver_address",device.getAddress()).putString("driver_name",name).apply();
                driverDevice.setText(name);
                render();
            }).setNegativeButton("Anuluj",null).show();
        } catch (RuntimeException e) { toast("Nie można odczytać listy Bluetooth"); }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 11 && DriverMonitor.permitted(this)) chooseCar();
        if (requestCode == 10) toast("Po nadaniu uprawnień naciśnij Włącz GeminiWake.");
    }

    private void arm() {
        java.util.ArrayList<String> permissions = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            permissions.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        if (driverMode.isChecked() && !DriverMonitor.permitted(this)) permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (!permissions.isEmpty()) {
            requestPermissions(permissions.toArray(new String[0]), 10);
            return; // User presses Start explicitly after granting.
        }
        if (driverMode.isChecked() && !android.bluetooth.BluetoothAdapter.checkBluetoothAddress(prefs.getString("driver_address", ""))) {
            mode.expand(true);
            chooseCar();
            return;
        }
        prefs.edit().putBoolean("driver_mode",driverMode.isChecked()).apply();
        int phrase = 0;
        float t = (threshold.getProgress() + 5) / 100f;
        float score = 1f + boost.getProgress() / 10f;
        boolean onlyTest = test.isChecked();
        boolean energySaving = eco.isChecked();
        prefs.edit().putInt("phrase", phrase).putFloat("threshold", t).putFloat("score", score).putBoolean("test", onlyTest).putBoolean("eco", energySaving).apply();
        try {
            startForegroundService(WakeService.internal(this,WakeService.START)
                    .putExtra("phrase", phrase).putExtra("threshold", t).putExtra("score", score).putExtra("test", onlyTest).putExtra("eco", energySaving));
        } catch (RuntimeException error) {
            prefs.edit().putString("last_status", "START_ERROR: " + error).apply();
        }
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        ColorGoogleRepair.cleanupIfIdle(this);
        ColorGoogleJob.resumePendingIfIdle(this);
        ColorGoogleHealthJob.schedule(this);
        if (AssistantRepair.enabled(this)) AssistantRepair.restoreIfMissing(this, "app_resume");
        UpdateScheduler.configure(this);
        UpdateScheduler.checkSoon(this);
        visualRunning=true;
        WakeService.levelWanted=false;
        dashboard.orb.running(true);
        android.view.Choreographer.getInstance().postFrameCallback(visual);
        ui.post(refresh);
    }
    @Override protected void onPause() {
        visualRunning=false;
        WakeService.levelWanted=false; WakeService.micLevel=0;
        android.view.Choreographer.getInstance().removeFrameCallback(visual);
        dashboard.orb.running(false);
        ui.removeCallbacks(refresh); super.onPause();
    }
}


