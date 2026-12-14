// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Log;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.io.*;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Date;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/** Opt-in, same-device TLS only. No generic shell interface, no external script. */
final class ColorGoogleRepair {
    static final String AUTO = "color_google_auto", PAIRED = "color_google_paired";
    private static final String WIFI = "adb_wifi_enabled", WRAP = "geminiwake_adb_wrap";
    private static String command(boolean force) {
        return (ColorGooglePolicy.needsReconnect(force,true) ? "if true; then " :
            "if ! content call --user 0 --uri content://dev.evoker.homeholdcts.desktopsearch --method status | grep -q 'wakeActive=true'; then ") +
            "content call --user 0 --uri content://dev.evoker.homeholdcts.desktopsearch --method stop >/dev/null; " +
            "i=0; while pidof colorgoogle-search >/dev/null; do i=$((i+1)); [ \"$i\" -lt 10 ] || exit 1; sleep 1; done; " +
            "apk=$(pm path --user 0 dev.evoker.homeholdcts | sed -n 's/^package://p' | head -n 1); " +
            "test -r \"$apk\" || exit 1; export CLASSPATH=\"$apk\"; " +
            "nohup app_process / --nice-name=colorgoogle-search dev.evoker.homeholdcts.DesktopSearchAgent </dev/null >/dev/null 2>&1 & sleep 3; fi; " +
            "content call --user 0 --uri content://dev.evoker.homeholdcts.desktopsearch --method status; echo GEMINIWAKE_DONE";
    }
    private static final java.util.concurrent.atomic.AtomicBoolean BUSY = new java.util.concurrent.atomic.AtomicBoolean();
    private ColorGoogleRepair() {}
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE); }
    static boolean enabled(Context c) { return prefs(c).getBoolean(AUTO,false) && prefs(c).getBoolean(PAIRED,false); }
    static boolean paired(Context c) { return prefs(c).getBoolean(PAIRED,false); }
    static void status(Context c, String s) { prefs(c).edit().putString("color_google_status",s).apply(); Log.i(WakeService.TAG,"COLORGOOGLE "+s); }
    static boolean wifi(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        for (android.net.Network n : cm.getAllNetworks()) {
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            if (cap != null && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        }
        return false;
    }
    static boolean installed(Context c) {
        try { c.getPackageManager().getPackageInfo("dev.evoker.homeholdcts",0); return true; }
        catch (Exception e) { return false; }
    }
    private static boolean wifiDebug(Context c) { return Settings.Global.getInt(c.getContentResolver(),WIFI,0)==1; }
    private static void setWifi(Context c, boolean on) {
        if (!Settings.Global.putInt(c.getContentResolver(),WIFI,on?1:0)) throw new SecurityException("WRITE_SECURE_SETTINGS");
    }
    static void cleanupIfIdle(Context c) { if(!BUSY.get()) cleanup(c); }
    static void cleanup(Context c) {
        if (prefs(c).getBoolean("color_google_owns_wifi",false)) {
            try { setWifi(c,false); prefs(c).edit().putBoolean("color_google_owns_wifi",false).commit(); }
            catch (RuntimeException e) { status(c,"Wyłącz debugowanie bezprzewodowe ręcznie"); }
        }
    }
    private static final class Manager extends AbsAdbConnectionManager {
        private final PrivateKey key; private final Certificate certificate;
        Manager(Context c) throws Exception {
            byte[][] material = identity(c);
            key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(material[0]));
            certificate = CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(material[1]));
            java.util.Arrays.fill(material[0],(byte)0);
            setApi(Build.VERSION.SDK_INT); setTimeout(8, TimeUnit.SECONDS); setThrowOnUnauthorised(true);
        }
        @Override protected PrivateKey getPrivateKey() { return key; }
        @Override protected Certificate getCertificate() { return certificate; }
        @Override protected String getDeviceName() { return "GeminiWake"; }
    }
    /** Persist encrypted software RSA identity; Android Keystore owns the AES wrapping key. */
    private static synchronized byte[][] identity(Context c) throws Exception {
        AtomicFile file = new AtomicFile(new File(c.getNoBackupFilesDir(),"colorgoogle-adb.enc"));
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (!ks.containsAlias(WRAP)) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(WRAP,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        SecretKey wrap = (SecretKey)ks.getKey(WRAP,null);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        if (file.getBaseFile().exists()) {
            byte[] bytes=file.readFully();
            if (bytes.length<29 || bytes.length>16384) throw new IOException("Invalid identity");
            cipher.init(Cipher.DECRYPT_MODE,wrap,new GCMParameterSpec(128,bytes,0,12));
            byte[] decoded=cipher.doFinal(bytes,12,bytes.length-12);
            try (DataInputStream in=new DataInputStream(new ByteArrayInputStream(decoded))) {
                int a=in.readInt(); if(a<=0||a>8192)throw new IOException("Invalid key");
                byte[] key=new byte[a]; in.readFully(key);
                int b=in.readInt(); if(b<=0||b>8192)throw new IOException("Invalid certificate");
                byte[] cert=new byte[b]; in.readFully(cert); return new byte[][]{key,cert};
            } finally { java.util.Arrays.fill(decoded,(byte)0); }
        }
        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA"); g.initialize(2048); KeyPair kp=g.generateKeyPair();
        X500Name name=new X500Name("CN=GeminiWake Local ADB");
        long now=System.currentTimeMillis();
        Certificate cert=new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(
                name,new BigInteger(128,new SecureRandom()).abs().add(BigInteger.ONE),new Date(now-86400000L),
                new Date(now+10L*365*86400000L),name,kp.getPublic()).build(new JcaContentSignerBuilder("SHA256withRSA").build(kp.getPrivate())));
        byte[] priv=kp.getPrivate().getEncoded(), pub=cert.getEncoded();
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(raw)){out.writeInt(priv.length);out.write(priv);out.writeInt(pub.length);out.write(pub);}
        cipher.init(Cipher.ENCRYPT_MODE,wrap);
        if(cipher.getIV().length!=12)throw new IOException("Invalid IV");
        FileOutputStream out=file.startWrite();
        try{out.write(cipher.getIV());out.write(cipher.doFinal(raw.toByteArray()));file.finishWrite(out);}
        catch(Exception e){file.failWrite(out);throw e;}
        return new byte[][]{priv,pub};
    }
    static void pair(Context c, int port, String code) {
        if (!ColorGooglePolicy.validPair(port,code)||!wifiDebug(c)||!wifi(c)) {status(c,"Włącz ADB Wi-Fi i wpisz port oraz kod parowania");return;}
        if (!BUSY.compareAndSet(false,true)) return;
        status(c,"Parowanie...");
        try (Manager m = new Manager(c)) {
            if (!m.pair("127.0.0.1",port,code)) throw new IOException("Pairing");
            prefs(c).edit().putBoolean(PAIRED,true).apply();
            status(c,"Sparowano. Możesz włączyć automatyczne przywracanie.");
        } catch(Exception e) { status(c,"Nie udało się sparować ("+e.getClass().getSimpleName()+")"); }
        finally { BUSY.set(false); }
    }
    private static void bootStatus(Context c,String text){prefs(c).edit().putString("boot_shell_status",text).apply();Log.i(WakeService.TAG,"BOOT_SHELL "+text);}
    private static String shellCommand(Manager m,String command,String marker) throws Exception {
        try(AdbStream stream=m.openStream("shell:"+command);InputStream in=stream.openInputStream()){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[512];
            while(out.size()<8192){int n=in.read(buffer);if(n<0)break;out.write(buffer,0,n);String s=out.toString("UTF-8");if(s.contains(marker))return s;}
            return out.toString("UTF-8");
        }
    }
    private static void resumeWake(Context c,Manager m,ExecutorService shell) throws Exception {
        if(!BootReceiver.shellEligible(c)||WakeService.active)return;
        android.app.KeyguardManager kg=c.getSystemService(android.app.KeyguardManager.class);
        if(kg==null||kg.isKeyguardLocked()){bootStatus(c,"Wznowienie wymaga odblokowania");return;}
        Future<String> result=shell.submit(()->shellCommand(m,
                "am start-foreground-service --user 0 -n pl.wskakuj.geminiwake/.WakeService -a pl.wskakuj.geminiwake.BOOT_SHELL; echo GEMINIWAKE_BOOT_DONE",
                "GEMINIWAKE_BOOT_DONE"));
        try {
            String output=result.get(8,TimeUnit.SECONDS);
            if(output.contains("Error")||output.contains("Exception")||!output.contains("GEMINIWAKE_BOOT_DONE")){bootStatus(c,"System nie pozwolił na start; użyj powiadomienia");return;}
            long deadline=android.os.SystemClock.elapsedRealtime()+5000;
            while(!WakeService.active&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(200);
            bootStatus(c,WakeService.active?"Usługa uruchomiona bez okna; sprawdź mikrofon":"Brak potwierdzenia startu; użyj powiadomienia");
        } catch(Exception e){bootStatus(c,"Nie uruchomiono usługi bez okna");}
        finally{result.cancel(true);}
    }
    /** Discovery accepts only the local interface, then the TCP connection uses loopback. */
    private static int port(Context c) throws Exception {
        CountDownLatch latch=new CountDownLatch(1); AtomicInteger p=new AtomicInteger(-1);
        AdbMdns mdns=new AdbMdns(c,AdbMdns.SERVICE_TYPE_TLS_CONNECT,(host,port)->{
            if(host!=null && port>0)try {
                if(java.net.NetworkInterface.getByInetAddress(host)!=null){p.set(port);latch.countDown();}
            }catch(Exception ignored){}
        });
        mdns.start();
        try{if(!latch.await(10,TimeUnit.SECONDS))throw new IOException("Port TLS nie został wykryty");return p.get();}
        finally{mdns.stop();}
    }
    static void warn(Context c){
        if(c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
        nm.createNotificationChannel(new android.app.NotificationChannel("colorgoogle_repair","ColorGoogle",android.app.NotificationManager.IMPORTANCE_DEFAULT));
        android.app.PendingIntent open=android.app.PendingIntent.getActivity(c,38,new android.content.Intent(c,MainActivity.class),android.app.PendingIntent.FLAG_IMMUTABLE|android.app.PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(38,new android.app.Notification.Builder(c,"colorgoogle_repair").setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Nie przywrócono ColorGoogle").setContentText("Sprawdź Wi-Fi, parowanie i stan debugowania w ustawieniach.").setContentIntent(open).setAutoCancel(true).build());
    }
    static boolean restore(Context c,boolean force) {
        if (!enabled(c)||!AssistantRepair.permitted(c)||!installed(c)||!wifi(c)) {status(c,"Brak Wi-Fi, uprawnienia lub ColorGoogle");return false;}
        if(!BUSY.compareAndSet(false,true))return false;
        ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor();
        ExecutorService shell=Executors.newSingleThreadExecutor();
        try {
            cleanup(c);
            if(!wifiDebug(c)){
                prefs(c).edit().putBoolean("color_google_owns_wifi",true).commit();
                setWifi(c,true);
            }
            watchdog.schedule(()->cleanup(c),55,TimeUnit.SECONDS);
            status(c,force?"Ponowne podłączanie ColorGoogle...":"Przywracanie ColorGoogle...");
            try(Manager m=new Manager(c)){
                int port=port(c);
                if(!enabled(c)||Thread.currentThread().isInterrupted())throw new InterruptedException();
                if(!m.connect("127.0.0.1",port) && !m.isConnected())throw new IOException("ADB");
                if(!enabled(c)||Thread.currentThread().isInterrupted())throw new InterruptedException();
                Future<String> result=shell.submit(()->{
                    try(AdbStream stream=m.openStream("shell:"+command(force));InputStream in=stream.openInputStream()){
                        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[512];
                        while(out.size()<8192){
                            int n=in.read(buffer);if(n<0)break;out.write(buffer,0,n);
                            String s=out.toString("UTF-8");if(s.contains("GEMINIWAKE_DONE"))return s;
                        }
                        return out.toString("UTF-8");
                    }
                });
                String out;
                try{out=result.get(18,TimeUnit.SECONDS);}finally{result.cancel(true);}
                if(!ColorGooglePolicy.success(out))
                    throw new IOException("Agent nieaktywny");
                status(c,"Agent ColorGoogle połączony");
                if (BootReceiver.shellEligible(c)) resumeWake(c,m,shell);
                c.getSystemService(android.app.NotificationManager.class).cancel(38);
                return true;
            }
        } catch(Exception e){status(c,"Nie przywrócono ColorGoogle ("+e.getClass().getSimpleName()+")"); return false; }
        finally{shell.shutdownNow();watchdog.shutdownNow();cleanup(c);BUSY.set(false);}
    }
}

