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
    private CheckBox test, eco, bootResume, bootAuto, bootShell, repairGoogle, autoUpdates;
    private CheckBox driverMode;
    private Button driverDevice;
    private TextView updateInfo;
    private android.widget.ProgressBar updateProgress;
    private Button toggle, manual, pairButton;
    private TextView colorGoogleInfo;
    private CheckBox colorGoogleAuto;
    private LinearLayout advanced;
    private long lastToggle;
    private SharedPreferences prefs;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { render(); ui.postDelayed(this, 500); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(WakeService.PREFS, MODE_PRIVATE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = dp(24);
        layout.setPadding(p, p, p, p);
        layout.setBackgroundColor(0xff101319);
        TextView title = new TextView(this);
        title.setTextSize(32); title.setTextColor(0xffecf1ff); title.setTypeface(null,android.graphics.Typeface.BOLD);
        title.setText("GeminiWake");
        layout.addView(title);
        TextView desc = new TextView(this);
        desc.setText("Asystent głosowy • lokalne nasłuchiwanie");
        desc.setTextColor(0xffaeb9ce); desc.setTextSize(15);
        layout.addView(desc);
        LinearLayout hero = new LinearLayout(this); hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(24),dp(28),dp(24),dp(28));
        hero.setBackground(rounded(0xff1b2231,28));
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(-1,-2);
        heroParams.setMargins(0,dp(32),0,dp(20)); layout.addView(hero,heroParams);
        status = new TextView(this); status.setGravity(android.view.Gravity.CENTER);
        status.setTextSize(20); status.setTextColor(0xffe9efff); hero.addView(status);
        toggle = new Button(this); toggle.setAllCaps(false); toggle.setTextSize(21);
        toggle.setTypeface(null,android.graphics.Typeface.BOLD);
        toggle.setTextColor(0xff101319);
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(-1,dp(72));
        toggleParams.setMargins(0,dp(24),0,dp(4)); hero.addView(toggle,toggleParams);
        toggle.setOnClickListener(v -> {
            long now=android.os.SystemClock.elapsedRealtime(); if(now-lastToggle<750)return; lastToggle=now;
            if(WakeService.active) disarm(); else arm();
        });
        TextView note=new TextView(this); note.setText("Dźwięk pozostaje na urządzeniu.");
        note.setTextColor(0xffaeb9ce); note.setGravity(android.view.Gravity.CENTER); layout.addView(note);
        Button more=new Button(this); more.setAllCaps(false); more.setText("Ustawienia");
        more.setTextColor(0xffaeb9ce); more.setBackground(rounded(0xff101319,16));
        layout.addView(more);
        advanced=new LinearLayout(this); advanced.setOrientation(LinearLayout.VERTICAL);
        advanced.setVisibility(android.view.View.GONE); layout.addView(advanced);
        more.setOnClickListener(v->{boolean open=advanced.getVisibility()!=android.view.View.VISIBLE;
            advanced.setVisibility(open?android.view.View.VISIBLE:android.view.View.GONE);
            more.setText(open?"Zamknij ustawienia":"Ustawienia");});
        LinearLayout root=layout;
        layout=advanced;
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
        ecoDesc.setText("Eksperymentalnie: mniej pracy modelu przy ciszy, rzadsze odpytywanie i mniej blokad uśpienia. Mikrofon pozostaje aktywny. W razie pomijania frazy wyłącz ECO.");
        layout.addView(ecoDesc);
        driverMode = new CheckBox(this);
        driverMode.setText("Tryb kierowcy – tylko w samochodzie");
        driverMode.setChecked(prefs.getBoolean("driver_mode", false));
        layout.addView(driverMode);
        driverDevice = new Button(this);
        driverDevice.setAllCaps(false);
        driverDevice.setText(prefs.getString("driver_name", "Wybierz sparowane urządzenie Bluetooth"));
        driverDevice.setOnClickListener(v -> chooseCar());
        layout.addView(driverDevice);
        TextView driverHelp = new TextView(this);
        driverHelp.setText("Nasłuchiwanie tylko po połączeniu zestawu głośnomówiącego (HFP). Poza autem mikrofon jest wyłączony. Uzbrój aplikację głównym przyciskiem.");
        layout.addView(driverHelp);
        bootResume = new CheckBox(this);
        bootResume.setText("Wznów po restarcie, jeśli nasłuchiwanie było włączone");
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
        TextView colorTitle=new TextView(this); colorTitle.setText("ColorGoogle"); colorTitle.setTextSize(20); layout.addView(colorTitle);
        colorGoogleAuto=new CheckBox(this); colorGoogleAuto.setText("Przywracaj ColorGoogle po restarcie"); layout.addView(colorGoogleAuto);
        colorGoogleAuto.setChecked(ColorGoogleRepair.enabled(this));
        colorGoogleAuto.setOnCheckedChangeListener((b,enabled)->{
            if(enabled && !ColorGoogleRepair.paired(this)){b.setChecked(false);toast("Najpierw sparuj lokalne ADB.");return;}
            prefs.edit().putBoolean(ColorGoogleRepair.AUTO,enabled).apply();
            if(enabled) ColorGoogleJob.schedule(this); else ColorGoogleJob.cancel(this);
            render();
        });
        pairButton=new Button(this); pairButton.setText("Sparuj lokalne ADB"); pairButton.setOnClickListener(v->pairDialog()); layout.addView(pairButton);
        colorGoogleInfo=new TextView(this); layout.addView(colorGoogleInfo);
        Button repairColor=new Button(this); repairColor.setText("Przywróć ColorGoogle teraz");
        repairColor.setOnClickListener(v->{if(ColorGoogleRepair.enabled(this))ColorGoogleJob.schedule(this);else toast("Włącz przywracanie po sparowaniu.");}); layout.addView(repairColor);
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
        scroll.addView(root);
        scroll.setBackgroundColor(0xff101319);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});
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
        toggle.setText(listening ? "Wyłącz GeminiWake" : "Włącz GeminiWake");
        toggle.setBackground(rounded(listening?0xff9cddc2:0xffa9c7ff,24));
        manual.setEnabled(!listening);
        google.setEnabled(!listening); gemini.setEnabled(!listening); threshold.setEnabled(!listening);
        test.setEnabled(!listening); boost.setEnabled(!listening); eco.setEnabled(!listening);
        driverMode.setEnabled(!listening); driverDevice.setEnabled(!listening && driverMode.isChecked());
        bootShell.setEnabled(bootResume.isChecked() && ColorGoogleRepair.enabled(this));
        bootAuto.setEnabled(bootResume.isChecked() && !bootShell.isChecked());
        bootInfo.setText("Po restarcie: " + (!bootResume.isChecked() ? "wyłączone"
                : BootReceiver.shellEligible(this) || (bootShell.isChecked() && ColorGoogleRepair.enabled(this))
                    ? "próba bez okna przez lokalne ADB; powiadomienie awaryjne"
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
        String phrase = prefs.getInt("phrase",0)==1?"Hey Gemini":"Hey Google";
        status.setText(!listening ? "Nasłuchiwanie wyłączone" : "WAITING_CAR".equals(WakeService.phase) ? "Czeka na samochód\n"+prefs.getString("driver_name","")+"\nMikrofon wyłączony" : ("LISTENING".equals(WakeService.phase)?"Nasłuchuję":("LOADING".equals(WakeService.phase)?"Uruchamianie…":"Oczekiwanie na mikrofon"))+"\n"+phrase);
        if(colorGoogleInfo!=null)colorGoogleInfo.setText((ColorGoogleRepair.paired(this)?"Sparowano lokalne ADB":"Nie sparowano lokalnego ADB")
                +"\n"+prefs.getString("color_google_status","Nie konfigurowano")
                +"\n"+prefs.getString("boot_shell_status","Wznowienie bez okna: nie testowano")
                +"\nADB Wi-Fi jest włączane tylko na czas próby. W przypadku awarii sprawdź je w ustawieniach.");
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
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private android.graphics.drawable.GradientDrawable rounded(int color,int radius){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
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
            }).setNegativeButton("Anuluj",null).show();
        } catch (RuntimeException e) { toast("Nie można odczytać listy Bluetooth"); }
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
            toast("Wybierz zestaw głośnomówiący w ustawieniach"); return;
        }
        prefs.edit().putBoolean("driver_mode",driverMode.isChecked()).apply();
        int phrase = phrases.getCheckedRadioButtonId() == gemini.getId() ? 1 : 0;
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
        if (AssistantRepair.enabled(this)) AssistantRepair.restoreIfMissing(this, "app_resume");
        UpdateScheduler.configure(this);
        UpdateScheduler.checkSoon(this);
        ui.post(refresh);
    }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
}
