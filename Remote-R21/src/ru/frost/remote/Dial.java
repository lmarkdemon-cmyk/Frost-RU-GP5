package ru.frost.remote;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import org.json.JSONObject;
import static ru.frost.remote.MainActivity.*;

/** Gesture changes stay local until release. A tap opens an exact, cancellable editor. */
final class Dial extends View {
    final MainActivity a;
    final PresetSync.Snapshot snapshot;
    final PresetSync owner;
    final JSONObject spec;
    final int index,base,min,max,step,slot,id,tint;
    final String label;
    final TextView readout;
    final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int slop;
    private int value, pointer=-1;
    private float x,y;
    private boolean moved,vertical;
    Dial(MainActivity a,int index,JSONObject spec,TextView readout,int tint){
        super(a);this.a=a;this.index=index;this.spec=spec;this.readout=readout;this.tint=tint;
        slot=a.selected;id=a.type[slot];owner=a.presets;snapshot=owner.shown;
        base=value=a.values[slot][index];min=spec.optInt("min");max=spec.optInt("max");step=Math.max(1,spec.optInt("step",1));
        slop=ViewConfiguration.get(a).getScaledTouchSlop();
        String raw=spec.optString("name");
        label=LabFx.title(id,raw,a.title(raw));
        setFocusable(true);setClickable(true);setEnabled(a.editable);
        setOnClickListener(v->open());update(base);
    }
    boolean current(){
        return isAttachedToWindow()&&owner==a.presets&&snapshot==owner.shown&&slot==a.selected&&id==a.type[slot]&&a.editable&&!a.busy&&!a.tunerPage;
    }
    int snap(float v){
        if(v>=max)return max;
        return Math.min(max,min+Math.max(0,Math.round((v-min)/step))*step);
    }
    String formatted(int v){return LabFx.dial(id,spec.optString("name"),v,a.format(spec,v));}
    void update(int v){
        value=v;
        String text=formatted(v);readout.setText(text);
        setContentDescription(label+", "+text);invalidate();
    }
    void commit(int v){
        if(!current()){update(base);return;}
        update(v);if(v!=base)a.set(21,index,v);
    }
    void cancelGesture(){
        if(pointer==-1)return;
        pointer=-1;a.dragging=false;setPressed(false);update(base);
        if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
    }
    @Override protected void onDetachedFromWindow(){cancelGesture();super.onDetachedFromWindow();}
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(!current()||a.dragging)return false;
            pointer=e.getPointerId(0);x=e.getX();y=e.getY();moved=false;a.dragging=true;
            getParent().requestDisallowInterceptTouchEvent(true);setPressed(true);invalidate();return true;
        }
        if(pointer==-1)return false;
        int i=e.findPointerIndex(pointer);
        if(i<0||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN||!current()){
            cancelGesture();return true;
        }
        float dx=e.getX(i)-x,dy=y-e.getY(i);
        if(!moved&&Math.max(Math.abs(dx),Math.abs(dy))>slop){
            moved=true;vertical=Math.abs(dy)>=Math.abs(dx);
        }
        if(moved){
            float delta=vertical?dy:dx;
            int v=snap(base+Math.copySign(Math.max(0f,Math.abs(delta)-slop),delta)*(max-min)/a.dp(155));
            if(v!=value)update(v);
        }
        if(action==MotionEvent.ACTION_UP){
            pointer=-1;a.dragging=false;setPressed(false);getParent().requestDisallowInterceptTouchEvent(false);
            if(moved)commit(value);else performClick();
        }
        return true;
    }
    @Override public boolean performClick(){return super.performClick();}
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(SeekBar.class.getName());info.setScrollable(true);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,min,max,value));
        if(value<max)info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        if(value>min)info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args){
        if(current()&&(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)){
            commit(Math.min(max,Math.max(min,base+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?step:-step))));return true;
        }return super.performAccessibilityAction(action,args);
    }
    void open(){
        if(!current())return;
        LinearLayout content=a.box(1);
        content.setPadding(a.dp(20),a.dp(12),a.dp(20),0);
        TextView number=a.txt(formatted(base),28,tint,true);
        number.setGravity(Gravity.CENTER);content.addView(number,a.fill());a.gap(content,12);
        SeekBar bar=new SeekBar(a);bar.setContentDescription(label);bar.setMax(max-min);bar.setProgress(base-min);
        bar.setThumbTintList(ColorStateList.valueOf(tint));bar.setProgressTintList(ColorStateList.valueOf(tint));
        int[] temp={base};
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int progress,boolean user){
                temp[0]=snap(min+progress);number.setText(formatted(temp[0]));
            }
            public void onStopTrackingTouch(SeekBar b){b.setProgress(temp[0]-min);}
        });
        LinearLayout controls=a.box(0);
        controls.addView(a.icon("minus","Уменьшить",WHITE,v->bar.setProgress(Math.max(0,temp[0]-min-step))),a.lp(a.dp(48),a.dp(48)));
        controls.addView(bar,new LinearLayout.LayoutParams(0,a.dp(50),1));
        controls.addView(a.icon("plus","Увеличить",WHITE,v->bar.setProgress(Math.min(max-min,temp[0]-min+step))),a.lp(a.dp(48),a.dp(48)));
        content.addView(controls,a.fill());a.gap(content,9);
        int def=spec.optInt("initial",base);
        content.addView(a.button("По умолчанию  ·  "+formatted(def),false,v->bar.setProgress(def-min)),a.fill());
        a.prompt=new AlertDialog.Builder(a).setTitle(label).setView(content)
            .setNegativeButton("Отмена",null).setPositiveButton("Применить",(d,j)->{
                if(current())commit(temp[0]);else a.toast("Цепочка изменилась. Выбери параметр ещё раз.");
            }).show();
    }
    void fill(int color){pen.setShader(null);pen.setColor(color);pen.setStyle(Paint.Style.FILL);}
    void line(int color,float width){fill(color);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(width);pen.setStrokeCap(Paint.Cap.ROUND);}
    final RectF ring=new RectF(-31,-31,31,31);
    final Shader edge=new LinearGradient(-9,-21,10,25,new int[]{0xff707b88,0xff363e49,0xff131b24,0xff2d3642},null,Shader.TileMode.CLAMP);
    final Shader surface=new LinearGradient(0,-20,4,21,0xff424d5b,0xff19222e,Shader.TileMode.CLAMP);
    @Override protected void onDraw(Canvas c){
        int save=c.save();float size=Math.min(getWidth(),getHeight())/80f;
        c.translate(getWidth()/2f,getHeight()/2f);c.scale(size,size);
        float progress=(float)(value-min)/Math.max(1,max-min);
        float angle=270f*progress;
        line(0xff35414f,3.4f);c.drawArc(ring,135,270,false,pen);
        if(progress>0){line(tint,3.5f);c.drawArc(ring,135,angle,false,pen);}
        c.save();c.rotate(-135);
        for(int j=0;j<=24;j++){
            line(j<=progress*24?tint:0xff526074,j%6==0?1.65f:.93f);
            c.drawLine(0,-36,0,j%6==0?-39:-37,pen);c.rotate(11.25f);
        }
        c.restore();
        fill(0x88000000);c.drawCircle(0,2,26.5f,pen);
        fill(WHITE);pen.setShader(edge);c.drawCircle(0,0,25.5f,pen);
        fill(0xff101720);c.drawCircle(0,0,23.6f,pen);
        fill(WHITE);pen.setShader(surface);c.drawCircle(0,0,22.5f,pen);
        if(isPressed()||isFocused()){line(tint,2);c.drawCircle(0,0,25,pen);}
        c.rotate(angle-135f);
        line(0x99000000,4.5f);c.drawLine(0,-10,0,-21,pen);
        line(tint,2.7f);c.drawLine(0,-11,0,-21,pen);
        c.restoreToCount(save);
    }
}
