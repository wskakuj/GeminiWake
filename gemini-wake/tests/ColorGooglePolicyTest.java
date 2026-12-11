package pl.wskakuj.geminiwake;
public class ColorGooglePolicyTest {
    public static void main(String[] args){
        if(!ColorGooglePolicy.validPair(35005,"123456")||ColorGooglePolicy.validPair(0,"123456")||ColorGooglePolicy.validPair(35005,"abc123"))throw new AssertionError("Pairing");
        if(!ColorGooglePolicy.success("Result: Bundle[{enabled=true, wakeActive=true}]\nGEMINIWAKE_DONE")||ColorGooglePolicy.success("Agent not connected\nGEMINIWAKE_DONE")||ColorGooglePolicy.success("enabled=true wakeActive=true"))throw new AssertionError("Status");
        if(!ColorGooglePolicy.needsReconnect(true,true)||ColorGooglePolicy.needsReconnect(false,true)||!ColorGooglePolicy.needsReconnect(false,false))throw new AssertionError("Forced reconnect");
        if(!ColorGooglePolicy.deferReconnect(true,true)||ColorGooglePolicy.deferReconnect(true,false)||ColorGooglePolicy.deferReconnect(false,true))throw new AssertionError("Power saver deferral");
        System.out.println("ColorGooglePolicy OK");
    }
}

