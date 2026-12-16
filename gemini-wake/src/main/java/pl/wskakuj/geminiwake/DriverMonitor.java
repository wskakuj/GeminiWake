// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;

/** Only the explicitly selected HFP device can enable capture.
 * No scanning, no outgoing connection, no periodic work while disconnected.
 */
final class DriverMonitor implements AutoCloseable {
    private final Context context;
    private final BluetoothAdapter adapter;
    private final String address;
    private final DriverState state = new DriverState();
    private BluetoothProfile proxy;
    private boolean registered, closed, binding;

    static boolean permitted(Context c) {
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }
    DriverMonitor(Context c, String address) {
        context = c;
        this.address = address;
        BluetoothManager manager = c.getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !BluetoothAdapter.checkBluetoothAddress(address) || !permitted(c))
            throw new IllegalStateException("Tryb kierowcy wymaga Bluetooth i wybranego urządzenia");
    }
    private final BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
        public void onServiceConnected(int profile, BluetoothProfile service) {
            binding = false;
            if (closed) { adapter.closeProfileProxy(profile, service); return; }
            proxy = service;
            refresh();
        }
        public void onServiceDisconnected(int profile) {
            proxy = null;
            binding = false;
            state.update(false);
            // Rebind after an OEM HFP service restart, without Bluetooth scanning.
            context.getMainExecutor().execute(() -> { if (!closed) requestProxy(); });
        }
    };
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (closed) return;
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(i.getAction())) {
                if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) != BluetoothAdapter.STATE_ON) {
                    state.update(false);
                    return;
                }
                requestProxy();
            } else {
                BluetoothDevice device = android.os.Build.VERSION.SDK_INT >= 33
                        ? i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class)
                        : i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null && address.equals(device.getAddress())
                        && i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) != BluetoothProfile.STATE_CONNECTED) {
                    state.update(false);
                    return;
                }
            }
            if (proxy == null) requestProxy();
            else refresh();
        }
    };
    void start() {
        IntentFilter filter = new IntentFilter(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        // Bluetooth broadcasts can originate from a privileged separate UID.
        // Never trust a broadcast to enable capture: verify the actual HFP proxy.
        if (android.os.Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        else context.registerReceiver(receiver, filter);
        registered = true;
        requestProxy();
    }
    private void requestProxy() {
        if (closed || binding || proxy != null || !permitted(context)) return;
        try { binding = adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET); }
        catch (RuntimeException e) { state.update(false); }
    }
    private void refresh() {
        boolean connected = false;
        try {
            if (!closed && proxy != null && permitted(context) && adapter.isEnabled()) {
                for (BluetoothDevice d : proxy.getConnectedDevices()) {
                    if (address.equals(d.getAddress())) { connected = true; break; }
                }
            }
        } catch (RuntimeException ignored) {}
        state.update(connected);
    }
    long awaitConnected() throws InterruptedException { return state.awaitConnected(); }
    boolean matches(long epoch) {
        if (!state.matches(epoch)) return false;
        if (!permitted(context)) { state.update(false); return false; }
        return true;
    }
    @Override public void close() {
        closed = true;
        state.update(false);
        if (registered) { context.unregisterReceiver(receiver); registered = false; }
        if (proxy != null) {
            try { adapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy); } catch (RuntimeException ignored) {}
            proxy = null;
        }
    }
}
