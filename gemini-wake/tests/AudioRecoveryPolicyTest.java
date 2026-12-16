package pl.wskakuj.geminiwake;
public class AudioRecoveryPolicyTest {
    public static void main(String[] args) {
        if (AudioRecoveryPolicy.canRetry(0) || AudioRecoveryPolicy.canRetry(6))
            throw new AssertionError("bounded retries");
        for (int i = 1; i <= 5; i++)
            if (!AudioRecoveryPolicy.canRetry(i) || AudioRecoveryPolicy.delay(i) <= 0)
                throw new AssertionError("retry " + i);
        if (AudioRecoveryPolicy.STALL_MS != 5000L || AudioRecoveryPolicy.delay(5) != 30000L)
            throw new AssertionError("watchdog and backoff");
        System.out.println("AudioRecoveryPolicy OK");
    }
}
