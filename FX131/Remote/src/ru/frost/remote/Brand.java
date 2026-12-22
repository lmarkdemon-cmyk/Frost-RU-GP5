package ru.frost.remote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.widget.ImageView;
import android.os.Build;
import android.graphics.drawable.*;
import android.net.Uri;
import android.content.Intent;
import android.app.AlertDialog;
import java.io.*;

/** A single light sweep, clipped to the alpha of the supplied logo. */
final class Brand extends ImageView {
    static final int PICK=302;
    final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    volatile boolean detached;boolean clip;
    static File file(Context c){return new File(c.getFilesDir(),"opening-logo");}
    static void choose(MainActivity a){
        String[] options=file(a).isFile()?new String[]{"Выбрать изображение","Создать из видео","Вернуть стандартный"}:new String[]{"Выбрать изображение","Создать из видео"};
        new AlertDialog.Builder(a).setTitle("Логотип при запуске").setItems(options,(d,i)->{
            if(i==2){
                if(file(a).delete())a.refreshLogo();
                return;
            }
            try{a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(i==0?"image/*":"video/*"),i==0?PICK:IntroClip.PICK);}
            catch(Exception e){a.toast("Не удалось открыть выбор изображений.");}
        }).setNegativeButton("Отмена",null).show();
    }
    static void load(MainActivity a,Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return;
        new Thread(()->{
            try{
                byte[] b=LocalConverter.read(a.getContentResolver().openInputStream(uri),8*1024*1024);
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(b,0,b.length,o);
                if(o.outWidth<1||o.outHeight<1||(long)o.outWidth*o.outHeight>16000000L||
                   !("image/png".equals(o.outMimeType)||"image/jpeg".equals(o.outMimeType)||"image/gif".equals(o.outMimeType)||"image/webp".equals(o.outMimeType)))
                    throw new IOException("Нужен PNG, JPG, WebP или GIF до 16 мегапикселей.");
                File temp=File.createTempFile("logo",".tmp",a.getFilesDir());
                try{
                    try(FileOutputStream stream=new FileOutputStream(temp)){stream.write(b);}
                    if(decode(a,temp)==null||!temp.renameTo(file(a)))throw new IOException("Не удалось сохранить логотип.");
                }finally{if(temp.exists())temp.delete();}
                a.main.post(()->{if(!a.isDestroyed())a.refreshLogo();});
            }catch(Exception e){a.main.post(()->{if(!a.isDestroyed())a.toast("Проверь изображение. Поддерживаются PNG, JPG, GIF и WebP до 8 МБ и 16 Мп.");});}
        },"select-logo").start();
    }
    static Drawable decode(Context c,File f)throws IOException{
        if(Build.VERSION.SDK_INT>=28)return Modern.decode(f);
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),opts);
        opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1080)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;Bitmap image=BitmapFactory.decodeFile(f.getPath(),opts);
        return image==null?null:new BitmapDrawable(c.getResources(),image);
    }
    static final class Modern {
        static Drawable decode(File f)throws IOException{
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f),(decoder,info,src)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                if(Math.max(w,h)>1080){float scale=1080f/Math.max(w,h);decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));}
            });
        }
        static void once(Drawable d){if(d instanceof AnimatedImageDrawable)((AnimatedImageDrawable)d).setRepeatCount(0);}
    }
    float phase=1; ValueAnimator sweep;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    Brand(Context c){
        super(c);setScaleType(ScaleType.FIT_CENTER);setContentDescription("Frost Remote");
        int id=c.getResources().getIdentifier("brand","drawable",c.getPackageName());
        setImageResource(id!=0?id:c.getResources().getIdentifier("icon","drawable",c.getPackageName()));
        clip=IntroClip.isClip(file(c));
        if(!clip&&file(c).isFile())try{Drawable logo=decode(c,file(c));if(logo!=null)setImageDrawable(logo);}catch(Exception ignored){}
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
    }
    void start(boolean animate){
        boolean motion=animate&&(Build.VERSION.SDK_INT<26||ValueAnimator.areAnimatorsEnabled());
        if(clip)IntroClip.play(this,motion);
        else if(motion)play();
    }
    void play(){
        if(Build.VERSION.SDK_INT>=26&&!ValueAnimator.areAnimatorsEnabled())return;
        if(getDrawable() instanceof Animatable){
            if(Build.VERSION.SDK_INT>=28)Modern.once(getDrawable());
            ((Animatable)getDrawable()).start();return;
        }
        sweep=ValueAnimator.ofFloat(0f,1f);sweep.setDuration(1200);
        sweep.addUpdateListener(v->{
            phase=(float)v.getAnimatedValue();float alpha=Math.min(1f,phase*4f);
            setAlpha(alpha);setScaleX(.92f+.08f*alpha);setScaleY(.92f+.08f*alpha);invalidate();
        });sweep.start();
    }
    @Override protected void onDraw(Canvas c){
        if(phase<=.18f||phase>=1f){super.onDraw(c);return;}
        int w=getWidth(),h=getHeight(),layer=c.saveLayer(0,0,w,h,null);
        super.onDraw(c);float x=((phase-.18f)/.82f*1.8f-.45f)*w;
        paint.setShader(new LinearGradient(x,0,x+.22f*w,h*.16f,new int[]{0x00ffffff,0x90ffffff,0x00ffffff},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);c.restoreToCount(layer);
    }
    @Override protected void onDetachedFromWindow(){detached=true;handler.removeCallbacksAndMessages(null);if(getDrawable() instanceof Animatable)((Animatable)getDrawable()).stop();if(sweep!=null)sweep.cancel();super.onDetachedFromWindow();}
}
