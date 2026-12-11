// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.os.SystemClock;

/** Main-thread visual only; no audio ownership, timer or background work. */
final class OrbView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Matrix matrix = new Matrix();
    private final int[] from = new int[3], to = new int[3], colors = new int[3];
    private Shader core, halo, highlight;
    private String phase = "STOPPED";
    private float level, cx, cy, radius;
    private long changed, hit;
    private boolean hitVisible;
    private boolean running;
    OrbView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        palette(phase, to);
        System.arraycopy(to,0,from,0,3);
        System.arraycopy(to,0,colors,0,3);
    }
    private static void palette(String state, int[] c) {
        switch (state) {
            case "STOPPED": c[0]=0xff48546e; c[1]=0xff30394f; c[2]=0xff202638; break;
            case "WAITING_CAR": c[0]=0xff527eab; c[1]=0xff435b85; c[2]=0xff38415f; break;
            case "PAUSED_AUDIO": c[0]=0xffb77934; c[1]=0xff936045; c[2]=0xff563e50; break;
            case "ASSISTANT_PENDING": case "WAITING_ASSISTANT":
                c[0]=0xff7459d9; c[1]=0xff9571cf; c[2]=0xff4b428d; break;
            default: c[0]=0xff63d7ff; c[1]=0xffa28af8; c[2]=0xffff91ef;
        }
    }
    void state(String value) {
        if (phase.equals(value)) return;
        System.arraycopy(colors,0,from,0,3);
        phase=value; palette(value,to); changed=SystemClock.elapsedRealtime();
        if (!"LISTENING".equals(value)) level=0;
        invalidate();
    }
    void running(boolean value) {
        running=value;
        if (!value) { level=0; invalidate(); }
    }
    void frame(float target, long lastHit) {
        boolean newHit=hit!=lastHit;
        hit=lastHit;
        float previous=level;
        if ("LISTENING".equals(phase)) level += (target-level)*(target>level?.45f:.10f);
        else level=0;
        long now=SystemClock.elapsedRealtime();
        boolean pulse=lastHit>0 && now>=lastHit && now-lastHit<600;
        boolean pulseChanged=pulse!=hitVisible;
        hitVisible=pulse;
        if (running && (pulseChanged || newHit || Math.abs(previous-level)>.002f || animated() && !"STOPPED".equals(phase) && !"PAUSED_AUDIO".equals(phase) || SystemClock.elapsedRealtime()-changed<400)) invalidate();
    }
    boolean animated() {
        return android.animation.ValueAnimator.areAnimatorsEnabled();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        cx=w/2f; cy=h/2f; radius=Math.min(w,h)*.36f;
        core=null; halo=null;
        if (radius>0) highlight=new RadialGradient(cx-radius*.35f,cy-radius*.42f,radius*1.35f,
                new int[]{0x7affffff,0x24ffffff,0x00ffffff},
                new float[]{0f,.42f,1f},Shader.TileMode.CLAMP);
    }
    private static int mix(int a,int b,float t) {
        return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*t),
                (int)(Color.green(a)+(Color.green(b)-Color.green(a))*t),
                (int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t));
    }
    private void updateShaders(long now, boolean animate) {
        float t=animate?Math.min(1,(now-changed)/400f):1;
        boolean dirty=core==null;
        for(int i=0;i<3;i++){int c=mix(from[i],to[i],t);if(c!=colors[i]){colors[i]=c;dirty=true;}}
        if(dirty && radius>0){
            core=new LinearGradient(cx-radius,cy+radius,cx+radius,cy-radius,colors,null,Shader.TileMode.CLAMP);
            // The strongest glow is immediately outside the sphere, not behind its opaque center.
            int glow=mix(colors[1],0xff6435f5,.55f)&0x00ffffff;
            halo=new RadialGradient(cx,cy,radius*1.38f,
                    new int[]{glow|0xa8000000,glow|0xa8000000,glow|0x70000000,glow|0x26000000,glow},
                    new float[]{0f,.73f,.84f,.94f,1f},Shader.TileMode.CLAMP);
        }
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if(radius<=0)return;
        long now=SystemClock.elapsedRealtime();
        boolean motion=running && animated();
        updateShaders(now,motion);
        boolean listening="LISTENING".equals(phase), off="STOPPED".equals(phase);
        float breath=motion&&listening?(float)(.015*Math.sin(now*2*Math.PI/3200)):0;
        float scale=1+breath+(motion&&listening?.06f*level:0);
        paint.setStyle(Paint.Style.FILL);paint.setShader(halo);paint.setAlpha(off?24:"WAITING_CAR".equals(phase)?115:"PAUSED_AUDIO".equals(phase)?95:255);
        canvas.drawCircle(cx,cy,radius*1.38f,paint);
        paint.setShader(null);paint.setAlpha(255);
        if(!off){
            float period="LOADING".equals(phase)?1600:3000;
            float cycle=motion?(now%((long)period))/period:0;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1,radius*(.016f+(listening?.025f*level:0))));
            paint.setColor(colors[1]);paint.setAlpha(100);
            canvas.drawCircle(cx,cy,radius*1.12f,paint);
            if(!"PAUSED_AUDIO".equals(phase)){
                paint.setAlpha(motion?(int)(110*(1-cycle)):70);
                canvas.drawCircle(cx,cy,radius*(1.15f+.19f*cycle),paint);
            }
            if(hit>0 && now-hit<600 && now>=hit){
                float p=motion?(now-hit)/600f:0;
                paint.setColor(Color.WHITE);paint.setAlpha((int)(220*(1-p)));
                canvas.drawCircle(cx,cy,radius*(1.06f+.28f*p),paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);paint.setShader(core);
        matrix.reset();matrix.setScale(scale,scale,cx,cy);core.setLocalMatrix(matrix);
        canvas.drawCircle(cx,cy,radius*scale,paint);
        if(highlight!=null){
            highlight.setLocalMatrix(matrix);paint.setShader(highlight);paint.setAlpha(off?35:210);
            canvas.drawCircle(cx,cy,radius*scale,paint);
        }
        paint.setShader(null);paint.setAlpha(255);
    }
}
