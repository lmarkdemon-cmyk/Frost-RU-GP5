package ru.frost.remote;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;

/** Welcome artwork behind the custom logo picker. */
final class PedalArt extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final Path path=new Path();
    Bitmap pedal;
    PedalArt(Context c){
        super(c);
        try(InputStream stream=c.getAssets().open("gp5-frost.png")){
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inSampleSize=2;
            pedal=BitmapFactory.decodeStream(stream,null,opts);
        }catch(IOException ignored){/* The wave is usable on its own. */}
    }
    @Override protected void onDraw(Canvas c){
        int save=c.save();c.translate(getWidth()/2f,getHeight()/2f);
        float s=Math.min(getWidth()/340f,getHeight()/261f);c.scale(s,s);
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);
        p.setShader(new RadialGradient(0,0,172,new int[]{0x6524daff,0x240877ad,0x000b1422},null,Shader.TileMode.CLAMP));
        c.drawRect(-180,-136,180,136,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.72f);
        for(int i=0;i<25;i++){
            float t=(i-12)/12f;
            path.reset();path.moveTo(-200,12+23*t);
            path.cubicTo(-124,24-75*t,-126,-92+64*t,-64,-21+30*t);
            path.cubicTo(7,66-48*t,53,68+33*t,96,8+48*t);
            path.cubicTo(129,-45+26*t,131,-28-50*t,198,-7+15*t);
            int blue=Color.argb(200-(int)(Math.abs(t)*130),55,196,245);
            p.setShader(new LinearGradient(-166,0,166,0,new int[]{0x0037cbef,blue,0xff58dbff,blue,0x002ca4e8},null,Shader.TileMode.CLAMP));
            c.drawPath(path,p);
        }
        if(pedal!=null){
            c.rotate(-10);
            p.setStyle(Paint.Style.FILL);p.setShader(null);
            p.setColor(0x0d000000);
            for(int i=14;i>0;i--)c.drawRoundRect(-47-i,-108-i,53+i,124+i,16+i,16+i,p);
            p.setColor(Color.WHITE);
            float width=258f*pedal.getWidth()/pedal.getHeight();
            c.drawBitmap(pedal,null,new RectF(-width/2,-129,width/2,129),p);
        }
        c.restoreToCount(save);
    }
}
