// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

/** Connection generations prevent a rapid disconnect/reconnect from reusing a stale capture. */
final class DriverState {
    private boolean connected;
    private long epoch;
    synchronized void update(boolean value) {
        if (connected != value) {
            connected = value;
            epoch++;
            notifyAll();
        }
    }
    synchronized long awaitConnected() throws InterruptedException {
        while (!connected) wait();
        return epoch;
    }
    synchronized boolean matches(long expected) { return connected && epoch == expected; }
}
