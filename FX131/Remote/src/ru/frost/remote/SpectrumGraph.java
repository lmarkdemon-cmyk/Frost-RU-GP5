package ru.frost.remote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import java.util.Arrays;

/** Twenty-five one-third-octave centres. Input levels are signed dBFS, low to high. */
final class SpectrumGraph extends View {
    private static final int N=25, FLOOR=-80;
    private static final String[] HZ={"63","125","250","500","1k","2k","4k","8k","16k"};
    private static final String[] DB={"0","−10","−20","−30","−40","−50","−60","−70","−80"};
    private static final int[] COLORS={0xffff737f,0xffffc47a,0xff64efd0,0xff55d4fa,0xff4287ee,0xff285193};
    private static final float[] STOPS={0f,.075f,.18f,.45f,.76f,1f};
    private static final long HOLD_MS=430;
    private final Paint axes=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bars=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path comparison=new Path();
    private final float[] level=new float[N], peak=new float[N];
    private final int[] target=new int[N], saved=new int[N];
    private final long[] peakUntil=new long[N];
    private final float d;
    private float left,right,top,bottom,step,half,tickBase,yOffset;
    private int labelStride;
    private boolean frozen,hasReference;
    private long lastFrame,frozenAt;

    SpectrumGraph(Context context){
        super(context);
        d=getResources().getDisplayMetrics().density;
        float scale=getResources().getConfiguration().fontScale;
        axes.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        axes.setTextSize(11*d*Math.max(.95f,Math.min(1.3f,scale)));
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeCap(Paint.Cap.ROUND);
        setMinimumHeight(Math.round(250*d));
        setContentDescription("Спектр от 63 Гц до 16 кГц, от −80 до 0 dBFS");
        clear();
    }

    void clear(){
        Arrays.fill(level,FLOOR);
        Arrays.fill(target,FLOOR);
        Arrays.fill(peak,FLOOR);
        Arrays.fill(peakUntil,0L);
        lastFrame=0;
        invalidate();
    }

    void freeze(boolean hold){
        if(frozen==hold)return;
        long now=SystemClock.uptimeMillis();
        if(hold)frozenAt=now;
        else{
            for(int i=0;i<N;i++)peakUntil[i]+=now-frozenAt;
            lastFrame=now;
        }
        frozen=hold;
        invalidate();
    }

    void update(int[] db){
        if(frozen||db==null||db.length!=N)return;
        long now=SystemClock.uptimeMillis();
        advance(now);
        for(int i=0;i<N;i++){
            int v=target[i]=Math.max(FLOOR,Math.min(0,db[i]));
            if(v>level[i])level[i]=v;
            if(v>=peak[i]){
                peak[i]=v;
                peakUntil[i]=now+HOLD_MS;
            }
        }
        postInvalidateOnAnimation();
    }

    void reference(int[] db){
        hasReference=db!=null&&db.length==N;
        if(hasReference)System.arraycopy(db,0,saved,0,N);
        trace();
        invalidate();
    }

    // A single time base keeps ballistics independent of BLE and display rates.
    private boolean advance(long now){
        long previous=lastFrame==0?now:lastFrame;
        lastFrame=now;
        boolean moving=false;
        for(int i=0;i<N;i++){
            level[i]=Math.max(target[i],level[i]-.095f*(now-previous));
            long elapsed=Math.max(0L,now-Math.max(previous,peakUntil[i]));
            peak[i]=Math.max(level[i],peak[i]-.022f*elapsed);
            moving|=level[i]>target[i]||peak[i]>level[i];
        }
        return moving;
    }

    private float x(int i){return left+(i+.5f)*step;}
    private float y(float db){return top+(bottom-top)*db/FLOOR;}

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float labelHeight=axes.descent()-axes.ascent();
        yOffset=-(axes.ascent()+axes.descent())*.5f;
        left=getPaddingLeft()+Math.max(axes.measureText("dBFS"),axes.measureText("−80"))+9*d;
        right=w-getPaddingRight()-axes.measureText("16k")*.5f-2*d;
        top=getPaddingTop()+1.5f*labelHeight+6*d;
        tickBase=h-getPaddingBottom()-axes.descent()-2*d;
        bottom=tickBase+axes.ascent()-9*d;
        step=(right-left)/N;
        half=step*.39f;
        labelStride=3*step>=axes.measureText("500")+5*d?1:2;
        if(bottom>top)bars.setShader(new LinearGradient(0,top,0,bottom,COLORS,STOPS,Shader.TileMode.CLAMP));
        trace();
    }

    private void trace(){
        comparison.rewind();
        if(!hasReference||step<=0||bottom<=top)return;
        for(int i=0;i<N;i++){
            float py=y(Math.min(0,Math.max(-90,saved[i])));
            if(i==0)comparison.moveTo(x(i),py);
            else comparison.lineTo(x(i),py);
        }
    }

    private void grid(Canvas c){
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(0xff0d151f);
        c.drawRoundRect(left,top,right,bottom,3*d,3*d,ink);
        ink.setStrokeWidth(Math.max(1f,.65f*d));
        axes.setTextAlign(Paint.Align.RIGHT);
        axes.setColor(0xffadbed0);
        c.drawText("dBFS",left-7*d,getPaddingTop()+2*d-axes.ascent(),axes);
        c.drawText("Гц",left-7*d,tickBase,axes);
        for(int i=0;i<DB.length;i++){
            float py=y(-10*i);
            ink.setColor(i%2==0?0xff334354:0xff233142);
            c.drawLine(left,py,right,py,ink);
            c.drawText(DB[i],left-7*d,py+yOffset,axes);
        }
        axes.setTextAlign(Paint.Align.CENTER);
        ink.setColor(0xff233142);
        for(int i=0;i<HZ.length;i++){
            float px=x(i*3);
            c.drawLine(px,top,px,bottom,ink);
            if(i%labelStride==0)c.drawText(HZ[i],px,tickBase,axes);
        }
    }

    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(step<=0||bottom<=top)return;
        boolean animate=!frozen&&advance(SystemClock.uptimeMillis());
        grid(c);
        float radius=Math.min(1.8f*d,half*.5f);
        ink.setStrokeWidth(Math.max(1f,1.35f*d));
        ink.setColor(0xfff5fbff);
        for(int i=0;i<N;i++){
            float px=x(i);
            if(level[i]>FLOOR)c.drawRoundRect(px-half,y(level[i]),px+half,bottom,radius,radius,bars);
            if(peak[i]>FLOOR){
                float py=y(peak[i]);
                c.drawLine(px-half*.86f,py,px+half*.86f,py,ink);
            }
        }
        if(hasReference){
            c.save();
            c.clipRect(left,top-2*d,right,bottom);
            ink.setStyle(Paint.Style.STROKE);
            ink.setColor(0xce08111d);
            ink.setStrokeWidth(3.1f*d);
            c.drawPath(comparison,ink);
            ink.setColor(0xffffcc7a);
            ink.setStrokeWidth(1.45f*d);
            c.drawPath(comparison,ink);
            c.restore();
        }
        if(animate)postInvalidateOnAnimation();
    }
}
