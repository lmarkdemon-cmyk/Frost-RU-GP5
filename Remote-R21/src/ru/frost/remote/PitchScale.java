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
    private final RectF rim=new RectF(-148,-148,148,148);
    @Override protected void onDraw(Canvas c){
        int save=c.save();float unit=Math.min(getWidth()/300f,getHeight()/114f);
        c.translate(getWidth()/2f,getHeight()/2f+112*unit);c.scale(unit,unit);
        p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(4);
        p.setColor(0xff303e50);c.drawArc(rim,213,114,false,p);
        p.setColor(MainActivity.ACC);c.drawArc(rim,266.58f,6.84f,false,p);
        p.setTextSize(12);p.setTextAlign(Paint.Align.CENTER);
        for(int i=-25;i<=25;i++){
            c.save();c.rotate(i*2.28f);
            boolean major=i%5==0,center=i==0;
            p.setColor(center?MainActivity.ACC:major?MainActivity.MUTED:0xff52667c);
            p.setStrokeWidth(center?2.5f:major?1.6f:1f);
            c.drawLine(0,-141,0,major?-127:-135,p);
            if(center||Math.abs(i)==25||Math.abs(i)==10){
                c.translate(0,-164);c.rotate(-i*2.28f);p.setStyle(Paint.Style.FILL);p.setColor(center?MainActivity.ACC:MainActivity.MUTED);
                c.drawText(i>0?"+"+i*2:""+i*2,0,5,p);p.setStyle(Paint.Style.STROKE);
            }
            c.restore();
        }
        if(live){
            c.rotate(1.14f*Math.max(-50,Math.min(50,cents)));
            int tint=Math.abs(cents)<=3?MainActivity.ACC:MainActivity.AMBER;
            p.setColor(tint);p.setStrokeWidth(3.2f);c.drawLine(0,-148,0,-93,p);
            p.setStyle(Paint.Style.FILL);c.drawCircle(0,-148,5,p);p.setColor(MainActivity.PANEL);c.drawCircle(0,-148,2,p);
        }
        c.restoreToCount(save);
    }
}
