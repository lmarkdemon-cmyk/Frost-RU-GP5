package ru.frost.remote;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public final class MainActivity extends Activity implements Link.Events {
    static final int BG=0xff0a0e14,PANEL=0xff151c26,ROW=0xff222d3b,WHITE=0xfff4f7fc,
        MUTED=0xffa1afc3,ACC=0xff62ddfd,AMBER=0xffffc47a,DARK=0xff071a23,LINE=0xff2a3645;
    final Handler main=new Handler(Looper.getMainLooper());
    Link link;
    Extras extra;
    IntroClip intro;
    boolean animated;
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request==Vault.EXPORT||request==Vault.IMPORT)&&extra instanceof Vault&&result==RESULT_OK&&data!=null)
            ((Vault)extra).fileResult(request,data.getData());
        if(request==IntroClip.PICK&&result==RESULT_OK&&data!=null){intro=new IntroClip(this,data.getData());intro.show();}
        if(request==Brand.PICK&&result==RESULT_OK&&data!=null)Brand.load(this,data.getData());
        if(request==Library.PICK&&result==RESULT_OK&&data!=null&&extra instanceof Library)
            ((Library)extra).picked(data.getData());
    }
    ChocolatePanel chocolate;
    int demoCtl;
    String demoTitle="Демо-цепочка";
    BlockMarks marks;
    EffectBrowser browser;
    AlertDialog prompt;
    Dialog menu;
    SpectrumPage spectrum,spectrumPending;
    void openSpectrum(){
        ready(()->{
            if(spectrum==null&&(demo||link!=null)){
                spectrum=new SpectrumPage(this);
                spectrum.open();
            }
        });
    }
    LinearLayout header,nav;
    TextView connection;
    int lastPreset=-2;
    boolean foldedChain;
    int selectEmpty=-1;
    void showChocolate(){
        if(chocolate==null&&!isFinishing()){
            chocolate=new ChocolatePanel(this);
            chocolate.show();
        }
    }
    void ready(Runnable open){
        if(!busy&&!dragging&&extra==null&&!tunerPage)open.run();
    }
    void openPresets(){ready(()->{if(demo)new NorthernLights(this).show();else new Deck(this).presets();});}
    void openChain(){ready(()->new Deck(this).chain());}
    void openScenes(){ready(()->new Deck(this).play());}
    void openSettings(){ready(()->new Extras(this).settings());}
    void openStorage(){
        ready(()->{
            if(demo){toast("Для чтения памяти подключи GP-5.");return;}
            new Vault(this).home();
        });
    }
    void menuItem(LinearLayout target,String icon,String text,Runnable action){
        TextView row=txt(text,15,WHITE,true);
        row.setGravity(Gravity.CENTER_VERTICAL);row.setCompoundDrawablePadding(dp(14));
        row.setCompoundDrawablesWithIntrinsicBounds(new Glyph(this,icon,ACC,21),null,new Glyph(this,"right",MUTED,16),null);
        row.setPadding(dp(12),dp(12),dp(10),dp(12));row.setMinHeight(dp(54));
        row.setBackground(press(panel(PANEL,10),10));
        row.setOnClickListener(v->{menu.dismiss();ready(action);});
        target.addView(row,fill());
    }
    void more(){
        if(busy||extra!=null||dragging)return;
        menu=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
        menu.requestWindowFeature(Window.FEATURE_NO_TITLE);
        menu.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        menu.getWindow().setDimAmount(.64f);menu.getWindow().setGravity(Gravity.BOTTOM);
        LinearLayout card=box(1);card.setPadding(dp(10),dp(10),dp(10),dp(14));
        card.setBackground(panel(PANEL,22));
        LinearLayout top=box(0);top.setPadding(dp(12),0,0,dp(6));
        top.addView(txt("Инструменты",20,WHITE,true),flex());
        top.addView(icon("close","Закрыть",MUTED,v->menu.dismiss()));
        card.addView(top,fill());
        menuItem(card,"gear","Настройки GP-5",this::openSettings);
        menuItem(card,"link","Цепочка и CTL",this::openChain);
        if(!demo&&presets.fx134())menuItem(card,"midi","CTL A–D · текущий пресет",()->new Vault(this).chocolateCtl());
        menuItem(card,"spectrum","Спектр сигнала",this::openSpectrum);
        menuItem(card,"fx7","NAM и IR",()->new Library(this).show());
        menuItem(card,"disk","Память и копии",this::openStorage);
        menuItem(card,"midi","Программирование Chocolate по USB",this::showChocolate);
        menuItem(card,"sync","Обновить цепочку",()->{if(demo)render(true);else sync();});
        menuItem(card,"power",demo?"Выйти из демо":"Отключить GP-5",this::disconnect);
        ScrollView wrap=new ScrollView(this);wrap.setPadding(dp(8),dp(12),dp(8),dp(10));
        wrap.addView(card);menu.setContentView(wrap);
        menu.show();menu.getWindow().setLayout(-1,-2);menu.setCanceledOnTouchOutside(true);
    }
    void tab(String text,String glyph,boolean active,Runnable action){
        int color=active?ACC:MUTED;
        TextView b=txt(text,11,color,true);
        b.setCompoundDrawablesWithIntrinsicBounds(null,new Glyph(this,glyph,color,22),null,null);
        b.setCompoundDrawablePadding(dp(4));b.setMinHeight(dp(61));b.setGravity(Gravity.CENTER);
        b.setSelected(active);b.setBackground(press(panel(Color.TRANSPARENT,9),9));
        b.setPadding(0,dp(6),0,dp(6));b.setOnClickListener(v->ready(action));b.setFocusable(true);
        nav.addView(b,new LinearLayout.LayoutParams(0,-1,1));
    }
    void tabs(){
        nav.removeAllViews();
        tab("Эффекты","sliders",true,()->scroll.smoothScrollTo(0,0));
        tab("Пресеты","presets",false,this::openPresets);
        tab("Сцены","scenes",false,this::openScenes);
        tab("Тюнер","tuner",false,this::openTuner);
        tab("Ещё","more",false,this::more);
        nav.setVisibility(View.VISIBLE);
    }
    LinearLayout root,body,detail;
    TextView notice,connect;
    ScrollView scroll;
    JSONObject effects,ru,fx134Catalog,fx131Catalog,fx87Catalog;
    JSONArray groups,colors,picker;
    int selected=0,n=9,lastRefusals=-1;
    boolean demo,busy,editable,changing;
    final int[] type=new int[9],order=new int[9];
    final boolean[] enabled=new boolean[9];
    final int[][] values=new int[9][10];
    final int[] demoTypes={30,132,45,3,6,18,20,255,255};
    PresetSync presets=new PresetSync();
    long nextPreset;
    boolean dragging;
    int staleReads, readMisses;
    final Runnable delayedRead=()->{if(link!=null&&link.idle())link.ask(126,24);};
    // Telemetry is lower priority than edits. Control requests are serialized
    // with SysEx and verified against the actual DSP active flag.
    final Runnable monitor=this::tick;
    Telemetry.Meter meter=new Telemetry.Meter();
    Telemetry.Levels levels=new Telemetry.Levels();
    MeterFace loadGauge;
    LinearLayout levelRows;
    SignalBar inputBar,outputBar;
    final Runnable expireLevels=this::paintLevels;
    final Telemetry.Note note=new Telemetry.Note();
    TextView tuneButton,tuneState,noteText,frequency,guidance,refText;
    PitchScale scale;
    boolean tunerPage,foreground,activeTuner,knownTuner,ownTuner,leaving,closing;
    int demand=-1,attempts,token=0x464b0102,reference=440,demoIndex=0;
    long nextDsp,nextPitch,switchAt,lastPitch;
    Runnable waitingEdit,legacyEdit;
    static long now(){return SystemClock.elapsedRealtime();}
    void later(long ms){main.removeCallbacks(monitor);main.postDelayed(monitor,ms);}
    void resetMonitor(){
        if(spectrum!=null)spectrum.discard();
        spectrumPending=null;
        main.removeCallbacks(monitor);waitingEdit=legacyEdit=null;
        main.removeCallbacks(delayedRead);
        presets=new PresetSync();nextPreset=0;dragging=false;staleReads=readMisses=0;
        meter=new Telemetry.Meter();loadGauge=null;
        main.removeCallbacks(expireLevels);levels=new Telemetry.Levels();
        marks=null;
        levelRows=null;inputBar=outputBar=null;
        tunerPage=activeTuner=knownTuner=ownTuner=leaving=closing=false;
        demand=-1;nextDsp=nextPitch=lastPitch=0;note.clear();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void edit(Runnable action){
        if(link==null)return;
        if(link.idle())action.run();else waitingEdit=action;
    }
    void afterPoll(){
        if(waitingEdit!=null&&link!=null&&link.idle()){
            Runnable r=waitingEdit;waitingEdit=null;r.run();return;
        }
        later(15);
    }
    void tick(){
        if(spectrum!=null)return;
        if(!foreground&&demand!=0)return;
        if(demo||link==null||busy||!link.idle())return;
        long t=now();
        paintMeter();if(tunerPage)drawTuner();
        if(demand!=-1&&t>=switchAt){
            if(attempts>=3){
                boolean stop=demand==0;demand=-1;leaving=closing=false;
                if(!stop)ownTuner=true;
                toast(stop?"Не удалось подтвердить выход. Если на GP-5 открыт тюнер, нажми футсвитч.":"Педаль не подтвердила включение. Проверь экран GP-5.");
                if(!foreground)return;
                drawTuner();
            }else{
                attempts++;switchAt=t+1050;nextPitch=t+220;
                link.tuner(demand==1,presets.fx131());return;
            }
        }
        if(t>=nextDsp&&demand==-1&&(tunerPage||dragging||nextDsp<=nextPreset)){
            nextDsp=t+(tunerPage?1500:900);link.ask(126,1);return;
        }
        if(!tunerPage&&!dragging&&extra==null&&t>=nextPreset){
            nextPreset=t+500;
            link.ask(presets.request());return;
        }
        if(tunerPage&&t>=nextPitch){
            if(++token==0)token=1;
            nextPitch=t+(knownTuner&&!activeTuner&&demand<0?750:205);
            link.ask(Telemetry.stage(token));return;
        }
        if(!tunerPage&&!dragging&&extra==null&&hasWindowFocus()&&!presets.legacy()){
            if(levels.ctlDue(t)){link.ask(levels.ctlRequest(t));return;}
            if(levels.unsupported){later(180);return;}
            if(t>=levels.next){link.ask(levels.request(t));return;}
            long due=Math.min(levels.next,Math.min(nextPreset,nextDsp));
            later(Math.max(15,Math.min(200,due-t)));return;
        }
        later(tunerPage?55:200);
    }
    @Override public void controlSent(){later(150);}
    @Override public void missed(int cmd){
        if(cmd==28&&spectrumPending!=null){
            SpectrumPage p=spectrumPending;spectrumPending=null;
            if(p==spectrum)p.receive(null);
            afterPoll();return;
        }
        if(cmd==54&&levels.ctlPending){levels.ctlReply(null,now());paintLevels();afterPoll();return;}
        if(cmd==28&&levels.pending){levels.missed(now());paintLevels();afterPoll();return;}
        if(extra!=null&&(cmd>=48||cmd==24||cmd==25||cmd==26||cmd==32||cmd==34||cmd==21)){extra.missed(cmd);return;}
        if(cmd>=21&&cmd<=23&&changing){
            toast("Нет подтверждения. Перечитываю настройки с GP-5.");
            retryRead();return;
        }
        if(cmd==28||cmd==20||cmd==24){
            if(cmd==28&&legacyEdit!=null){legacyEdit=null;retryRead();return;}
            if(cmd==28&&!presets.busyRead()){afterPoll();return;}
            if(++readMisses>=4){bad();return;}
            retryRead();return;
        }
        if(cmd==1){nextDsp=now()+550;paintMeter();}
        if(tunerPage)drawTuner();
        afterPoll();
    }
    void telemetry(byte[] b){
        int cmd=Wire.u(b[1]);long t=now();
        if(cmd==1){meter.accept(b,t);paintMeter();}
        else if(cmd==3&&tunerPage&&b[2]==1&&link!=null){
            link.ask(Telemetry.read());return;
        }else if(cmd==4&&tunerPage){
            Telemetry.Pitch p=Telemetry.decode(b,token);
            if(p!=null){
                lastPitch=t;knownTuner=true;activeTuner=p.active;
                if(p.active)note.update(p,reference,t);else note.clear();
                if(demand==(p.active?1:0)){
                    demand=-1;
                    if(!p.active){ownTuner=false;if(leaving){finishTuner();return;}}
                }
                if(!p.active&&demand==-1)ownTuner=false;
            }
            drawTuner();
        }
        afterPoll();
    }
    void meterRow(){
        LinearLayout band=box(0);band.setPadding(dp(11),dp(5),dp(10),dp(5));
        band.setBackground(frame(PANEL,12,LINE));
        levelRows=null;inputBar=outputBar=null;
        if(!demo){
            levelRows=box(1);
            inputBar=new SignalBar("Вход",Telemetry.Levels.IN_LOW,Telemetry.Levels.IN_HIGH);
            gap(levelRows,4);outputBar=new SignalBar("Выход",Telemetry.Levels.OUT_LOW,Telemetry.Levels.OUT_HIGH);
            band.addView(levelRows,flex());paintLevels();
            levelRows.setContentDescription("Открыть спектр сигнала");
            levelRows.setOnClickListener(v->openSpectrum());
        }
        if(demo){
            TextView caption=txt("Деморежим без звука",13,AMBER,true);
            band.addView(caption,flex());
            TextView example=chip("Пример CLIP","fx1",BlockMarks.RED,v->{
                if(demo&&marks!=null)marks.example();
            });
            band.addView(example);
        }else{
            loadGauge=new MeterFace();band.addView(loadGauge,lp(dp(76),dp(46)));
        }
        body.addView(band,fill());paintMeter();
    }
    final class MeterFace extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF arc=new RectF(-17,-17,17,17);
        final Typeface face=Typeface.create("sans-serif-medium",Typeface.NORMAL);
        int last=-2;
        MeterFace(){super(MainActivity.this);}
        void show(int v){
            if(v==last)return;last=v;invalidate();
            setContentDescription("Загрузка DSP "+(v<0?"неизвестна":v+" %"));
        }
        @Override protected void onDraw(Canvas c){
            float unit=getHeight()/46f;c.save();c.scale(unit,unit);
            int tint=last<0?MUTED:last>=100?0xffff707c:last>=85?AMBER:ACC;
            paint.setStyle(Paint.Style.FILL);paint.setColor(MUTED);paint.setTypeface(face);paint.setTextSize(10);
            c.drawText("DSP",10,27,paint);c.translate(55,25);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xff344151);c.drawArc(arc,137,266,false,paint);
            if(last>0){paint.setColor(tint);c.drawArc(arc,137,Math.min(last,100)*2.66f,false,paint);}
            paint.setStyle(Paint.Style.FILL);paint.setTextSize(last>=100?10:12);paint.setColor(last<85?WHITE:tint);
            String s=last<0?"—":last+"%";c.drawText(s,-paint.measureText(s)/2f,4,paint);c.restore();
        }
    }
    void paintLevels(){
        if(marks!=null)marks.update();
        if(levelRows==null)return;
        levelRows.setVisibility(levels.visible()?View.VISIBLE:View.GONE);
        long t=now();
        inputBar.show(levels.input(t));outputBar.show(levels.output(t));
    }
    final class SignalBar extends View {
        final Paint paint=new Paint();
        final TextView number;
        static final int BLUE=0xff3898ff,GREEN=0xff20f080,ORANGE=0xffffb820,RED=0xffff3040;
        final int low,high,stroke=dp(1),inset=dp(3);
        int peak=-2;
        SignalBar(String label,int low,int high){
            super(MainActivity.this);
            this.low=low;this.high=high;
            LinearLayout row=box(0);
            TextView caption=txt(label,11,MUTED,true);
            caption.setMinWidth((int)Math.ceil(caption.getPaint().measureText("Выход")));
            row.addView(caption);gap(row,6);
            // A 1dp track centered beside the label with room below it for guides.
            row.addView(this,new LinearLayout.LayoutParams(0,2*inset+stroke,1));gap(row,6);
            number=txt("",11,WHITE,true);number.setGravity(Gravity.END);
            // Avoid remeasuring the entire board for each changing level label.
            number.setSingleLine();
            int width=(int)Math.ceil(number.getPaint().measureText("−59,5 dBFS"))+dp(1);
            row.addView(number,lp(width,-2));levelRows.addView(row,fill());
        }
        void show(int value){
            if(value==peak)return;
            peak=value;number.setText(Telemetry.Levels.label(peak));
            int color=peak<=0?MUTED:Telemetry.Levels.quiet(peak)?BLUE:peak>Telemetry.Levels.RED_AT?0xffff8587:
                peak>Telemetry.Levels.AMBER_AT?AMBER:GREEN;
            if(color!=number.getCurrentTextColor())number.setTextColor(color);
            invalidate();
        }
        void segment(Canvas c,int from,int to,int color){
            if(peak<=from)return;
            paint.setColor(color);
            int left=Telemetry.Levels.pixel(from,getWidth());
            int right=Telemetry.Levels.pixel(Math.min(peak,to),getWidth());
            c.drawRect(left,inset,right,inset+stroke,paint);
        }
        void guide(Canvas c,int code){
            int x=Telemetry.Levels.pixel(code,getWidth())-stroke/2;
            c.drawRect(x,inset+2*stroke,x+stroke,getHeight(),paint);
        }
        @Override protected void onDraw(Canvas c){
            paint.setColor(ROW);
            c.drawRect(0,inset,getWidth(),inset+stroke,paint);
            if(peak<0)return;
            paint.setColor(WHITE);
            guide(c,low);guide(c,high);
            segment(c,0,Telemetry.Levels.BLUE_END,BLUE);
            segment(c,Telemetry.Levels.BLUE_END,Telemetry.Levels.AMBER_AT,GREEN);
            segment(c,Telemetry.Levels.AMBER_AT,Telemetry.Levels.RED_AT,ORANGE);
            segment(c,Telemetry.Levels.RED_AT,Telemetry.Levels.FULL,RED);
        }
    }
    void paintMeter(){
        if(loadGauge!=null&&!demo)loadGauge.show(meter.value(now()));
    }
    void openTuner(){
        if(busy)return;
        nav.setVisibility(View.GONE);
        header.removeAllViews();
        header.addView(icon("back","К цепочке",WHITE,v->leaveTuner(false)));
        header.addView(txt("Тюнер",21,WHITE,true),flex());
        tunerPage=true;knownTuner=demo;activeTuner=demo;ownTuner=false;
        demand=-1;demoIndex=0;lastPitch=nextPitch=0;note.clear();
        reference=getPreferences(MODE_PRIVATE).getInt("reference",440);
        body.removeAllViews();levelRows=null;loadGauge=null;
        if(!demo){loadGauge=new MeterFace();header.addView(loadGauge,lp(dp(78),dp(46)));paintMeter();}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status("");
        LinearLayout card=box(1);card.setGravity(Gravity.CENTER_HORIZONTAL);card.setBackground(frame(PANEL,20,LINE));
        card.setPadding(dp(13),dp(17),dp(13),dp(14));body.addView(card,fill());
        tuneState=txt("",12,MUTED,true);tuneState.setGravity(Gravity.CENTER);tuneState.setLetterSpacing(.08f);
        card.addView(tuneState,fill());gap(card,10);
        scale=new PitchScale(this);card.addView(scale,lp(-1,dp(114)));
        noteText=txt("—",69,WHITE,true);noteText.setGravity(Gravity.CENTER);card.addView(noteText,fill());
        frequency=txt("",17,MUTED,false);frequency.setGravity(Gravity.CENTER);card.addView(frequency,fill());gap(card,14);
        guidance=txt("",18,ACC,true);guidance.setGravity(Gravity.CENTER);card.addView(guidance,fill());gap(card,19);
        tuneButton=button("",true,v->{
            if(demo){demoIndex=(demoIndex+1)%3;example();return;}
            if(demand!=-1)return;
            if(activeTuner||ownTuner){command(false);return;}
            if(knownTuner)command(true);
        });
        card.addView(tuneButton,fill());gap(body,13);
        LinearLayout referenceRow=box(0);
        referenceRow.addView(button("−",false,v->changeRef(-1)),lp(dp(48),dp(46)));
        refText=txt("",16,WHITE,true);refText.setGravity(Gravity.CENTER);referenceRow.addView(refText,flex());
        referenceRow.addView(button("+",false,v->changeRef(1)),lp(dp(48),dp(46)));
        body.addView(referenceRow,fill());gap(body,12);
        if(!demo){body.addView(button("Сверить A4 с педалью",false,x->{
            if(!busy&&extra==null&&demand==-1)new Deck(this).a4();
        }),fill());gap(body,10);}
        TextView help=txt(demo?"Для настройки по звуку гитары подключи GP-5.":"Тюнер приглушает выход GP-5. Если связь прервётся, нажми футсвитч, чтобы вернуть звук. Кнопки ± меняют A4 на телефоне.",13,MUTED,false);
        help.setGravity(Gravity.CENTER);help.setLineSpacing(dp(2),1);body.addView(help,fill());
        scroll.scrollTo(0,0);
        if(demo)example();else{drawTuner();later(0);}
    }
    void example(){
        float f=new float[]{109.0f,110f,111.25f}[demoIndex];
        note.clear();note.update(new Telemetry.Pitch(true,demoIndex,f,1f),reference,now());drawTuner();
    }
    void changeRef(int by){
        reference=Math.max(425,Math.min(450,reference+by));
        if(!demo)getPreferences(MODE_PRIVATE).edit().putInt("reference",reference).apply();
        note.clear();if(demo)example();else drawTuner();
    }
    void drawTuner(){
        if(!tunerPage||tuneButton==null)return;
        long t=now();boolean stale=!demo&&(!knownTuner||t-lastPitch>2400);
        if(stale)knownTuner=false;
        boolean live=activeTuner&&!stale&&(demo||note.valid(t));
        int cents=Math.round(note.cents);boolean inTune=Math.abs(note.cents)<=3;
        int tint=!live?MUTED:inTune?ACC:AMBER;
        refText.setText("A4  ·  "+reference+" Гц");
        tuneState.setText(demo?"ДЕМО":demand==1?"ВКЛЮЧЕНИЕ…":demand==0?"ВЫХОД…":stale?"ЖДУ ОТВЕТ GP-5":activeTuner?"ВЫХОД ПРИГЛУШЁН":"ТЮНЕР ВЫКЛЮЧЕН");
        tuneState.setTextColor(demo||activeTuner?AMBER:MUTED);
        noteText.setText(live?note.name():"—");noteText.setTextColor(live?WHITE:MUTED);
        frequency.setText(live?String.format(new Locale("ru"),"%.1f Гц   ·   %+d ¢",note.hz,cents):"— Гц   ·   — ¢");
        scale.show(live,note.cents);guidance.setTextColor(tint);
        guidance.setText(live?(inTune?"В строю":cents<0?"Подтяни струну ↑":"Ослабь струну ↓"):stale?"Читаю данные тюнера…":activeTuner?"Сыграй одну струну":"Включи тюнер на GP-5");
        boolean off=activeTuner||ownTuner;
        tuneButton.setText(demo?"Следующий пример":demand!=-1?"Подожди…":off?"Выключить и вернуть звук":"Включить тюнер");
        tuneButton.setEnabled(demo||(demand==-1&&(off||knownTuner)));tuneButton.setAlpha(tuneButton.isEnabled()?1f:.55f);
    }
    void command(boolean on){
        if(on)ownTuner=true;
        demand=on?1:0;attempts=0;switchAt=0;note.clear();drawTuner();later(0);
    }
    void leaveTuner(boolean disconnectAfter){
        if(leaving)return;
        closing=disconnectAfter;leaving=true;
        if(!demo&&ownTuner){command(false);return;}
        if(!demo&&activeTuner)toast("Тюнер остаётся включённым на педали. Для выхода нажми футсвитч.");
        finishTuner();
    }
    void finishTuner(){
        boolean end=closing;tunerPage=closing=leaving=false;demand=-1;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(end){disconnect();return;}
        render(true);if(!demo&&foreground)sync();
    }
    @Override protected void onPause(){
        foreground=false;main.removeCallbacks(monitor);
        if(spectrum!=null)spectrum.background();
        if(tunerPage&&ownTuner)command(false);
        dragging=false;super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;nextPreset=0;
        if(spectrum!=null)spectrum.resume();
        if(link!=null&&!busy)later(0);
    }
    int dp(float d){return Math.round(getResources().getDisplayMetrics().density*d);}
    LinearLayout box(int orientation){
        LinearLayout l=new LinearLayout(this);l.setOrientation(orientation);
        if(orientation==0)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    LinearLayout.LayoutParams fill(){return lp(-1,-2);}
    LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,-2,1);}
    GradientDrawable panel(int color,int radius){
        GradientDrawable p=new GradientDrawable();p.setColor(color);p.setCornerRadius(dp(radius));return p;
    }
    TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create(bold&&size<16?"sans-serif-medium":"sans-serif",bold&&size>=16?Typeface.BOLD:Typeface.NORMAL));
        t.setIncludeFontPadding(false);return t;
    }
    GradientDrawable frame(int color,int radius,int border){
        GradientDrawable d=panel(color,radius);d.setStroke(Math.max(1,dp(.72f)),border);return d;
    }
    Drawable press(Drawable normal,int radius){
        return new RippleDrawable(ColorStateList.valueOf(0x33a5eaff),normal,panel(0xffffffff,radius));
    }
    ImageButton icon(String key,String description,int tint,View.OnClickListener handler){
        ImageButton v=new ImageButton(this);v.setImageDrawable(new Glyph(this,key,tint,21));
        v.setPadding(dp(10),dp(10),dp(10),dp(10));v.setMinimumWidth(dp(44));v.setMinimumHeight(dp(44));
        v.setBackground(press(panel(Color.TRANSPARENT,12),12));v.setContentDescription(description);
        v.setOnClickListener(handler);return v;
    }
    TextView button(String s,boolean primary,View.OnClickListener action){
        TextView b=txt(s,14,primary?DARK:WHITE,true);b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10),dp(10),dp(10),dp(10));b.setMinHeight(dp(46));
        b.setBackground(press(primary?panel(ACC,12):frame(ROW,12,0xff303e50),12));
        b.setOnClickListener(action);b.setFocusable(true);return b;
    }
    TextView chip(String s,String glyph,int color,View.OnClickListener click){
        TextView b=txt(s,13,color,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(10),dp(7),dp(10),dp(7));
        b.setCompoundDrawablesWithIntrinsicBounds(new Glyph(this,glyph,color,16),null,null,null);
        b.setCompoundDrawablePadding(dp(6));b.setMinHeight(dp(36));
        b.setBackground(press(frame(PANEL,12,LINE),12));b.setOnClickListener(click);b.setFocusable(true);return b;
    }
    void folded(TextView t){
        t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }
    void head(boolean editing){
        header.removeAllViews();
        TextView brand=txt("LIMIN",19,WHITE,true);brand.setLetterSpacing(.065f);
        brand.setTypeface(Typeface.create("sans-serif-black",Typeface.ITALIC));
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setCompoundDrawablesWithIntrinsicBounds(new Glyph(this,"mark",ACC,27),null,null,null);
        brand.setCompoundDrawablePadding(dp(8));header.addView(brand);
        if(!editing){
            gap(header,7);
            TextView sub=txt("REMOTE",10,MUTED,true);sub.setLetterSpacing(.15f);header.addView(sub);
            header.addView(new Space(this),flex());
            header.addView(icon("logo","Заставка и логотип",MUTED,v->Brand.choose(this)));
            nav.setVisibility(View.GONE);
        }else{
            header.addView(new Space(this),flex());
            connection=chip(demo?"Демо":"GP-5",demo?"close":"bt",demo?AMBER:ACC,x->{
                if(demo){disconnect();return;}
                if(busy)return;
                prompt=new AlertDialog.Builder(this).setTitle("Frost  ·  GP-5")
                    .setMessage("Связь по Bluetooth MIDI. Отключение оставит текущий звук на педали.")
                    .setPositiveButton("Отключить",(d,j)->disconnect()).setNegativeButton("Отмена",null).show();
            });
            connection.setContentDescription(demo?"Выйти из деморежима":"GP-5 подключена по Bluetooth MIDI. Отключить");
            header.addView(connection);gap(header,5);
            header.addView(icon("gear","Настройки GP-5",WHITE,x->ready(this::openSettings)));
        }
    }
    void gap(LinearLayout v,int x){v.addView(new Space(this),v.getOrientation()==0?lp(dp(x),1):lp(1,dp(x)));}
    JSONObject asset(String file)throws Exception{
        try(InputStream i=getAssets().open(file);ByteArrayOutputStream o=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int m;while((m=i.read(b))>0)o.write(b,0,m);
            return new JSONObject(o.toString("UTF-8"));
        }
    }
    String tr(String s){return ru.optString(s,s);}
    String title(String s){
        if(!demo&&presets.legacy()){
            if(s.equals("ENHANCED"))return "2X";
            if(s.equals("STANDARD"))return "LITE";
        }
        String t=tr(s);if(t.equals(s)&&!t.matches(".*[А-ЯЁ].*"))return s;
        if(t.isEmpty())return t;
        return t.substring(0,1)+t.substring(1).toLowerCase(new Locale("ru"));
    }
    boolean fx131(){return demo||presets.fx131();}
    void catalog(int count){
        JSONObject cat=count==136?fx134Catalog:count==133?fx131Catalog:fx87Catalog;
        effects=cat.optJSONObject("effects");groups=cat.optJSONArray("categories");
        colors=cat.optJSONArray("colors");picker=cat.optJSONArray("picker");
    }
    boolean compatible(PresetSync.Snapshot s){
        catalog(presets.count);
        JSONObject model=fx(s.type[s.selected]);
        return s.type[s.selected]==255?s.parameters==0:model!=null&&model.optJSONArray("params").length()==s.parameters;
    }
    void unsupported(){
        if(link!=null)link.close();
        closed("Неизвестный каталог GP-5. Поддерживаются FX134, FX131, FX87 и FX84.");
    }
    JSONObject fx(int id){return effects.optJSONObject(Integer.toString(id));}
    String fxName(int id){
        if(id==255)return "Пустой слот";
        JSONObject f=fx(id);if(f==null)return "Эффект "+id;
        if(id>=133&&id<=135)return LabFx.name(id);
        if(fx131()){
            if(id>=117&&id<=132)id-=49;
            else if(id>=68&&id<=70)id+=16;
            else if(id>=71)return f.optString("name");
        }
        if(id>=84&&id<=86)return new String[]{"Shimmer · октавная реверберация","TapeSat · насыщение ленты","Freeze · удержание звука"}[id-84];
        if(id>=81&&id<=83)return new String[]{"MZ ECO · 44,1 кГц","MZ HQ · 88,2 кГц","MZ ULTRA · 96 кГц"}[id-81];
        if(id==63)return "MEGA · исходная модель";
        if(id>=73&&id<=80)return new String[]{"Fold · волновой перегруз","Spiral · насыщение","Chopper · ритмическая нарезка","Solar · фузз","Lo-Fi · цифровое эхо","Ring · кольцевое эхо","Sweep · эхо с фильтром","Ice · модулированное эхо"}[id-73];
        if(id>=68&&id<=72)return new String[]{"Хорус","Флэнжер","Вибрато","Тремоло","Задержка"}[id-68]+" · Black Pill";
        return f.optString("name");
    }
    int color(int id){JSONObject f=fx(id);return f==null?MUTED:Color.parseColor(colors.optString(f.optInt("category"),"#60e1cc"));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        try{
            fx134Catalog=asset("effects.json");fx131Catalog=asset("effects131.json");fx87Catalog=asset("effects87.json");
            catalog(136);ru=asset("ru.json");
        }catch(Exception e){setContentView(txt("Не удалось загрузить каталог.",18,WHITE,true));return;}
        root=box(1);root.setBackgroundColor(BG);setContentView(root);
        header=box(0);header.setPadding(dp(16),dp(5),dp(8),dp(5));header.setMinimumHeight(dp(55));
        root.addView(header,fill());
        notice=txt("",13,MUTED,false);notice.setPadding(dp(16),dp(3),dp(16),dp(5));root.addView(notice,fill());
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(false);
        body=box(1);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=box(0);nav.setBackgroundColor(0xff111822);nav.setPadding(dp(2),dp(1),dp(2),dp(3));root.addView(nav,fill());
        home("Педаль не подключена");
    }
    void refreshLogo(){if(link==null&&!demo){animated=false;home("Педаль не подключена");}}
    void home(String status){
        if(browser!=null){browser.dismiss();browser=null;}
        if(menu!=null)menu.dismiss();
        if(prompt!=null)prompt.dismiss();
        resetMonitor();lastPreset=-2;loadGauge=null;selectEmpty=-1;foldedChain=false;
        demo=busy=changing=editable=false;lastRefusals=-1;selected=0;
        head(false);body.removeAllViews();
        body.setPadding(dp(20),0,dp(20),dp(22));
        notice.setVisibility(View.GONE);
        boolean custom=Brand.file(this).isFile();
        View art=custom?new Brand(this):new PedalArt(this);
        art.setOnClickListener(x->Brand.choose(this));art.setContentDescription("Выбрать логотип или анимацию");
        int height=getResources().getConfiguration().screenHeightDp;
        body.addView(art,lp(-1,dp(Math.min(272,Math.max(162,height-450)))));
        if(custom){boolean play=!animated;animated=true;art.post(()->((Brand)art).start(play));}
        gap(body,16);
        TextView title=txt("Valeton GP-5",29,WHITE,true);title.setGravity(Gravity.CENTER);body.addView(title,fill());
        gap(body,8);
        TextView tip=txt("Включи Bluetooth на телефоне и в меню «Система» на педали.",15,MUTED,false);
        tip.setGravity(Gravity.CENTER);tip.setLineSpacing(dp(3),1);tip.setPadding(dp(4),0,dp(4),0);body.addView(tip,fill());
        if(!"Педаль не подключена".equals(status)){
            TextView info=txt(status,13,AMBER,false);info.setGravity(Gravity.CENTER);gap(body,9);body.addView(info,fill());
        }
        gap(body,20);
        connect=button("Подключить",true,v->permissions());
        connect.setTextSize(16);connect.setMinHeight(dp(52));
        connect.setCompoundDrawablesWithIntrinsicBounds(new Glyph(this,"bt",DARK,20),null,new Glyph(this,"arrow",DARK,19),null);
        connect.setCompoundDrawablePadding(dp(7));
        body.addView(connect,fill());gap(body,9);
        body.addView(button("Попробовать без педали",false,v->demo()),fill());
        gap(body,6);
        TextView demoHelp=txt("В демо открой «Пресеты» для просмотра №37–45 без звука.",12,MUTED,false);
        demoHelp.setGravity(Gravity.CENTER);body.addView(demoHelp,fill());gap(body,17);
        TextView choc=chip("Chocolate Plus","midi",WHITE,v->showChocolate());
        choc.setMinHeight(dp(46));choc.setCompoundDrawablesWithIntrinsicBounds(new Glyph(this,"midi",ACC,20),null,new Glyph(this,"right",MUTED,16),null);
        body.addView(choc,fill());gap(body,14);
        TextView about=txt("Frost Remote  1.5.0    ·    FX134 R21.1",11,MUTED,false);
        about.setGravity(Gravity.CENTER);body.addView(about,fill());scroll.scrollTo(0,0);
    }
    void permissions(){
        String[] ps=Build.VERSION.SDK_INT>=31?new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"}:new String[]{"android.permission.ACCESS_FINE_LOCATION"};
        for(String p:ps)if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED){requestPermissions(ps,7);return;}
        begin();
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] result){
        super.onRequestPermissionsResult(request,names,result);
        if(request!=7)return;
        for(int r:result)if(r!=PackageManager.PERMISSION_GRANTED){
            toast(Build.VERSION.SDK_INT>=31?"Разреши «Устройства поблизости» в настройках приложения.":"Для поиска BLE на этой версии Android разреши доступ к местоположению и включи геолокацию.");return;
        }
        if(result.length>0)begin();
    }
    void begin(){
        if(link!=null)return;
        home("Педаль не подключена");body.removeAllViews();header.getChildAt(header.getChildCount()-1).setVisibility(View.INVISIBLE);
        gap(body,72);ProgressBar loading=new ProgressBar(this);
        loading.setIndeterminateTintList(ColorStateList.valueOf(ACC));
        LinearLayout.LayoutParams center=lp(dp(48),dp(48));center.gravity=Gravity.CENTER;body.addView(loading,center);
        gap(body,24);TextView title=txt("Подключение GP-5",22,WHITE,true);title.setGravity(Gravity.CENTER);body.addView(title,fill());
        gap(body,12);TextView detail=txt("Оставь педаль рядом с телефоном. Сопряжение в настройках Android не требуется.",15,MUTED,false);detail.setGravity(Gravity.CENTER);
        body.addView(detail,fill());gap(body,24);
        connect=button("Отмена",false,v->disconnect());body.addView(connect,fill());
        status("Ищу Frost…");link=new Link(this,this);link.start();
    }
    void disconnect(){
        if(tunerPage&&!demo){leaveTuner(true);return;}
        if(link!=null)link.close();closed("Педаль не подключена");
    }
    @Override public void closed(String s){main.removeCallbacks(delayedRead);link=null;if(extra!=null)extra.close();
        if(!demo&&(activeTuner||ownTuner))s+=" Если тюнер ещё включён, нажми футсвитч для возврата звука.";
        home(s);}
    @Override public void status(String s){
        notice.setText(s);
        boolean quiet=s.isEmpty()||s.equals("Читаю настройки…")||s.equals("Проверяю изменение…");
        notice.setVisibility(quiet?View.GONE:View.VISIBLE);
        notice.setTextColor(MUTED);
    }
    @Override public void opened(){connect.setText("Отключить");busy=true;status("Читаю цепочку…");link.ask(126,24);}
    @Override protected void onDestroy(){if(spectrum!=null)spectrum.discard();spectrumPending=null;if(browser!=null)browser.dismiss();if(prompt!=null)prompt.dismiss();if(menu!=null)menu.dismiss();if(chocolate!=null)chocolate.window.dismiss();if(intro!=null&&intro.dialog!=null)intro.dialog.dismiss();if(extra!=null)extra.close();main.removeCallbacksAndMessages(null);if(link!=null)link.close();link=null;super.onDestroy();}
    @Override public void onBackPressed(){if(tunerPage)leaveTuner(false);else if(demo||link!=null)disconnect();else super.onBackPressed();}
    void defaults(int slot,int id){
        type[slot]=id;enabled[slot]=false;Arrays.fill(values[slot],0);
        if(fx(id)!=null){JSONArray a=fx(id).optJSONArray("params");for(int i=0;i<a.length();i++)values[slot][i]=a.optJSONObject(i).optInt("initial");}
    }
    void demo(){
        demoTitle="Демо-цепочка";
        catalog(136);demo=editable=true;busy=false;n=9;selected=0;demoCtl=0;
        for(int i=0;i<n;i++){order[i]=i;defaults(i,demoTypes[i]);}enabled[0]=enabled[2]=enabled[3]=enabled[6]=true;
        connect.setText("Подключить");render(true);
    }
    void bad(){if(link!=null)link.close();closed("Ответ педали не распознан. Вернись на главный экран GP-5 и повтори.");}
    @Override public void reply(byte[] b){
        int cmd=Wire.u(b[1]);
        if(cmd==28&&spectrumPending!=null){
            SpectrumPage p=spectrumPending;spectrumPending=null;
            if(p==spectrum)p.receive(b);
            afterPoll();return;
        }
        if(cmd==54&&levels.ctlPending){levels.ctlReply(b,now());paintLevels();afterPoll();return;}
        if(cmd==1||cmd==3||cmd==4){telemetry(b);return;}
        if(cmd==28&&levels.pending){
            long t=now();levels.accept(b,t);paintLevels();
            main.removeCallbacks(expireLevels);
            main.postDelayed(expireLevels,Telemetry.Levels.STALE+5);
            afterPoll();return;
        }
        if(cmd==28){onPreset(b);return;}
        if(extra!=null){extra.reply(b);return;}
        if(cmd==24){
            if(b[2]!=1){retryRead();return;}
            try{presets.pending=new PresetSync.Snapshot(b,selected);}
            catch(IllegalArgumentException e){bad();return;}
            if(!presets.pending.editable&&changing&&retries++<5){retryRead();return;}
            link.ask(126,20,presets.pending.selected);
        }else if(cmd==20){
            if(presets.pending==null||!presets.pending.attach(b)){retryRead();return;}
            link.ask(presets.request());
        }else if(cmd>=21&&cmd<=23){
            if(b[2]!=1)toast("Педаль занята или отклонила изменение.");
            main.postDelayed(delayedRead,cmd==23?400:130);
        }
    }
    // Discard partial data on a recall. Do not combine two different presets.
    void retryRead(){
        presets.invalidate();
        busy=true;
        if(++staleReads==4)status("Жду окончания переключения на GP-5…");
        main.removeCallbacks(delayedRead);
        main.postDelayed(delayedRead,staleReads<5?160:600);
    }
    void onPreset(byte[] b){
        if(legacyEdit!=null){
            Runnable write=legacyEdit;legacyEdit=null;
            if(presets.status(b)==PresetSync.Action.NONE)write.run();
            else{toast("Пресет сменился. Правка отменена.");retryRead();}
            return;
        }
        boolean verifying=presets.busyRead();
        if(!verifying&&(extra!=null||spectrum!=null||tunerPage||busy||dragging||!foreground)){
            nextPreset=0;afterPoll();return;
        }
        switch(presets.status(b)){
            case UNSUPPORTED:unsupported();return;
            case REQUEST_LEGACY:link.ask(presets.request());break;
            case READ:sync();break;
            case RETRY:
                if(verifying)retryRead();
                else{nextPreset=now()+180;afterPoll();}
                break;
            case PUBLISH:
                PresetSync.Snapshot s=presets.shown;
                if(!compatible(s)){unsupported();return;}
                levels.published(presets.preset,s.revision);
                n=s.n;selected=s.selected;editable=s.editable;
                System.arraycopy(s.type,0,type,0,n);
                System.arraycopy(s.order,0,order,0,n);
                System.arraycopy(s.enabled,0,enabled,0,n);
                System.arraycopy(s.values,0,values[selected],0,s.values.length);
                if(lastRefusals!=-1&&s.refusals!=lastRefusals)
                    toast(s.reason==2?"Предел нагрузки DSP. Упрости цепочку.":"Педаль отклонила изменение цепочки.");
                lastRefusals=s.refusals;
                staleReads=readMisses=0;busy=changing=false;
                nextPreset=now()+450;
                render(false);break;
            default:afterPoll();
        }
    }
    int retries;
    void sync(){
        if(demo){render(false);return;}
        if(link==null||busy)return;
        busy=true;status("Читаю настройки…");edit(()->link.ask(126,24));
    }
    void set(int cmd,int p,int v){
        if(busy||!editable)return;
        if(!demo&&(link==null||presets.shown==null||tunerPage))return;
        if(cmd==23&&!PresetSync.allowed(v,demo?136:presets.count))return;
        if(cmd==21&&(p<0||p>=(demo?10:presets.shown.parameters)))return;
        if(demo){
            if(cmd==21)values[selected][p]=v;
            if(cmd==22)enabled[selected]=v!=0;
            if(cmd==23){
                if(type[selected]!=v)demoCtl&=~(1<<selected);
                defaults(selected,v);
            }
            render(false);return;
        }
        busy=changing=true;retries=0;status("Проверяю изменение…");
        final int editSlot=selected;
        final PresetSync.Snapshot original=presets.shown;
        final boolean pulse=cmd==21&&p==0&&v==1&&presets.fx134()&&LabFx.isLab(type[editSlot]);
        final long pressed=now();
        edit(()->{
            if(pulse&&(!foreground||now()-pressed>1000||selected!=editSlot||presets.shown!=original||
                !enabled[editSlot]||!LabFx.canPulse(type[editSlot],values[editSlot]))){
                changing=busy=false;nextPreset=0;status("Запуск отменён.");later(80);return;
            }
            int[] q=cmd==21?presets.edit(126,cmd,selected,p,v&255,(v>>8)&255):presets.edit(126,cmd,selected,v);
            if(presets.legacy()){
                // FX84 lacks the atomic guard. Recheck before a write.
                legacyEdit=()->link.ask(q);link.ask(presets.request());
            }else link.ask(q);
        });
    }
    void render(boolean reset){
        boolean changed=lastPreset!=presets.preset;lastPreset=presets.preset;
        if(changed)foldedChain=false;
        boolean openBrowser=selectEmpty==selected&&!changed&&type[selected]==255&&editable&&foreground;
        selectEmpty=-1;
        int top=reset||changed?0:scroll.getScrollY();
        if(changed&&browser!=null)browser.dismiss();
        head(true);tabs();
        body.removeAllViews();body.setPadding(dp(14),dp(3),dp(14),dp(26));
        status(demo||editable?"":"Только чтение. Выйди из меню педали.");
        notice.setTextColor(AMBER);
        marks=null;
        Board board=new Board(this);board.preset();meterRow();
        marks=new BlockMarks(this);board.chain();marks.update();
        if(!demo)later(75);
        scroll.post(()->scroll.scrollTo(0,top));
        if(openBrowser)choose();
    }
    String format(JSONObject p,int value){
        JSONArray a=p.optJSONArray("labels");
        if(a!=null)return title(a.optString(value-p.optInt("min"),""+value));
        int scale=p.optInt("scale",1);
        String s=scale==1?""+value:java.math.BigDecimal.valueOf(value).divide(java.math.BigDecimal.valueOf(scale)).stripTrailingZeros().toPlainString().replace('.',',');
        String unit=p.optString("unit");if("HZ".equals(unit))unit="Гц";if("MS".equals(unit))unit="мс";if("DB".equals(unit))unit="дБ";
        return s+(unit.isEmpty()?"":" "+unit);
    }
    boolean sameView(PresetSync.Snapshot original){
        if(original==presets.shown)return true;
        toast("Пресет или цепочка изменились. Выбери параметр ещё раз.");return false;
    }
    void choose(){
        if(!editable||busy||dragging)return;
        if(browser!=null)browser.dismiss();
        browser=new EffectBrowser(this);browser.show();
    }
    void confirm(int id){
        final PresetSync.Snapshot shown=presets.shown;
        final int slot=selected;final PresetSync session=presets;
        final int current=type[slot];
        if(id==current||!editable||busy||dragging||tunerPage||extra!=null)return;
        boolean remove=id==255;
        if(current==255||(demo&&!remove)){set(23,0,id);return;}
        int pos=0;
        while(pos<n&&order[pos]!=slot)pos++;
        if(pos==n)return;
        String message=remove
            ?"Блок "+R8.num(pos+1)+"  ·  "+fxName(current)+"\n\nПараметры блока и его назначение CTL сбросятся."
                +(current==3?" Файл IR останется в памяти.":current==33?" Модель усилителя останется в памяти.":"")
            :fxName(current)+"  →  "+fxName(id)+"\nТекущие параметры блока сбросятся.";
        prompt=new AlertDialog.Builder(this).setTitle(remove?"Удалить эффект?":"Заменить эффект?")
            .setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton(remove?"Удалить":"Применить",(d,j)->{
                if(session==presets&&slot==selected&&type[slot]==current&&sameView(shown))set(23,0,id);
            }).show();
        if(remove)prompt.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xffff999e);
    }
}
