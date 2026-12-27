package ru.frost.remote;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import static ru.frost.remote.MainActivity.*;

final class CabinetViews {
    static final int[] COLORS={0xff5de1f7,0xff83dafd,0xfff4bb61,0xff8cacf9,0xfff4995f,
            0xffdfbc83,0xff99dbb5,0xfffb927b,0xffb59bfa};

    static View card(MainActivity a,int index,View.OnClickListener select){
        boolean cover=index<0;
        CabinetBank.Model m=cover?null:CabinetBank.models[index];
        int tint=cover?ACC:COLORS[index];
        LinearLayout card=a.box(0),labels=a.box(1);
        card.setPadding(a.dp(11),a.dp(7),a.dp(11),a.dp(7));
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(a.dp(cover?64:57));
        GradientDrawable bg=a.frame(cover?0xff102736:PANEL,13,cover?0xff25617a:LINE);
        card.setBackground(select!=null?a.press(bg,13):bg);
        card.addView(new Speaker(a,cover?'4':m.layout.charAt(0),tint),a.lp(a.dp(42),a.dp(41)));
        a.gap(card,11);
        String name=cover?"Celestion  ·  IR-2":m.title;
        String detail=cover?"9 кабинетов в приложении":m.mode;
        labels.addView(a.txt(name,15,WHITE,true),a.fill());a.gap(labels,3);
        labels.addView(a.txt(detail,11,cover?ACC:MUTED,false),a.fill());
        card.addView(labels,a.flex());a.gap(card,5);
        if(!cover){
            TextView size=a.txt(m.layout,12,tint,true);
            size.setBackground(a.panel((tint&0xffffff)|0x18000000,7));
            size.setPadding(a.dp(7),a.dp(5),a.dp(7),a.dp(5));card.addView(size);
        }
        if(select!=null){
            ImageView arrow=new ImageView(a);arrow.setImageDrawable(new Glyph(a,"right",cover?ACC:MUTED,17));
            a.gap(card,6);card.addView(arrow,a.lp(a.dp(17),a.dp(17)));
            card.setContentDescription(name+", "+detail+(cover?"":", "+m.layout));
            card.setFocusable(true);card.setOnClickListener(select);
        }
        return card;
    }

    static final class Speaker extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final char count;final int tint;
        Speaker(MainActivity a,char count,int tint){super(a);this.count=count;this.tint=tint;}
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/44f,getHeight()/44f);
            int top=count=='2'?9:2;
            paint.setColor(tint);c.drawRoundRect(1,top,43,44-top,4,4,paint);
            paint.setColor(0xff131922);c.drawRoundRect(2.7f,top+1.7f,41.3f,42.3f-top,3,3,paint);
            if(count=='1')cone(c,22,22,14);
            else for(int x=13;x<=31;x+=18){
                if(count=='2')cone(c,x,22,7.5f);
                else {cone(c,x,13.5f,7);cone(c,x,30.5f,7);}
            }
        }
        void cone(Canvas c,float x,float y,float r){
            paint.setColor(tint);c.drawCircle(x,y,r,paint);
            paint.setColor(0xff0b0e16);c.drawCircle(x,y,r-1.2f,paint);
            paint.setColor(tint);paint.setAlpha(76);c.drawCircle(x,y,r-2,paint);
            paint.setColor(tint);c.drawCircle(x,y,r*.33f,paint);
        }
    }

    static final class Graph extends View {
        final float[] values;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path curve=new Path(),area=new Path();
        final int tint;
        final float density;
        Shader shade;
        Graph(MainActivity a,byte[] record,int tint){
            super(a);this.tint=tint;values=CabinetBank.response(record);
            setBackground(a.panel(PANEL,13));density=getResources().getDisplayMetrics().density;
            setContentDescription("АЧХ кабинета от 80 Гц до 10 кГц относительно максимума");
        }
        float x(double ratio){return 35*density+(getWidth()-55*density)*(float)ratio;}
        float y(float level){return 16*density-(getHeight()-45*density)*level/36;}
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            curve.reset();area.reset();
            for(int i=0;i<values.length;i++){
                float px=x((float)i/(values.length-1)),py=y(values[i]);
                if(i==0)curve.moveTo(px,py);else curve.lineTo(px,py);
            }
            area.set(curve);area.lineTo(x(1),y(-36));area.lineTo(x(0),y(-36));area.close();
            shade=new LinearGradient(0,y(0),0,y(-36),0x55000000|(tint&0xffffff),0x00ffffff,Shader.TileMode.CLAMP);
        }
        @Override protected void onDraw(Canvas c){
            pen.setShader(null);pen.setStyle(Paint.Style.FILL);pen.setTextSize(10*density);
            pen.setStrokeWidth(.7f*density);pen.setTextAlign(Paint.Align.RIGHT);
            for(int i=0;i<=36;i+=12){
                pen.setColor(LINE);c.drawLine(x(0),y(-i),x(1),y(-i),pen);
                pen.setColor(MUTED);c.drawText(Integer.toString(-i),x(0)-6*density,y(-i)+3*density,pen);
            }
            pen.setTextAlign(Paint.Align.CENTER);
            for(int f:new int[]{80,250,1000,4000,10000}){
                float px=x(Math.log(f/80.0)/Math.log(125));
                pen.setColor(LINE);c.drawLine(px,y(0),px,y(-36),pen);pen.setColor(MUTED);
                c.drawText(f>=1000?f/1000+"к":Integer.toString(f),px,y(-36)+17*density,pen);
            }
            pen.setColor(tint);pen.setShader(shade);c.drawPath(area,pen);
            pen.setShader(null);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.7f*density);
            pen.setStrokeJoin(Paint.Join.ROUND);c.drawPath(curve,pen);
        }
    }
}
