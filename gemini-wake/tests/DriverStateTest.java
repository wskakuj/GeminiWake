// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;
public final class DriverStateTest {
    private static void check(boolean yes) { if (!yes) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        DriverState state = new DriverState();
        check(!state.matches(0));
        state.update(true);
        long first = state.awaitConnected();
        check(state.matches(first));
        state.update(true);
        check(state.matches(first));
        state.update(false);
        check(!state.matches(first));
        state.update(true);
        long second = state.awaitConnected();
        check(second != first && state.matches(second) && !state.matches(first));
        state.update(false);
        java.util.concurrent.atomic.AtomicBoolean interrupted = new java.util.concurrent.atomic.AtomicBoolean();
        Thread t = new Thread(() -> {
            try { state.awaitConnected(); throw new AssertionError("unexpected wake"); }
            catch (InterruptedException expected) { interrupted.set(true); }
        });
        t.start(); t.interrupt(); t.join(1000);
        check(!t.isAlive() && interrupted.get());
        System.out.println("DriverStateTest passed");
    }
}
