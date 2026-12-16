package ru.frost.remote;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class PitchScale extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d=getResources().getDisplayMetrics().density;
    private boolean live;
    private float cents;
    PitchScale(Context context){super(context);}
    void show(boolean available,float value){live=available;cents=value;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),mid=w/2,span=(w-38*d)/2,y=36*d;
        p.setColor(0xff233d48);c.drawRoundRect(19*d,y-2*d,w-19*d,y+2*d,2*d,2*d,p);
        p.setColor(0xff23574f);c.drawRoundRect(mid-span*.08f,y-21*d,mid+span*.08f,y+13*d,4*d,4*d,p);
        p.setStrokeCap(Paint.Cap.ROUND);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(12*d);
        for(int i=-10;i<=10;i++){
            float x=mid+span*i/10;
            p.setStrokeWidth((i==0?2:1)*d);p.setColor(i==0?MainActivity.ACC:MainActivity.MUTED);
            c.drawLine(x,y-(i%5==0?15:7)*d,x,y+6*d,p);
            if(i%5==0)c.drawText((i>0?"+":"")+(i*5),x,y+30*d,p);
        }
        if(live){
            float x=mid+span*Math.max(-50,Math.min(50,cents))/50;
            p.setColor(Math.abs(cents)<=3?MainActivity.ACC:MainActivity.AMBER);p.setStrokeWidth(3*d);
            c.drawLine(x,y-25*d,x,y+9*d,p);c.drawCircle(x,y-25*d,5*d,p);
        }
    }
}
