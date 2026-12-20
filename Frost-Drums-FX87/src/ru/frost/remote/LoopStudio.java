package ru.frost.remote;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.view.Gravity;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.LoopMix.RATE;

/** One volatile loop project. The selected backing stays fixed while it has takes. */
final class LoopStudio {
    static final int PICK=4282,PERMISSION=4283;
    private static final int RED=0xffff8e99,MINT=0xff74e8b7;
    private static final String PARTIAL=" Мог остаться пустой или неполный WAV.";
    private final MainActivity a;
    private final DrumAudio audio;
    private final ArrayList<LoopMix.Layer> tracks=new ArrayList<>();
    private DrumBeat beat,latest;
    private int cycles=1,backing=85;
    private AudioDeviceInfo preferred;
    private LoopTransport player;
    private LoopExport pending,export;
    private boolean destroyed,permissionAsked;
    private Dialog window;
    private AlertDialog prompt;
    private LinearLayout page,controls;
    private TextView status,detail;
    private ProgressBar progress;
    private final Runnable pulse=this::tick;

    LoopStudio(MainActivity a,DrumAudio audio){this.a=a;this.audio=audio;}
    private int dp(int v){return a.dp(v);}
    private int frames(){return LoopMix.frames(beat,cycles);}
    private boolean fits(){return (long)beat.frames(RATE)*cycles<=LoopMix.MAX_FRAMES;}
    private static String time(int frames){
        long tenths=(frames*10L+RATE/2)/RATE;
        return String.format(Locale.US,"%d:%02d,%d",tenths/600,tenths/10%60,tenths%10);
    }
    private boolean recording(){return player!=null&&player.record&&player.completed==null;}
    private boolean allowed(){return a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private LoopMix.Layer[] layers(){return tracks.toArray(new LoopMix.Layer[0]);}
    boolean visible(){return !destroyed&&window!=null&&window.isShowing();}
    void togglePlayback(){
        if(!visible()||pending!=null||export!=null||permissionAsked||!fits())return;
        if(player!=null){stop();return;}
        if(prompt==null||!prompt.isShowing())start(false);
    }

    void show(DrumBeat b){
        if(window!=null||destroyed||a.isFinishing())return;
        audio.stop();
        latest=new DrumBeat(b);
        if(tracks.isEmpty()){beat=latest;cycles=1;}
        window=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        window.requestWindowFeature(Window.FEATURE_NO_TITLE);
        window.setOnKeyListener((d,k,e)->visible()&&!(window.getCurrentFocus() instanceof EditText)
            &&a.drums!=null&&a.drums.foot.key(e));
        Window w=window.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(BG));w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
        LinearLayout root=a.box(1);root.setBackgroundColor(BG);
        LinearLayout header=a.box(0);header.setPadding(dp(5),dp(5),dp(14),dp(5));
        header.addView(a.icon("back","Назад к ритму",ACC,v->window.dismiss()));
        header.addView(a.txt("Запись и лупер",20,WHITE,true),a.flex());
        root.addView(header,a.fill());
        LinearLayout panel=a.box(1);
        panel.setBackgroundColor(0xff152536);panel.setPadding(dp(16),dp(12),dp(16),dp(12));
        status=a.txt("",17,MINT,true);detail=a.txt("",13,MUTED,false);
        panel.addView(status,a.fill());a.gap(panel,6);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);panel.addView(progress,a.lp(-1,dp(12)));a.gap(panel,4);
        panel.addView(detail,a.fill());root.addView(panel,a.fill());
        ScrollView scroller=new ScrollView(a);page=a.box(1);page.setPadding(dp(12),dp(12),dp(12),dp(16));
        scroller.addView(page);root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        controls=a.box(0);controls.setBackgroundColor(PANEL);
        controls.setPadding(dp(12),dp(10),dp(12),dp(12));root.addView(controls,a.fill());
        window.setContentView(root);window.setCanceledOnTouchOutside(false);
        window.setOnDismissListener(d->{
            if(d!=window)return;
            window=null;stop();cancelExport();a.main.removeCallbacks(pulse);
            page=controls=null;status=detail=null;progress=null;
        });
        rebuild();window.show();w.setLayout(-1,-1);
    }
    private TextView button(String label,int color,Runnable action){
        TextView t=a.button(label,false,v->action.run());t.setTextSize(14);
        t.setPadding(dp(8),dp(8),dp(8),dp(8));
        if(color!=0){t.setBackground(a.press(a.panel(color,10),10));t.setTextColor(DARK);}
        return t;
    }
    private void pair(LinearLayout row,TextView first,TextView second){
        row.addView(first,a.flex());a.gap(row,8);row.addView(second,a.flex());
    }
    private LinearLayout card(){
        LinearLayout c=a.box(1);c.setPadding(dp(12),dp(12),dp(12),dp(12));
        c.setBackground(a.panel(PANEL,14));page.addView(c,a.fill());a.gap(page,10);return c;
    }
    private void note(LinearLayout c,String message){
        TextView text=a.txt(message,13,MUTED,false);text.setLineSpacing(dp(2),1);
        a.gap(c,6);c.addView(text,a.fill());
    }
    private interface Adjust{void set(int v);}
    private void slider(LinearLayout parent,String label,int level,int max,Adjust change){
        LinearLayout row=a.box(0);parent.addView(row,a.fill());
        TextView text=a.txt(level+"%",13,WHITE,true);text.setGravity(Gravity.END);
        row.addView(a.txt(label,13,MUTED,true),a.lp(dp(72),-2));SeekBar s=new SeekBar(a);
        s.setMax(max);s.setProgress(level);s.setMinimumHeight(dp(42));s.setContentDescription(label);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int v,boolean user){
                if(user){change.set(v);text.setText(v+"%");}
            }
        });
        row.addView(s,a.flex());row.addView(text,a.lp(dp(44),-2));
    }
    private void rebuild(){
        if(window==null||destroyed)return;
        // The studio has its own foreground window. A screen timeout here
        // would invoke onPause() and discard an unfinished multi-minute take.
        page.setKeepScreenOn(player!=null||export!=null);
        page.removeAllViews();controls.removeAllViews();
        if(export!=null){
            note(page,"Стерео WAV · 44,1 кГц · 16 бит. При отмене файл может остаться неполным.");
            controls.addView(button("Отменить экспорт",0,this::cancelExport),a.flex());tick();return;
        }
        LinearLayout main=card();
        TextView name=a.txt(beat.name+"   ·   "+beat.bpm+" BPM",16,WHITE,true);
        main.addView(name,a.fill());
        slider(main,"Минус",backing,100,v->{backing=v;if(player!=null)player.mix.backing=v;});
        if(tracks.isEmpty()&&player==null&&fits()){
            main.addView(button("Длина   ·   "+(cycles*beat.bars())+" такт.   ·   "+time(frames()),0,this::length),a.fill());
        }else if(!tracks.isEmpty())note(main,"Минусовка закреплена до сброса. В микс войдут слышимые слои.");
        if(!fits())note(main,"Один круг длиннее пяти минут. Сократи аранжировку в редакторе.");
        if(player==null&&tracks.size()<LoopMix.MAX_LAYERS){
            a.gap(main,8);main.addView(button("Вход   ·   "+LoopTransport.input(preferred),0,this::selectInput),a.fill());
        }
        if(tracks.isEmpty())note(main,"Перед записью прозвучит такт отсчёта. Играйте в наушниках. Вход не выводится на динамики. Для гитары по USB нужен аудиовход Android.");
        for(int i=0;i<tracks.size();i++)layer(i,tracks.get(i));
        if(!tracks.isEmpty()&&!recording()){
            LinearLayout row=a.box(0);page.addView(row,a.fill());
            pair(row,button("Новый луп",0,this::reset),button("Сохранить WAV",MINT,this::save));
        }
        note(page,"До 4 слоёв и 5 минут. Дубли хранятся только в текущем сеансе. Сохрани микс перед выходом из приложения.");
        if(recording()){
            controls.addView(button("Прервать дубль",RED,this::stop),a.flex());
        }else if(fits()){
            TextView play=button(player==null?"Слушать":"Стоп",ACC,this::togglePlayback);
            if(tracks.size()<LoopMix.MAX_LAYERS){
                String label=allowed()?(tracks.isEmpty()?"Запись":"+ Слой"):"Микрофон…";
                pair(controls,play,button(label,RED,()->start(true)));
            }else controls.addView(play,a.flex());
        }
        tick();
    }
    private void layer(int index,LoopMix.Layer l){
        LinearLayout box=card(),row=a.box(0);box.addView(row,a.fill());
        row.addView(a.txt("Слой "+(index+1),16,WHITE,true),a.flex());
        row.addView(button(l.muted?"Включить":"Заглушить",l.muted?MINT:0,()->{l.muted=!l.muted;rebuild();}));
        if(!recording())row.addView(a.icon("trash","Удалить слой "+(index+1),RED,v->{
            prompt=new AlertDialog.Builder(a).setTitle("Удалить слой "+(index+1)+"?")
                .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,i)->{
                    stop();tracks.remove(l);rebuild();
                }).show();
        }));
        slider(box,"Уровень",l.level,200,v->l.level=v);
        String delta=l.advanceMs==0?"0 мс":Math.abs(l.advanceMs)+" мс "+(l.advanceMs>0?"раньше":"позже");
        box.addView(button((l.synced?"Автосинхр.":"По счётчику")+"   ·   "+delta,0,()->align(l)),a.fill());
    }
    private void align(LoopMix.Layer l){
        LinearLayout box=a.box(1);box.setPadding(dp(18),dp(10),dp(18),0);
        TextView title=a.txt("",15,WHITE,true);box.addView(title,a.fill());
        SeekBar slider=new SeekBar(a);slider.setMax((LoopMix.EARLY+LoopMix.LATE)/5);
        int previous=l.advanceMs;
        Runnable display=()->title.setText(l.advanceMs==0?"Без поправки":Math.abs(l.advanceMs)+" мс "+(l.advanceMs>0?"раньше":"позже"));
        slider.setProgress((l.advanceMs+LoopMix.LATE)/5);slider.setMinimumHeight(dp(48));box.addView(slider,a.fill());
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int v,boolean user){l.advanceMs=v*5-LoopMix.LATE;display.run();}
        });
        display.run();
        note(box,"Если гитара запаздывает, сдвинь ползунок вправо. Шаг 5 мс. Поправку слышно при воспроизведении.");
        prompt=new AlertDialog.Builder(a).setTitle("Совмещение с ритмом").setView(box)
            .setNegativeButton("Отмена",(d,i)->l.advanceMs=previous)
            .setOnCancelListener(d->l.advanceMs=previous)
            .setNeutralButton("Сброс",(d,i)->l.advanceMs=0).setPositiveButton("Готово",null).create();
        prompt.setOnDismissListener(d->rebuild());prompt.show();
    }
    private void selectInput(){
        ArrayList<AudioDeviceInfo> choices=new ArrayList<>();choices.add(null);
        try{
            AudioManager am=(AudioManager)a.getSystemService(Context.AUDIO_SERVICE);
            for(AudioDeviceInfo device:am.getDevices(AudioManager.GET_DEVICES_INPUTS)){
                switch(device.getType()){
                    case AudioDeviceInfo.TYPE_USB_ACCESSORY:case AudioDeviceInfo.TYPE_USB_DEVICE:
                    case AudioDeviceInfo.TYPE_USB_HEADSET:case AudioDeviceInfo.TYPE_BUILTIN_MIC:
                    case AudioDeviceInfo.TYPE_WIRED_HEADSET:case AudioDeviceInfo.TYPE_LINE_ANALOG:
                        choices.add(device);break;
                }
            }
        }catch(RuntimeException e){a.toast("Android не отдал список входов.");}
        String[] names=new String[choices.size()];
        for(int i=0;i<names.length;i++)names[i]=LoopTransport.input(choices.get(i));
        prompt=new AlertDialog.Builder(a).setTitle("Аудиовход")
            .setItems(names,(d,i)->{preferred=choices.get(i);rebuild();}).setNegativeButton("Назад",null).show();
    }
    private void length(){
        ArrayList<String> labels=new ArrayList<>();
        for(int n=1;n<=64&&(long)n*beat.frames(RATE)<=LoopMix.MAX_FRAMES;n*=2){
            labels.add(n+"×   ·   "+(n*beat.bars())+" такт.   ·   "+time(LoopMix.frames(beat,n)));
        }
        prompt=new AlertDialog.Builder(a).setTitle("Число кругов · до 5 минут")
            .setItems(labels.toArray(new String[0]),(d,i)->{cycles=1<<i;rebuild();})
            .setNegativeButton("Назад",null).show();
    }
    private void reset(){
        prompt=new AlertDialog.Builder(a).setTitle("Начать новый луп?")
            .setMessage("Все дубли будут удалены. Минусовка обновится из редактора.")
            .setNegativeButton("Отмена",null).setPositiveButton("Начать",(d,i)->{
                stop();tracks.clear();beat=latest;cycles=1;rebuild();
            }).show();
    }

    private void start(boolean record){
        if(destroyed||window==null||pending!=null||export!=null||!fits())return;
        if(record&&!allowed()){
            permissionAsked=true;
            try{a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},PERMISSION);}
            catch(RuntimeException e){permission(false);}
            return;
        }
        stop();audio.stop();
        if(record&&tracks.size()>=LoopMix.MAX_LAYERS)return;
        player=new LoopTransport(beat,frames(),backing,layers(),record,preferred,a.getCacheDir());
        audio.start(player);rebuild();
    }
    void permission(boolean granted){
        if(!permissionAsked||destroyed)return;
        permissionAsked=false;
        if(window==null)return;
        a.toast(granted?"Доступ получен. Нажми запись для начала отсчёта.":"Для записи разреши приложению микрофон. Прослушивание доступно без него.");
        rebuild();
    }
    private boolean collect(){
        if(player==null||player.completed==null||tracks.contains(player.completed))return false;
        tracks.add(player.completed);return true;
    }
    void stop(){
        if(player==null)return;
        collect();player=null;audio.stop();a.main.removeCallbacks(pulse);
        if(window!=null&&!destroyed)rebuild();
    }
    private void tick(){
        a.main.removeCallbacks(pulse);
        if(window==null||destroyed)return;
        status.setTextColor(MINT);
        if(export!=null){
            status.setText("Сохранение WAV   ·   "+export.percent+" %");progress.setProgress(export.percent*10);
            detail.setText("44,1 кГц   ·   стерео   ·   16 бит");
        }else if(player!=null){
            if(!audio.playing()){
                String message=player.error;
                if(message==null)message=recording()?"Запись прервана. Проверь доступ к аудиовходу.":"Воспроизведение остановлено.";
                stop();a.toast(message);return;
            }
            if(collect()){a.toast("Слой "+tracks.size()+" записан. Микрофон выключен.");rebuild();return;}
            int head=player.head,pos=Math.max(0,head-player.lead);
            boolean rec=recording();
            String elapsed=time(pos)+" / "+time(frames());
            if(player.tail&&rec)status.setText("Завершение дубля…");
            else if(head<player.lead){
                int left=player.ticks-(int)((long)head*player.ticks/player.lead);
                status.setText("Отсчёт   ·   "+left);
            }else status.setText((rec?"● Запись   ":"Луп   ")+elapsed);
            if(rec)status.setTextColor(RED);
            int level=player.peak;
            String db=level<2?"тишина":Math.round(20*Math.log10(level/32768.0))+" дБ";
            detail.setText(rec?player.inputName+"   ·   "+db:audio.route()+"   ·   Такт "+(1+(int)((long)pos*beat.bars()/beat.frames(RATE))));
            progress.setProgress(player.tail&&rec?1000:(int)(pos*1000L/frames()));
        }else{
            status.setText("Слоёв "+tracks.size()+"/4   ·   "+(beat.bars()*cycles)+" такт.");
            detail.setText(fits()?time(frames())+"   ·   "+DrumBeat.METERS[beat.meter]+"   ·   Запись выключена":"Длина превышает 5 минут");
            progress.setProgress(0);return;
        }
        a.main.postDelayed(pulse,85);
    }
    private void save(){
        stop();
        if(pending!=null||export!=null||tracks.isEmpty())return;
        pending=new LoopExport(this,a.getApplicationContext().getContentResolver(),beat,frames(),backing,layers());
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/wav").putExtra(Intent.EXTRA_TITLE,"Frost Loop "+beat.bpm+" bpm.wav");
        try{a.startActivityForResult(intent,PICK);}
        catch(RuntimeException e){pending=null;a.toast("Не удалось открыть выбор папки.");}
    }
    void result(Uri uri){
        LoopExport job=pending;pending=null;
        if(destroyed||uri==null)return;
        if(job==null||window==null||!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){
            a.toast("Не удалось начать сохранение."+PARTIAL);return;
        }
        export=job;rebuild();
        try{job.write(uri);}catch(RuntimeException e){exported(job,false);}
    }
    void exported(LoopExport job,boolean ok){
        if(destroyed||export!=job)return;
        export=null;rebuild();
        a.toast(ok?"Микс сохранён в WAV.":"Не удалось сохранить микс."+PARTIAL);
    }
    private void cancelExport(){
        if(export==null)return;
        export.cancel();export=null;
        a.toast("Сохранение отменено."+PARTIAL);
        rebuild();
    }
    void destroy(){
        destroyed=true;stop();pending=null;cancelExport();a.main.removeCallbacks(pulse);
        if(prompt!=null)prompt.dismiss();
        if(window!=null)window.dismiss();
        tracks.clear();
    }
}
