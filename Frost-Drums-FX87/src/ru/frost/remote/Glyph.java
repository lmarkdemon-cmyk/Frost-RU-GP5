package ru.frost.remote;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Small monochrome symbols on a 24-unit grid. Independent of system emoji fonts. */
final class Glyph extends Drawable {
    final int size;
    final String name;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    Glyph(Context context,String name,int color,int sizeDp){
        this.name=name;
        size=Math.round(sizeDp*context.getResources().getDisplayMetrics().density);
        setBounds(0,0,size,size);p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    @Override public int getIntrinsicHeight(){return size;}
    @Override public int getIntrinsicWidth(){return size;}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);invalidateSelf();}
    public void setAlpha(int alpha){p.setAlpha(alpha);invalidateSelf();}
    void tint(int color){p.setColor(color);invalidateSelf();}
    private void line(Canvas c,float... xy){
        path.rewind();path.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);c.drawPath(path,p);
    }
    private void dot(Canvas c,float x,float y,float r){
        p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,p);p.setStyle(Paint.Style.STROKE);
    }
    private void rect(Canvas c,float x,float y,float x1,float y1,float r){c.drawRoundRect(x,y,x1,y1,r,r,p);}
    @Override public void draw(Canvas c){
        int n=c.save();Rect b=getBounds();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
        p.setStrokeWidth(1.75f);p.setStyle(Paint.Style.STROKE);
        switch(name){
            case "drum":
                line(c,5,2,13,8);line(c,20,2,11,8);
                rect(c,2,9,22,20,2);line(c,3,12,21,12);line(c,3,17,21,17);
                line(c,6,9,6,20);line(c,18,9,18,20);break;
            case "drumStop":p.setStyle(Paint.Style.FILL);rect(c,4,4,20,20,2);break;
            case "sound":line(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);
                c.drawArc(10,7,18,17,-60,120,false,p);c.drawArc(8,4,21,20,-55,110,false,p);break;
            case "quiet":line(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);line(c,16,10,21,15);line(c,21,10,16,15);break;
            case "undoDrum":line(c,8,4,3,9,8,14);line(c,3,9,15,9);c.drawArc(10,9,21,20,-90,180,false,p);line(c,15,20,9,20);break;
            case "mark":
                p.setStrokeWidth(1.95f);
                for(int i=0;i<6;i++){
                    line(c,12,1.4f,12,8.5f,15,10.25f);
                    line(c,8.9f,3.7f,12,6.6f,15.1f,3.7f);c.rotate(60,12,12);
                }
                break;
            case "bt":line(c,5,6,17,17,11,22,11,2,17,7,5,18);break;
            case "back":line(c,10,5,3,12,10,19);line(c,4,12,21,12);break;
            case "right":line(c,9,5.5f,15.5f,12,9,18.5f);break;
            case "arrow":line(c,14,5,21,12,14,19);line(c,3,12,20,12);break;
            case "down":line(c,5.5f,9,12,15.5f,18.5f,9);break;
            case "up":line(c,5.5f,15,12,8.5f,18.5f,15);break;
            case "close":line(c,5,5,19,19);line(c,19,5,5,19);break;
            case "trash":
                line(c,3,6,21,6);line(c,9,6,9,3,15,3,15,6);
                line(c,5,6,6.5f,21,17.5f,21,19,6);
                line(c,10,10,10,17);line(c,14,10,14,17);break;
            case "check":line(c,4,12,9,17,20,6);break;
            case "plus":line(c,4,12,20,12);line(c,12,4,12,20);break;
            case "minus":line(c,4,12,20,12);break;
            case "search":c.drawCircle(10,10,7,p);line(c,15.5f,15.5f,21,21);break;
            case "play":line(c,6,3,21,12,6,21,6,3);break;
            case "gear":
                c.drawCircle(12,12,3.2f,p);
                path.rewind();for(int j=0;j<8;j++)for(int k=0;k<4;k++){
                    double a=Math.toRadians(j*45+(k==0?-14:k==1?-9:k==2?9:14)),r=k==1||k==2?10.5:8.4;
                    float x=(float)(12+r*Math.cos(a)),y=(float)(12+r*Math.sin(a));
                    if(j==0&&k==0)path.moveTo(x,y);else path.lineTo(x,y);
                }path.close();c.drawPath(path,p);break;
            case "drag":for(int j=0;j<3;j++){dot(c,9,6+6*j,1.55f);dot(c,15,6+6*j,1.55f);}break;
            case "more":for(int i=0;i<3;i++)dot(c,5+7*i,12,1.85f);break;
            case "power":c.drawArc(3,3,21,21,-52,284,false,p);line(c,12,2,12,12);break;
            case "save":line(c,3,3,16,3,21,8,21,21,3,21,3,3);line(c,7,3,7,9,16,9,16,3);line(c,7,21,7,14,17,14,17,21);break;
            case "link":for(int j=0;j<2;j++){c.drawArc(2,8,10,16,90,180,false,p);line(c,6,8,10,8);line(c,6,16,10,16);c.rotate(180,12,12);}line(c,8,12,16,12);break;
            case "sync":for(int i=0;i<2;i++){c.drawArc(3.5f,3.5f,20.5f,20.5f,193,143,false,p);line(c,15,9,20.5f,9,20.5f,3.5f);c.rotate(180,12,12);}break;
            case "arrows":for(int i=0;i<2;i++){line(c,3,7,21,7,17,3);c.rotate(180,12,12);}break;
            case "copy":rect(c,8,8,21,21,2);line(c,4,16,3,16,3,3,16,3,16,4);break;
            case "list":for(int i=0;i<3;i++){dot(c,4,6+i*6,1.3f);line(c,9,6+i*6,21,6+i*6);}break;
            case "presets":line(c,2,7,12,2,22,7,12,12,2,7);line(c,2,12,12,17,22,12);line(c,2,17,12,22,22,17);break;
            case "scenes":for(int j=0;j<2;j++)for(int i=0;i<2;i++)rect(c,3+10.5f*i,3+10.5f*j,10.5f+10.5f*i,10.5f+10.5f*j,2);break;
            case "midi":rect(c,2,6,22,18,3);for(int j=0;j<3;j++){c.drawCircle(6+6*j,13,1.6f,p);line(c,5+6*j,9,7+6*j,9);}break;
            case "tuner":c.drawArc(2,4,22,24,180,180,false,p);line(c,2,14,2,17);line(c,22,14,22,17);line(c,12,16,16,9);dot(c,12,16,2);line(c,9,21,15,21);break;
            case "sliders":for(int j=0;j<3;j++){int x=5+j*7,y=j==1?15:8;line(c,x,3,x,y-2);c.drawCircle(x,y,2.25f,p);line(c,x,y+2,x,21);}break;
            case "logo":rect(c,2,4,22,20,3);dot(c,8,10,2);line(c,4,19,10,13,13,16,18,11,22,15);break;
            case "disk":rect(c,2,5,22,19,3);line(c,3,13,21,13);dot(c,17,16,1);break;
            case "fx0":line(c,2,18,6,18,11,6,15,6,19,18,22,18);break;
            case "fx1":line(c,2,18,6,18,6,6,15,6,15,18,22,18);break;
            case "fx2":for(int i=0;i<4;i++)line(c,4+5*i,3+2*i,4+5*i,21-2*i);break;
            case "fx3":for(int i=0;i<3;i++)c.drawArc(-6-4*i,3-i,11+5*i,21+i,-52,104,false,p);break;
            case "fx4":path.rewind();path.moveTo(1,12);path.cubicTo(5,-6,8,30,12,12);path.cubicTo(16,-6,19,30,23,12);c.drawPath(path,p);break;
            case "fx5":for(int j=0;j<3;j++){int x=5+j*7,y=7+j*4;line(c,x,3,x,21);line(c,x-2,y,x+2,y);}break;
            case "fx6":rect(c,3,3,21,21,3);c.drawCircle(12,12,5.5f,p);dot(c,12,12,1.8f);break;
            case "fx7":rect(c,2,4,22,20,2);line(c,2,10,22,10);dot(c,6,7,1);dot(c,10,7,1);line(c,6,15,18,15);break;
            case "fx8":line(c,9,17,9,5,20,3,20,15);dot(c,6,17,3);dot(c,17,15,3);break;
        }c.restoreToCount(n);
    }
}
