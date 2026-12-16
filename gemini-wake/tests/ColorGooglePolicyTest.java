package pl.wskakuj.geminiwake;
public class ColorGooglePolicyTest {
    public static void main(String[] args){
        if(!ColorGooglePolicy.validPair(35005,"123456")||ColorGooglePolicy.validPair(0,"123456")||ColorGooglePolicy.validPair(35005,"abc123"))throw new AssertionError("Pairing");
        if(!ColorGooglePolicy.success("Result: Bundle[{enabled=true, wakeActive=true}]\nGEMINIWAKE_DONE")||ColorGooglePolicy.success("Agent not connected\nGEMINIWAKE_DONE")||ColorGooglePolicy.success("enabled=true wakeActive=true"))throw new AssertionError("Status");
        if(!ColorGooglePolicy.needsReconnect(true,true)||ColorGooglePolicy.needsReconnect(false,true)||!ColorGooglePolicy.needsReconnect(false,false))throw new AssertionError("Forced reconnect");
        if (!ColorGooglePolicy.retry(1, true, false) || !ColorGooglePolicy.retry(2, true, false)
                || ColorGooglePolicy.retry(3, true, false) || ColorGooglePolicy.retry(1, false, false)
                || ColorGooglePolicy.retry(1, true, true)) throw new AssertionError("Bounded recovery");
        String ok = "Result: Bundle[{enabled=true, pid=26371, error=, wakeError=, wakeActive=true}]\nGEMINIWAKE_DONE";
        if (!ColorGooglePolicy.success(ok)
                || ColorGooglePolicy.success(ok.replace("wakeError=", "wakeError=disconnected"))
                || !ColorGooglePolicy.success(ok.replace("error=", "error=desktop_search_failed"))
                || !ColorGooglePolicy.success(ok.replace("enabled=true", "enabled=false"))
                || ColorGooglePolicy.success(ok.replace("wakeActive=true", "wakeActive=false")))
            throw new AssertionError("Agent health");
        System.out.println("ColorGooglePolicy OK");
    }
}

