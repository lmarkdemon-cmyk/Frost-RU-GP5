package ru.frost.remote;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public final class MainActivity extends Activity implements Link.Events {
    static final int BG=0xff0a131d, PANEL=0xff142330, ROW=0xff1e3241, WHITE=0xfff3f7fb,
        MUTED=0xffa4bbca,ACC=0xff60e1cc,AMBER=0xffffc47a,DARK=0xff0b2827;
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
    void controllerButton(){
        body.addView(button("Контроллер   ·   Chocolate Plus",false,v->{
            if(chocolate==null&&!isFinishing()){
                chocolate=new ChocolatePanel(this);
                chocolate.show();
            }
        }),fill());
        gap(body,14);
    }
    void pairTools(String l,Runnable left,String r,Runnable right){
        LinearLayout bar=box(0);
        bar.addView(button(l,false,x->{if(!busy&&extra==null)left.run();}),flex());gap(bar,8);
        bar.addView(button(r,false,x->{if(!busy&&extra==null)right.run();}),flex());
        body.addView(bar,fill());gap(body,8);
    }
    void toolsRow(){
        pairTools("Пресеты",()->new Deck(this).presets(),"Цепочка и CTL",()->new Deck(this).chain());
        pairTools("Сцены и TAP",()->new Deck(this).play(),"Память и копии",()->{
            if(demo){toast("Для чтения памяти нужна GP-5 с FX87 RU R8.");return;}
            new Vault(this).home();
        });
        LinearLayout tools=box(0);
        tools.addView(button("NAM и IR",false,x->{if(!busy&&extra==null)new Library(this).show();}),flex());
        gap(tools,8);tools.addView(button("Настройки",false,x->{if(!busy&&extra==null)new Extras(this).settings();}),flex());
        body.addView(tools,fill());gap(body,10);controllerButton();
    }
    LinearLayout root,body,chain,detail;
    HorizontalScrollView strip;
    TextView notice,connect,heading,refresh;
    ScrollView scroll;
    JSONObject effects,ru;
    JSONArray groups,colors,picker;
    int selected=0,n=9,lastRefusals=-1;
    boolean demo,busy,editable,changing;
    final int[] type=new int[9],order=new int[9];
    final boolean[] enabled=new boolean[9];
    final int[][] values=new int[9][8];
    final int[] demoTypes={63,81,82,83,84,85,86,33,255};
    PresetSync presets=new PresetSync();
    long nextPreset;
    boolean dragging;
    int staleReads, readMisses;
    final Runnable delayedRead=()->{if(link!=null&&link.idle())link.ask(126,24);};
    // Telemetry is lower priority than edits. Control requests are serialized
    // with SysEx and verified against the actual DSP active flag.
    final Runnable monitor=this::tick;
    Telemetry.Meter meter=new Telemetry.Meter();
    final Telemetry.Note note=new Telemetry.Note();
    TextView dspText,tuneButton,tuneState,noteText,frequency,guidance,refText;
    ProgressBar dspBar;
    PitchScale scale;
    boolean tunerPage,foreground,activeTuner,knownTuner,ownTuner,leaving,closing;
    int demand=-1,attempts,token=0x464b0102,reference=440,demoIndex=0;
    long nextDsp,nextPitch,switchAt,lastPitch;
    Runnable waitingEdit,legacyEdit;
    static long now(){return SystemClock.elapsedRealtime();}
    void later(long ms){main.removeCallbacks(monitor);main.postDelayed(monitor,ms);}
    void resetMonitor(){
        main.removeCallbacks(monitor);waitingEdit=legacyEdit=null;
        main.removeCallbacks(delayedRead);
        presets=new PresetSync();nextPreset=0;dragging=false;staleReads=readMisses=0;
        meter=new Telemetry.Meter();dspText=null;dspBar=null;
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
                link.tuner(demand==1);return;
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
        later(tunerPage?55:200);
    }
    @Override public void controlSent(){later(150);}
    @Override public void missed(int cmd){
        if(extra!=null&&(cmd>=48||cmd==24||cmd==25||cmd==26||cmd==32||cmd==34||cmd==21)){extra.missed(cmd);return;}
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
        LinearLayout line=box(0),col=box(1);line.setBackground(panel(PANEL,14));
        line.setPadding(dp(13),dp(10),dp(10),dp(10));
        dspText=txt("DSP   —",15,WHITE,true);col.addView(dspText);gap(col,4);
        dspBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        dspBar.setMax(100);dspBar.setProgressBackgroundTintList(ColorStateList.valueOf(ROW));
        col.addView(dspBar,lp(-1,dp(10)));line.addView(col,flex());gap(line,15);
        line.addView(button(tunerPage?"К цепочке":"Тюнер",false,v->{
            if(busy)return;
            if(tunerPage)leaveTuner(false);else openTuner();
        }));
        body.addView(line,fill());gap(body,12);paintMeter();
    }
    void paintMeter(){
        if(dspText==null)return;
        int v=demo?-1:meter.value(now());
        int tint=v>=100?0xffff8587:v>=85?AMBER:ACC;
        String text=demo?"DSP   ·   Демо":v<0?"DSP   —":"DSP   "+v+" %";
        if(!text.contentEquals(dspText.getText())){
            dspText.setText(text);dspText.setTextColor(v<0?MUTED:tint);
            dspBar.setProgressTintList(ColorStateList.valueOf(tint));
            dspBar.setProgress(Math.max(0,Math.min(v,100)));
        }
    }
    void openTuner(){
        if(busy)return;
        heading.setText("Тюнер");tunerPage=true;knownTuner=demo;activeTuner=demo;ownTuner=false;
        demand=-1;demoIndex=0;lastPitch=nextPitch=0;note.clear();
        reference=getPreferences(MODE_PRIVATE).getInt("reference",440);
        body.removeAllViews();meterRow();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status(demo?"Деморежим  ·  Пример показаний":"Тюнер GP-5  ·  Сигнал с педали");
        LinearLayout card=box(1);card.setGravity(Gravity.CENTER_HORIZONTAL);card.setBackground(panel(PANEL,20));
        card.setPadding(dp(14),dp(17),dp(14),dp(17));body.addView(card,fill());
        tuneState=txt("",14,MUTED,true);card.addView(tuneState);gap(card,6);
        noteText=txt("—",62,WHITE,true);card.addView(noteText);
        frequency=txt("",16,MUTED,false);card.addView(frequency);gap(card,9);
        scale=new PitchScale(this);card.addView(scale,lp(-1,dp(76)));
        guidance=txt("",17,ACC,true);guidance.setGravity(Gravity.CENTER);card.addView(guidance,fill());gap(card,17);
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
        body.addView(txt(demo?"Здесь показаны три примера настройки струны. Подключи GP-5 для измерения.":"При включении тюнера GP-5 приглушит выход. Кнопки ± меняют A4 на телефоне. Через «Сверить A4» можно сохранить эталон на педали. Если связь оборвётся, коротко нажми футсвитч на педали для выхода из тюнера.",14,MUTED,false));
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
        tuneState.setText(demo?"ПРИМЕР":demand==1?"ВКЛЮЧЕНИЕ…":demand==0?"ВЫХОД…":stale?"ЖДУ ОТВЕТ GP-5":activeTuner?"ВЫХОД ПРИГЛУШЁН":"ТЮНЕР ВЫКЛЮЧЕН");
        tuneState.setTextColor(activeTuner?AMBER:MUTED);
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
        if(tunerPage&&ownTuner)command(false);
        dragging=false;super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;nextPreset=0;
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
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setIncludeFontPadding(false);return t;
    }
    TextView button(String s,boolean primary,View.OnClickListener action){
        TextView b=txt(s,14,primary?DARK:WHITE,true);b.setGravity(Gravity.CENTER);
        b.setPadding(dp(13),dp(10),dp(13),dp(10));b.setMinHeight(dp(46));
        b.setBackground(panel(primary?ACC:ROW,13));b.setOnClickListener(action);b.setFocusable(true);return b;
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
    JSONObject fx(int id){return effects.optJSONObject(Integer.toString(id));}
    String fxName(int id){
        if(id==255)return "Пустой слот";
        JSONObject f=fx(id);if(f==null)return "Эффект "+id;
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
            JSONObject cat=asset("effects.json");effects=cat.getJSONObject("effects");groups=cat.getJSONArray("categories");
            colors=cat.getJSONArray("colors");picker=cat.getJSONArray("picker");ru=asset("ru.json");
        }catch(Exception e){setContentView(txt("Не удалось загрузить каталог.",18,WHITE,true));return;}
        root=box(1);root.setBackgroundColor(BG);root.setPadding(dp(18),dp(18),dp(18),0);
        setContentView(root);
        LinearLayout head=box(0),brand=box(1);
        TextView badge=txt("FROST  /  GP-5",12,ACC,true);badge.setLetterSpacing(.12f);brand.addView(badge);gap(brand,4);
        heading=txt("Эффекты",26,WHITE,true);brand.addView(heading);
        head.addView(brand,flex());connect=button("Подключить",true,v->{if(link!=null)disconnect();else permissions();});head.addView(connect);
        root.addView(head,fill());gap(root,12);
        notice=txt("",14,MUTED,false);notice.setMinHeight(dp(23));root.addView(notice,fill());
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(false);
        body=box(1);body.setPadding(0,dp(12),0,dp(26));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,lp(-1,0));((LinearLayout.LayoutParams)scroll.getLayoutParams()).weight=1;
        home("Педаль не подключена");
    }
    void refreshLogo(){if(link==null&&!demo){animated=false;home("Педаль не подключена");}}
    void home(String status){
        resetMonitor();heading.setText("Эффекты");
        demo=busy=changing=editable=false;lastRefusals=-1;selected=0;
        body.removeAllViews();notice.setText(status);notice.setTextColor(MUTED);connect.setText("Подключить");
        Brand logo=new Brand(this);logo.setOnClickListener(x->Brand.choose(this));body.addView(logo,lp(-1,dp(108)));gap(body,14);
        boolean playLogo=!animated;animated=true;logo.post(()->logo.start(playLogo));
        LinearLayout card=box(1);card.setPadding(dp(19),dp(20),dp(19),dp(21));card.setBackground(panel(PANEL,20));
        card.addView(txt("BLUETOOTH MIDI",12,ACC,true));gap(card,12);
        card.addView(txt("Подключи GP-5",23,WHITE,true));gap(card,12);
        TextView guide=txt("1. На педали открой «Система» и включи Bluetooth.\n\n2. Включи Bluetooth на телефоне и нажми «Подключить».\n\n3. Разреши поиск устройств поблизости. Приложение найдёт Frost автоматически.",16,WHITE,false);
        guide.setLineSpacing(dp(3),1);card.addView(guide);gap(card,18);
        card.addView(txt("Сопряжение в настройках телефона не требуется. Звук остаётся на педали.",14,MUTED,false));
        body.addView(card,fill());gap(body,18);
        controllerButton();
        body.addView(button("Попробовать без педали",false,v->demo()),fill());gap(body,15);
        body.addView(txt("В деморежиме доступны 87 эффектов без передачи команд. Аудио не воспроизводится.",14,MUTED,false));gap(body,24);
        body.addView(button("Свой логотип при запуске",false,x->Brand.choose(this)),fill());gap(body,12);
        body.addView(txt("Из видео можно выбрать 1–3 секунды без звука. Для изображений подойдут PNG, JPG, GIF или WebP до 8 МБ. Анимация GIF и WebP доступна с Android 9.",13,MUTED,false));gap(body,18);
        body.addView(txt("FROST REMOTE    /    0.8.0    •    FX87",11,MUTED,true));
        scroll.scrollTo(0,0);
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
        home("Ищу Frost…");body.removeAllViews();connect.setText("Отмена");link=new Link(this,this);link.start();
    }
    void disconnect(){
        if(tunerPage&&!demo){leaveTuner(true);return;}
        if(link!=null)link.close();closed("Педаль не подключена");
    }
    @Override public void closed(String s){main.removeCallbacks(delayedRead);link=null;if(extra!=null)extra.close();
        if(!demo&&(activeTuner||ownTuner))s+=" Если тюнер ещё включён, нажми футсвитч для возврата звука.";
        home(s);}
    @Override public void status(String s){notice.setText(s);}
    @Override public void opened(){connect.setText("Отключить");busy=true;status("Читаю цепочку…");link.ask(126,24);}
    @Override protected void onDestroy(){if(chocolate!=null)chocolate.window.dismiss();if(intro!=null&&intro.dialog!=null)intro.dialog.dismiss();if(extra!=null)extra.close();main.removeCallbacksAndMessages(null);if(link!=null)link.close();link=null;super.onDestroy();}
    @Override public void onBackPressed(){if(tunerPage)leaveTuner(false);else if(demo||link!=null)disconnect();else super.onBackPressed();}
    void defaults(int slot,int id){
        type[slot]=id;enabled[slot]=false;Arrays.fill(values[slot],0);
        if(fx(id)!=null){JSONArray a=fx(id).optJSONArray("params");for(int i=0;i<a.length();i++)values[slot][i]=a.optJSONObject(i).optInt("initial");}
    }
    void demo(){
        demo=editable=true;busy=false;n=9;selected=0;demoCtl=0;
        for(int i=0;i<n;i++){order[i]=i;defaults(i,demoTypes[i]);}enabled[0]=true;
        connect.setText("Подключить");render(true);
    }
    void bad(){if(link!=null)link.close();closed("Ответ педали не распознан. Вернись на главный экран GP-5 и повтори.");}
    @Override public void reply(byte[] b){
        int cmd=Wire.u(b[1]);
        if(cmd==1||cmd==3||cmd==4){telemetry(b);return;}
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
        if(!verifying&&(extra!=null||tunerPage||busy||dragging||!foreground)){
            nextPreset=0;afterPoll();return;
        }
        switch(presets.status(b)){
            case REQUEST_LEGACY:link.ask(presets.request());break;
            case READ:sync();break;
            case RETRY:
                if(verifying)retryRead();
                else{nextPreset=now()+180;afterPoll();}
                break;
            case PUBLISH:
                PresetSync.Snapshot s=presets.shown;
                n=s.n;selected=s.selected;editable=s.editable;
                System.arraycopy(s.type,0,type,0,n);
                System.arraycopy(s.order,0,order,0,n);
                System.arraycopy(s.enabled,0,enabled,0,n);
                System.arraycopy(s.values,0,values[selected],0,8);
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
        if(demo){
            if(cmd==21)values[selected][p]=v;
            if(cmd==22)enabled[selected]=v!=0;
            if(cmd==23)defaults(selected,v);
            render(false);return;
        }
        if(link==null||tunerPage)return;
        busy=changing=true;retries=0;status("Проверяю изменение…");
        edit(()->{
            int[] q=cmd==21?presets.edit(126,cmd,selected,p,v&255,(v>>8)&255):presets.edit(126,cmd,selected,v);
            if(presets.legacy()){
                // FX84 lacks the atomic guard. Recheck before a write.
                legacyEdit=()->link.ask(q);link.ask(presets.request());
            }else link.ask(q);
        });
    }
    void render(boolean reset){
        heading.setText("Эффекты");int top=reset?0:scroll.getScrollY();
        body.removeAllViews();
        notice.setTextColor(demo?AMBER:editable?ACC:AMBER);
        status(demo?"Деморежим  ·  Без связи с педалью":editable?"●  Frost  ·  Bluetooth MIDI":"Только чтение. Выйди из меню педали.");
        meterRow();toolsRow();if(!demo)later(75);
        LinearLayout h=box(0);h.addView(txt(demo?"Цепочка":presets.label(),18,WHITE,true),flex());
        refresh=button(demo?"Выйти из демо":"Обновить",false,v->{if(demo)home("Педаль не подключена");else sync();});
        h.addView(refresh);body.addView(h,fill());gap(body,10);
        int pos=0;
        for(int i=0;i<n;i++)if(order[i]==selected)pos=i;
        for(int row=0;row<n/3;row++){
            LinearLayout l=box(0);
            for(int k=0;k<3;k++){
                int j=row*3+k,s=order[j],id=type[s];boolean pick=selected==s;
                if(k>0)gap(l,7);
                LinearLayout tile=box(1);GradientDrawable bg=panel(pick?0xff1c393f:PANEL,12);
                if(pick)bg.setStroke(dp(2),ACC);tile.setBackground(bg);
                tile.setPadding(dp(11),dp(9),dp(7),dp(10));
                TextView name=txt(id==255?"＋":fx(id)==null?"?":fx(id).optString("short"),15,pick||enabled[s]?WHITE:MUTED,true);
                tile.addView(txt("0"+(j+1)+(id==255?"":enabled[s]?"  ● ВКЛ":"  ○ ВЫКЛ"),11,id==255?MUTED:enabled[s]?color(id):MUTED,true));gap(tile,5);tile.addView(name);
                tile.setOnClickListener(v->{if(busy)return;selected=s;scroll.scrollTo(0,0);if(demo)render(true);else sync();});
                tile.setFocusable(true);l.addView(tile,flex());
            }
            body.addView(l,fill());gap(body,7);
        }
        gap(body,10);
        detail=box(1);detail.setBackground(panel(PANEL,19));detail.setPadding(dp(15),dp(16),dp(15),dp(15));body.addView(detail,fill());
        int id=type[selected];JSONObject f=fx(id);
        detail.addView(txt("БЛОК 0"+(pos+1)+(f==null?"":"   /   "+tr(groups.optString(f.optInt("category")))),11,color(id),true));gap(detail,7);
        detail.addView(txt(fxName(id),20,WHITE,true));gap(detail,12);
        LinearLayout actions=box(0);
        if(f!=null){
            TextView toggle=button(enabled[selected]?"Выключить":"Включить",!enabled[selected],v->set(22,0,enabled[selected]?0:1));
            actions.addView(toggle,flex());gap(actions,8);
        }
        actions.addView(button(f==null?"Добавить эффект":"Заменить",f==null,v->{if(!busy&&editable)choose();}),flex());
        detail.addView(actions,fill());
        if(id==3&&!demo){
            gap(detail,9);
            detail.addView(button("Активный кабинет IR  ·  выбор",false,v->{
                if(!busy&&extra==null)new Vault(this).cabinet(selected);
            }),fill());
        }
        if(f!=null){
            JSONArray params=f.optJSONArray("params");
            for(int p=0;p<params.length();p++)param(p,params.optJSONObject(p));
        }
        gap(body,14);body.addView(txt(demo?"Изменения в деморежиме остаются на экране телефона.":"Изменения слышны сразу. Для записи нажми «Пресеты» → «Сохранить текущий пресет». При смене пресета цепочка обновится автоматически.",13,MUTED,false));
        scroll.post(()->scroll.scrollTo(0,top));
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
    void param(int index,JSONObject p){
        final PresetSync.Snapshot shown=presets.shown;
        int val=values[selected][index],lo=p.optInt("min"),hi=p.optInt("max"),step=Math.max(1,p.optInt("step",1));
        gap(detail,17);
        LinearLayout line=box(0);line.addView(txt(title(p.optString("name")),15,WHITE,false),flex());
        TextView value=txt(format(p,val),15,ACC,true);line.addView(value);detail.addView(line,fill());
        JSONArray labels=p.optJSONArray("labels");
        if(labels!=null){
            String[] list=new String[labels.length()];for(int i=0;i<list.length;i++)list[i]=title(labels.optString(i));
            gap(detail,4);value.setText(format(p,val)+"  ▾");line.setMinimumHeight(dp(42));
            line.setOnClickListener(v->{if(!busy&&editable)new AlertDialog.Builder(this).setTitle(title(p.optString("name"))).setSingleChoiceItems(list,val-lo,(d,j)->{d.dismiss();if(j+lo!=val&&sameView(shown))set(21,index,j+lo);}).show();});
        }else{
            LinearLayout ctr=box(0);
            TextView minus=button("−",false,v->{if(val>lo)set(21,index,Math.max(lo,val-step));});
            TextView plus=button("+",false,v->{if(val<hi)set(21,index,Math.min(hi,val+step));});
            SeekBar bar=new SeekBar(this);bar.setMax(hi-lo);bar.setProgress(val-lo);
            bar.setThumbTintList(ColorStateList.valueOf(ACC));bar.setProgressTintList(ColorStateList.valueOf(ACC));
            bar.setContentDescription(title(p.optString("name")));bar.setEnabled(editable);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                int snapped=val;
                public void onStartTrackingTouch(SeekBar b){dragging=true;}
                public void onProgressChanged(SeekBar b,int x,boolean user){
                    if(!user)return;
                    snapped=x==hi-lo?hi:Math.min(hi,lo+Math.round(x/(float)step)*step);value.setText(format(p,snapped));
                }
                public void onStopTrackingTouch(SeekBar b){
                    dragging=false;if(busy||shown!=presets.shown){b.setProgress(val-lo);value.setText(format(p,val));return;}
                    b.setProgress(snapped-lo);if(snapped!=val)set(21,index,snapped);
                }
            });
            gap(detail,4);ctr.addView(minus,lp(dp(44),dp(44)));ctr.addView(bar,flex());ctr.addView(plus,lp(dp(44),dp(44)));detail.addView(ctr,fill());
        }
    }
    void choose(){
        final PresetSync.Snapshot shown=presets.shown;
        boolean has87=demo||presets.count>=87;
        int offset=has87?4:3;
        ArrayList<String> labels=new ArrayList<>();labels.add("★  Metal Zone");labels.add("★  FX81");labels.add("★  Black Pill");
        if(has87)labels.add("★  Новое в FX87");
        for(int i=0;i<groups.length();i++)labels.add(title(groups.optString(i)));
        if(type[selected]!=255)labels.add("Убрать эффект");
        new AlertDialog.Builder(this).setTitle("Группа эффектов").setItems(labels.toArray(new String[0]),(d,j)->{
            if(!sameView(shown))return;
            if(j>=groups.length()+offset){confirm(255);return;}
            JSONArray group=j==0?new JSONArray(Arrays.asList(81,82,83,63)):j==1?new JSONArray(Arrays.asList(73,74,75,76,77,78,79,80)):j==2?new JSONArray(Arrays.asList(68,69,70,71,72)):has87&&j==3?new JSONArray(Arrays.asList(84,85,86)):picker.optJSONArray(j-offset);
            ArrayList<Integer> ids=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
            for(int i=0;i<group.length();i++){
                int id=group.optInt(i);if(fx(id)==null||(!has87&&id>=84))continue;ids.add(id);names.add(fxName(id));
            }
            new AlertDialog.Builder(this).setTitle(labels.get(j)).setItems(names.toArray(new String[0]),(a,k)->{if(sameView(shown))confirm(ids.get(k));}).show();
        }).show();
    }
    void confirm(int id){
        final PresetSync.Snapshot shown=presets.shown;
        if(id==type[selected])return;
        if(demo||type[selected]==255){set(23,0,id);return;}
        new AlertDialog.Builder(this).setTitle(id==255?"Убрать эффект?":"Заменить эффект?").setMessage(fxName(type[selected])+"  →  "+fxName(id)+"\nТекущие параметры блока сбросятся.").setNegativeButton("Отмена",null).setPositiveButton("Применить",(d,j)->{if(sameView(shown))set(23,0,id);}).show();
    }
}
