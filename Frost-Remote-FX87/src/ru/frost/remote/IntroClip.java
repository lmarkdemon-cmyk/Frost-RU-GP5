package ru.frost.remote;

import android.app.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.*;
import static ru.frost.remote.MainActivity.*;

/** Build a small, silent intro from a local video. Only the chosen frames are stored. */
final class IntroClip {
    static final int PICK=303,MAGIC=0x46524331,STEP=83,MAX=36;
    final MainActivity a;final Uri uri;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final MediaMetadataRetriever source=new MediaMetadataRetriever();
    volatile boolean cancel;int duration,start,count=24,version;
    AlertDialog dialog;TextView state,save;ImageView preview;SeekBar seek;RadioGroup length;
    IntroClip(MainActivity a,Uri uri){this.a=a;this.uri=uri;}
    static boolean isClip(File file){
        try(DataInputStream f=new DataInputStream(new FileInputStream(file))){return f.readInt()==MAGIC;}catch(IOException e){return false;}
    }
    void show(){
        if(uri==null||!"content".equals(uri.getScheme())){sourceRelease();worker.shutdown();return;}
        LinearLayout page=a.box(1);int pad=a.dp(16);page.setPadding(pad,pad,pad,pad);page.setBackgroundColor(PANEL);
        page.addView(a.txt("Заставка из видео",21,WHITE,true));a.gap(page,10);
        preview=new ImageView(a);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);page.addView(preview,a.lp(-1,a.dp(140)));
        state=a.txt("Открываю видео…",14,MUTED,false);page.addView(state,a.fill());
        seek=new SeekBar(a);seek.setEnabled(false);seek.setContentDescription("Начало фрагмента");page.addView(seek,a.lp(-1,a.dp(44)));
        length=new RadioGroup(a);length.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=1;i<=3;i++){RadioButton b=new RadioButton(a);b.setId(View.generateViewId());b.setText(i+" с");b.setTextColor(WHITE);b.setTag(i*12);length.addView(b,a.flex());if(i==2)b.setChecked(true);}
        page.addView(length,a.fill());a.gap(page,10);page.addView(a.txt("Выбери начало и длительность. Заставка проиграется один раз, без звука.",14,MUTED,false));a.gap(page,12);
        save=a.button("Создать заставку",true,x->create());save.setEnabled(false);page.addView(save,a.fill());
        ScrollView sc=new ScrollView(a);sc.addView(page);
        dialog=new AlertDialog.Builder(a).setView(sc).setNegativeButton("Отмена",null).create();
        dialog.setOnDismissListener(d->{cancel=true;worker.execute(this::sourceRelease);worker.shutdown();if(a.intro==this)a.intro=null;});
        dialog.show();
        length.setOnCheckedChangeListener((g,id)->{count=(Integer)g.findViewById(id).getTag();if(duration>0)update();});
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int n,boolean user){start=n;if(duration>0)update();}
            public void onStopTrackingTouch(SeekBar s){still();}
        });
        worker.execute(()->{
            try{
                source.setDataSource(a,uri);
                int ms=Integer.parseInt(source.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                if(ms<1)throw new IOException();
                a.main.post(()->{if(!cancel){duration=ms;seek.setMax(Math.max(0,ms-1));seek.setEnabled(true);update();still();}});
            }catch(Exception e){fail();}
        });
    }
    void sourceRelease(){try{source.release();}catch(Exception ignored){}}
    void update(){state.setText(String.format(Locale.ROOT,"%.2f – %.2f с",start/1000f,Math.min((long)duration,(long)start+count*STEP)/1000f));}
    Bitmap frame(int ms)throws IOException{
        Bitmap b=Build.VERSION.SDK_INT>=27?source.getScaledFrameAtTime(ms*1000L,MediaMetadataRetriever.OPTION_CLOSEST,540,300):
            source.getFrameAtTime(ms*1000L,MediaMetadataRetriever.OPTION_CLOSEST);
        if(b==null)throw new IOException();
        float scale=Math.min(540f/b.getWidth(),300f/b.getHeight());
        if(scale>=1)return b;
        Bitmap small=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*scale)),Math.max(1,Math.round(b.getHeight()*scale)),true);
        if(small!=b)b.recycle();return small;
    }
    void fail(){a.main.post(()->{if(!cancel){dialog.dismiss();a.toast("Не удалось прочитать видео. Попробуй локальный MP4 с кодеком H.264.");}});}
    void still(){
        int n=++version,ms=start;save.setEnabled(false);
        worker.execute(()->{
            if(cancel)return;
            try{Bitmap b=frame(ms);a.main.post(()->{if(!cancel&&n==version){preview.setImageBitmap(b);save.setEnabled(true);}else b.recycle();});}
            catch(Exception e){fail();}
        });
    }
    void create(){
        seek.setEnabled(false);save.setEnabled(false);for(int i=0;i<length.getChildCount();i++)length.getChildAt(i).setEnabled(false);
        int frames=Math.min(count,1+(duration-start-1)/STEP),first=start;
        worker.execute(()->{
            File temp=null;
            try{
                temp=File.createTempFile("clip",".tmp",a.getFilesDir());
                try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
                    out.writeInt(MAGIC);out.writeInt(frames);
                    ByteArrayOutputStream jpg=new ByteArrayOutputStream();
                    for(int i=0;i<frames&&!cancel;i++){
                        Bitmap b=frame(first+i*STEP);jpg.reset();
                        boolean ok=b.compress(Bitmap.CompressFormat.JPEG,90,jpg);b.recycle();
                        if(!ok||jpg.size()>1024*1024)throw new IOException();
                        out.writeInt(jpg.size());jpg.writeTo(out);int j=i+1;
                        a.main.post(()->{if(!cancel)state.setText("Готовлю кадры  ·  "+j+" / "+frames);});
                    }
                }
                if(cancel)return;
                File ready=temp;
                a.main.post(()->{
                    if(!cancel&&!a.isDestroyed()&&ready.renameTo(Brand.file(a))){dialog.dismiss();a.refreshLogo();}
                    else{ready.delete();if(!cancel)fail();}
                });temp=null;
            }catch(Exception e){fail();}
            finally{if(temp!=null)temp.delete();}
        });
    }
    static void play(Brand view,boolean animate){
        new Thread(()->{
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(Brand.file(view.getContext()))))){
                if(in.readInt()!=MAGIC)return;int count=in.readInt();if(count<1||count>MAX)return;
                long from=SystemClock.uptimeMillis();
                for(int i=0;i<(animate?count:1)&&!view.detached;i++){
                    int size=in.readInt();if(size<1||size>1024*1024)return;
                    byte[] b=new byte[size];in.readFully(b);Bitmap bitmap=BitmapFactory.decodeByteArray(b,0,size);
                    if(bitmap==null)return;
                    long wait=from+i*STEP-SystemClock.uptimeMillis();if(wait>0)Thread.sleep(wait);
                    if(!view.detached)view.handler.post(()->{if(!view.detached)view.setImageBitmap(bitmap);});
                }
            }catch(Exception ignored){}
        },"silent-video-intro").start();
    }
}
