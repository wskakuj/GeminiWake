package pl.wskakuj.geminiwake;
public final class MicLevelTest {
    private static void near(double a,double b) { if(Math.abs(a-b)>.0001)throw new AssertionError(a+" != "+b); }
    public static void main(String[] args) {
        near(MicLevel.rms(new short[1280]),0);
        near(MicLevel.rms(new short[]{32767,-32767}),32767);
        near(MicLevel.rms(new short[]{-32768}),32768);
        near(MicLevel.rms(new short[]{3,4}),Math.sqrt(12.5));
        near(MicLevel.normalize(0),0);
        near(MicLevel.normalize(32768*.001),0);
        near(MicLevel.normalize(32768*Math.pow(10,-6/20.0)),1);
        float previous=0;
        for(int i=0;i<=32768;i+=32){float level=MicLevel.normalize(i);if(level<previous||level>1)throw new AssertionError();previous=level;}
    }
}
