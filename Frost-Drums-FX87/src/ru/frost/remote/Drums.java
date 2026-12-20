package ru.frost.remote;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static ru.frost.remote.MainActivity.*;

/** One continuous transport shared by the full editor and the collapsed strip. */
final class Drums {
    private static final int MINT=0xff74e8b7,ROSE=0xffff8997,BASE=0xff101722;
    private static final String[] NAMES={"Бочка","Малый","Хэт","Откр. хэт","Том Н","Том В","Крэш","Райд"};
    private static final String[] LONG={"Бочка","Малый барабан","Закрытый хэт","Открытый хэт","Низкий том","Высокий том","Крэш","Райд"};
    private static final int[] HUE={ACC,0xffac9bff,AMBER,AMBER,MINT,MINT,0xffff9b9b,0xffff9b9b};
    private static final int SLOTS=24;
    private final MainActivity a;
    final LinearLayout mini;
    private final TextView miniTitle;
    private final SharedPreferences prefs;
    private final DrumEngine engine;
    private final DrumAudio audio;
    final DrumExport export;
    final LoopStudio loop;
    final FootControl foot;
    private final FretBoard fret;
    private final SongEditor songs;
    private final Random rng=new Random();
    private DrumBeat beat;
    private final ArrayDeque<DrumBeat> history=new ArrayDeque<>();
    private Dialog window;
    private AlertDialog dialog;
    private LinearLayout page;
    private ScrollView scroll;
    private TextView play,route,bpm,nowPlaying;
    private ImageButton undo;
    private final Lane[] lanes=new Lane[8];
    private final TextView[] pads=new TextView[24];
    private TextView[] chords=new TextView[0];
    private int activeRow,prevStep=-1,prevBar=-1;
    private boolean jamPage;
    private long lastTap;
    private final long[] intervals=new long[4];
    private int taps;
    private String prevRoute="";
    private final Runnable saveDraft=()->storeDraft();
    private final Runnable clock=new Runnable(){
        public void run(){
            if(!audio.playing())return;
            updatePosition();
            a.main.postDelayed(this,window==null?120:30);
        }
    };
    Drums(MainActivity activity){
        a=activity;
        prefs=a.getSharedPreferences("drums1",Context.MODE_PRIVATE);
        beat=DrumBeat.decode(prefs.getString("draft",null));
        if(beat==null){beat=new DrumBeat(DrumStyles.ALL[0],60);beat.acoustic=true;beat.human=21;}
        jamPage=beat.band();
        engine=new DrumEngine(beat);
        audio=new DrumAudio(a,engine,this::transport);
        export=new DrumExport(a);
        loop=new LoopStudio(a,audio);
        foot=new FootControl(a,()->{if(loop.visible())loop.togglePlayback();else togglePlay();},
            ()->{if(loop.visible())loop.stop();else stop();},()->{if(!loop.visible())tap();});
        fret=new FretBoard(a,audio,this::togglePlay);
        songs=new SongEditor(a,b->use(b,b.band()));
        mini=row();mini.setBackgroundColor(0xff173548);mini.setPadding(dp(12),dp(2),dp(6),dp(2));
        miniTitle=a.txt("",14,WHITE,true);a.folded(miniTitle);
        miniTitle.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,"drum",ACC,21),null,null,null);
        miniTitle.setCompoundDrawablePadding(dp(9));mini.addView(miniTitle,a.flex());
        mini.setOnClickListener(v->show());mini.setFocusable(true);
        mini.addView(a.icon("drumStop","Остановить ритм",ROSE,v->stop()));
        mini.setVisibility(View.GONE);
    }
    private int dp(int n){return a.dp(n);}
    private LinearLayout row(){return a.box(LinearLayout.HORIZONTAL);}
    private void gap(LinearLayout b,int n){a.gap(b,n);}
    private TextView button(String name,Runnable r){
        TextView t=a.button(name,false,v->r.run());t.setPadding(dp(7),dp(8),dp(7),dp(8));
        t.setTextSize(14);t.setMinHeight(dp(44));return t;
    }
    private void stretch(LinearLayout box,View child){box.addView(child,new LinearLayout.LayoutParams(0,-2,1));}
    private void colour(TextView t,boolean active,int color){
        t.setBackground(a.press(active?a.panel(color,11):a.frame(ROW,11,LINE),11));
        t.setTextColor(active?DARK:WHITE);t.setSelected(active);
    }
    private void text(LinearLayout box,String name,int size,int color){
        TextView t=a.txt(name,size,color,size>=15);t.setLineSpacing(dp(2),1);box.addView(t,a.fill());
    }
    private LinearLayout section(){
        LinearLayout box=a.box(1);box.setBackground(a.panel(PANEL,16));
        box.setPadding(dp(12),dp(10),dp(12),dp(10));page.addView(box,a.fill());gap(page,10);return box;
    }
    private void storeDraft(){prefs.edit().putString("draft",beat.encode()).apply();}
    private void remember(){
        if(history.size()>=40)history.removeFirst();
        history.addLast(new DrumBeat(beat));updateUndo();
    }
    private void updateUndo(){if(undo!=null){undo.setEnabled(!history.isEmpty());undo.setAlpha(history.isEmpty()?.32f:1f);}}
    private void change(){
        engine.publish(beat);
        a.main.removeCallbacks(saveDraft);a.main.postDelayed(saveDraft,300);
        miniTitle.setText(beat.name+"   ·   "+beat.bpm+" BPM");
    }
    private void rollback(){
        if(history.isEmpty())return;
        DrumBeat last=history.removeLast();
        boolean restart=last.acoustic!=beat.acoustic||last.meter!=beat.meter||!Arrays.equals(last.form,beat.form);
        beat=last;change();if(restart&&audio.playing()){audio.stop();audio.start();}buildPage();
    }
    private void use(DrumBeat b,boolean jam){
        remember();beat=b;jamPage=jam;change();taps=0;lastTap=0;
        if(audio.playing()){audio.stop();audio.start();}
        buildPage();if(scroll!=null)scroll.scrollTo(0,0);transport();
    }
    private void togglePlay(){
        if(audio.playing()){stop();return;}
        audio.start();
        if(!audio.playing())a.toast("Не удалось начать воспроизведение. Проверь аудиовыход.");
        transport();
    }
    void stop(){audio.stop();a.main.removeCallbacks(saveDraft);storeDraft();}
    void destroy(){
        loop.destroy();foot.close();fret.close();songs.close();stop();export.destroy();if(dialog!=null)dialog.dismiss();
        if(window!=null)window.dismiss();a.main.removeCallbacks(clock);
    }
    void quick(){
        if(!beat.band()){remember();beat.bass=beat.keys=true;change();}
        jamPage=true;show();
    }
    void drumPage(){jamPage=false;show();}
    void instant(){use(SongPlanner.surprise(beat.volume,rng),true);show();}
    void show(){
        if(window!=null||a.isFinishing())return;
        window=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        window.setOnKeyListener((d,k,e)->window!=null&&!(window.getCurrentFocus() instanceof EditText)&&foot.key(e));
        window.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w=window.getWindow();w.setBackgroundDrawable(new ColorDrawable(BG));
        w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
        LinearLayout root=a.box(1);root.setBackgroundColor(BG);
        LinearLayout header=row();header.setPadding(dp(4),dp(5),dp(5),dp(4));
        header.addView(a.icon("down","Свернуть и вернуться в Remote",ACC,v->window.dismiss()));
        TextView title=a.txt("Драм-машина",19,WHITE,true);a.folded(title);stretch(header,title);
        undo=a.icon("undoDrum","Отменить изменение",MUTED,v->rollback());header.addView(undo);
        header.addView(a.icon("disk","Сохранить пресет",ACC,v->savePreset()));
        root.addView(header,a.fill());
        scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
        page=a.box(1);page.setPadding(dp(12),dp(2),dp(12),dp(4));scroll.addView(page);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=row();bottom.setBackgroundColor(PANEL);
        bottom.setPadding(dp(14),dp(9),dp(12),dp(11));
        LinearLayout labels=a.box(1);nowPlaying=a.txt("",15,WHITE,true);route=a.txt("",12,MUTED,false);
        a.folded(nowPlaying);a.folded(route);labels.addView(nowPlaying,a.fill());gap(labels,4);labels.addView(route,a.fill());
        stretch(bottom,labels);gap(bottom,8);
        play=button("Старт",this::togglePlay);play.setMinHeight(dp(52));play.setTextSize(16);
        play.setPadding(dp(14),dp(10),dp(14),dp(10));play.setCompoundDrawablePadding(dp(8));
        bottom.addView(play,a.lp(dp(122),-2));root.addView(bottom,a.fill());
        window.setContentView(root);
        window.setOnDismissListener(d->{
            window=null;page=null;scroll=null;play=route=bpm=nowPlaying=null;undo=null;
            Arrays.fill(lanes,null);Arrays.fill(pads,null);chords=new TextView[0];
            storeDraft();transport();
        });
        buildPage();window.show();w.setLayout(-1,-1);transport();
    }
    private void transport(){
        boolean p=audio.playing();
        a.main.removeCallbacks(clock);
        miniTitle.setText(beat.name+"   ·   "+beat.bpm+" BPM");
        mini.setVisibility(p&&window==null?View.VISIBLE:View.GONE);
        mini.setKeepScreenOn(p&&window==null);
        if(window!=null){
            page.setKeepScreenOn(p);play.setText(p?"Стоп":"Старт");colour(play,true,p?ROSE:ACC);
            play.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,p?"drumStop":"play",DARK,20),null,null,null);
            prevStep=prevBar=-2;prevRoute="";updatePosition();
        }
        if(p)a.main.post(clock);
    }
    private void updatePosition(){
        int step=audio.step(),bar=audio.bar()%beat.bars();
        if(window==null)return;
        if(!audio.route().equals(prevRoute)){
            prevRoute=audio.route();route.setText(audio.playing()?prevRoute:"Медиавыход Android");
        }
        if(prevBar!=bar||prevStep/4!=step/4||prevStep<0||step<0){
            String prefix=beat.band()?Jam.chord(beat.chordAt(bar),beat.key)+"   ·   "+(bar+1)+"/"+beat.bars():DrumBeat.METERS[beat.meter]+"   ·   "+beat.bpm+" BPM";
            nowPlaying.setText(prefix+(step<0||beat.songMode()?"":"   •   "+(step/4+1)));
            if(beat.songMode())route.setText(DrumBeat.SECTIONS[beat.sectionAt(bar)]+"   ·   "+(step<0?SongPlanner.time(beat):prevRoute));
        }
        if(prevBar!=bar){
            for(int i=0;i<chords.length;i++)colour(chords[i],i==beat.chordIndex(bar)&&step>=0,MINT);
            prevBar=bar;
        }
        if(step!=prevStep){
            int old=prevStep;prevStep=step;
            if(old>=0)paintPad(old);if(step>=0)paintPad(step);
            for(Lane l:lanes)if(l!=null)l.invalidate();
        }
    }
    private void buildPage(){
        if(page==null)return;
        page.removeAllViews();updateUndo();
        Arrays.fill(lanes,null);Arrays.fill(pads,null);chords=new TextView[0];
        LinearLayout modes=row();page.addView(modes,a.fill());
        TextView drums=button("Барабаны",()->switchPage(false)),jam=button("Минусовка",()->switchPage(true));
        colour(drums,!jamPage,ACC);colour(jam,jamPage,MINT);
        stretch(modes,drums);gap(modes,5);stretch(modes,jam);gap(modes,5);
        TextView song=button("Песня",()->songs.show(beat));
        song.setTextColor(AMBER);stretch(modes,song);gap(page,8);
        if(jamPage){
            LinearLayout quick=row();page.addView(quick,a.fill());
            TextView random=button("Случайная песня",this::instant);
            random.setTextColor(MINT);stretch(quick,random);gap(quick,5);
            stretch(quick,button("Генератор",()->songs.generate(beat)));gap(page,8);
        }
        LinearLayout top=section(),line=row();
        text(top,(beat.songMode()?"ПЕСНЯ":jamPage?"МИНУСОВКА":beat.band()?"РИТМ С ГРУППОЙ":"БАРАБАНЫ")+"   ·   "+DrumBeat.METERS[beat.meter]+"   ·   "+beat.bars()+" такт.",11,MUTED);
        gap(top,6);
        TextView select=button(beat.name,this::presets);
        select.setTextSize(17);a.folded(select);select.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        select.setPadding(dp(12),dp(8),dp(10),dp(8));select.setTextColor(jamPage?MINT:ACC);
        select.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,"down",MUTED,18),null);
        select.setContentDescription("Выбрать пресет. "+beat.name);stretch(line,select);gap(line,6);
        line.addView(button("Мои",this::library));top.addView(line,a.fill());gap(top,8);
        LinearLayout tempo=row();
        tempo.addView(a.icon("minus","Медленнее",ACC,v->setBpm(beat.bpm-1)));
        bpm=button(beat.bpm+" BPM",this::exactTempo);bpm.setTextSize(17);bpm.setBackground(a.press(a.panel(BASE,9),9));
        bpm.setPadding(0,dp(6),0,dp(6));stretch(tempo,bpm);
        tempo.addView(a.icon("plus","Быстрее",ACC,v->setBpm(beat.bpm+1)));
        TextView tap=button("TAP",this::tap);tap.setContentDescription("Задать темп постукиванием");
        tempo.addView(tap,a.lp(dp(62),-2));top.addView(tempo,a.fill());
        slider(top,"Громкость",0,100,beat.volume,val->beat.volume=val);
        LinearLayout studio=row();page.addView(studio,a.fill());
        stretch(studio,button("Гриф",()->fret.show(beat)));gap(studio,5);
        TextView looper=button("Запись и лупер",()->loop.show(beat));looper.setTextColor(ROSE);
        studio.addView(looper,new LinearLayout.LayoutParams(0,-2,1.75f));gap(studio,5);
        stretch(studio,button("Педаль",foot::show));gap(page,10);
        if(jamPage)jamEditor();else drumEditor();
        LinearLayout feel=section();
        text(feel,"Ударные",16,WHITE);gap(feel,8);
        LinearLayout controls=row();feel.addView(controls,a.fill());
        TextView kit=button(beat.acoustic?"Акустика":"Синтез",()->{
            remember();beat.acoustic=!beat.acoustic;change();
            if(audio.playing()){audio.stop();audio.start();}buildPage();
        });
        kit.setTextColor(ACC);stretch(controls,kit);gap(controls,5);
        stretch(controls,button(beat.fill==0?"Без сбивок":"Сбивка / "+beat.fill,()->pick("Сбивки в конце такта",
            new String[]{"Выкл.","Каждые 4 такта","Каждые 8 тактов"},i->{remember();beat.fill=i*4;change();buildPage();})));
        gap(feel,5);slider(feel,"Живость",0,100,beat.human,v->beat.human=v);
        slider(feel,"Свинг",50,70,beat.swing,v->beat.swing=v);
        LinearLayout mix=section();text(mix,"Микшер",16,WHITE);gap(mix,4);
        slider(mix,"Барабаны",0,100,beat.drumLevel,v->beat.drumLevel=v);
        if(jamPage||beat.band()){
            slider(mix,"Бас",0,100,beat.bassLevel,v->beat.bassLevel=v);
            slider(mix,"Ритм-гитара",0,100,beat.guitarLevel,v->beat.guitarLevel=v);
            slider(mix,"Пианино",0,100,beat.keyLevel,v->beat.keyLevel=v);
            slider(mix,"Синтезатор",0,100,beat.synthLevel,v->beat.synthLevel=v);
        }
        LinearLayout files=row();page.addView(files,a.fill());
        stretch(files,button("Сохранить",this::savePreset));gap(files,6);
        stretch(files,button("Экспорт WAV",()->export.choose(beat)));gap(page,10);
        text(page,"Для игры через GP-5 выбери Frost Audio в Bluetooth телефона. Стрелка сверху свернёт плеер. При уходе из приложения звук остановится.",12,MUTED);
        gap(page,14);prevStep=prevBar=-2;updatePosition();
    }
    private void switchPage(boolean jam){
        if(jamPage==jam)return;
        jamPage=jam;
        if(jam&&!beat.band()){
            remember();beat.bass=beat.keys=true;change();
        }
        buildPage();scroll.scrollTo(0,0);
    }
    private interface Level{void set(int value);}
    private void slider(LinearLayout parent,String label,int min,int max,int value,Level changeValue){
        LinearLayout r=row();parent.addView(r,a.fill());
        r.addView(a.txt(label,13,MUTED,true),a.lp(dp(82),-2));
        TextView amount=a.txt(value+"%",13,WHITE,true);amount.setGravity(Gravity.END);
        SeekBar s=new SeekBar(a);s.setMax(max-min);s.setProgress(value-min);s.setMinimumHeight(dp(38));
        s.setContentDescription(label);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            boolean tracking;
            public void onStartTrackingTouch(SeekBar v){tracking=true;remember();}
            public void onStopTrackingTouch(SeekBar v){tracking=false;}
            public void onProgressChanged(SeekBar v,int x,boolean user){
                if(!user)return;
                if(!tracking)remember();changeValue.set(x+min);amount.setText((x+min)+"%");change();
            }
        });
        stretch(r,s);r.addView(amount,a.lp(dp(44),-2));
    }
    private void setBpm(int value){
        int n=Math.max(40,Math.min(240,value));if(n==beat.bpm)return;
        remember();beat.bpm=n;if(bpm!=null)bpm.setText(n+" BPM");change();prevBar=-2;updatePosition();
    }
    private void tap(){
        long t=MainActivity.now(),delta=t-lastTap;
        if(lastTap==0||delta>1600){lastTap=t;taps=0;a.toast("Нажми TAP ещё раз в темп");return;}
        if(delta<200)return;
        lastTap=t;
        intervals[taps++%4]=delta;
        long total=0;int count=Math.min(taps,4);
        for(int i=0;i<count;i++)total+=intervals[i];
        setBpm((int)Math.round(60000.0*count/total));
    }
    private EditText input(String value,int max,boolean number){
        EditText t=new EditText(a);
        t.setSingleLine(true);t.setTextColor(WHITE);t.setHintTextColor(MUTED);
        t.setInputType(number?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        t.setText(value);t.selectAll();return t;
    }
    private void exactTempo(){
        EditText e=input(""+beat.bpm,3,true);
        dialog=new AlertDialog.Builder(a).setTitle("Темп от 40 до 240 BPM").setView(e)
            .setNegativeButton("Отмена",null).setPositiveButton("Применить",(d,i)->{
                try{int n=Integer.parseInt(e.getText().toString());if(n>=40&&n<=240){setBpm(n);return;}}catch(NumberFormatException ignored){}
                a.toast("Введи число от 40 до 240.");
            }).show();
    }
    private void pick(String title,String[] names,Level action){
        dialog=new AlertDialog.Builder(a).setTitle(title).setItems(names,(d,i)->action.set(i))
            .setNegativeButton("Назад",null).show();
    }
    private void presets(){
        if(jamPage){
            String[] items=new String[Jam.ALL.length];
            for(int i=0;i<items.length;i++){
                Jam j=Jam.ALL[i];items[i]=j.name+"   ·   "+Jam.chord(j.chords[0],j.key)+"   ·   "+DrumStyles.ALL[j.style].bpm;
            }
            pick("Быстрая минусовка",items,i->use(Jam.ALL[i].create(beat.volume),true));
        }else chooseDrums(false);
    }
    private void chooseDrums(boolean keep){
        songs.chooseStyle(!keep,i->{
            if(!keep){
                DrumBeat b=new DrumBeat(DrumStyles.ALL[i%DrumStyles.ALL.length],beat.volume);
                b.acoustic=beat.acoustic;b.human=beat.human;
                if(i==DrumStyles.ALL.length){b.clear();b.bpm=beat.bpm;b.meter=beat.meter;}
                else{
                    b.groove=SongPlanner.groove(DrumStyles.ALL[i].genre);
                    for(Jam j:Jam.ALL)if(j.style==i){b.key=j.key;b.groove=j.groove;b.chords=j.chords.clone();
                        b.minor=j.chords[0]/12==1||j.chords[0]/12==3||j.groove==Jam.METAL;break;}
                }
                use(b,false);return;
            }
            remember();DrumStyles s=DrumStyles.ALL[i];
            System.arraycopy(s.normal,0,beat.hit,0,8);System.arraycopy(s.accent,0,beat.accent,0,8);
            beat.muted=0;beat.swing=s.swing;beat.meter=s.meter;change();
            if(audio.playing()){audio.stop();audio.start();}buildPage();
        });
    }
    private DrumBeat saved(int i){return DrumBeat.decode(prefs.getString("slot"+i,null));}
    private void library(){
        ArrayList<String> labels=new ArrayList<>();ArrayList<Integer> ids=new ArrayList<>();
        for(int i=0;i<SLOTS;i++){
            DrumBeat b=saved(i);if(b==null)continue;
            ids.add(i);labels.add(b.name+"  ·  "+b.bpm+" BPM"+(b.band()?"  ·  "+Jam.chord(b.chords[0],b.key):""));
        }
        if(ids.isEmpty()){a.toast("Нажми «Сохранить», чтобы добавить первый пресет.");return;}
        pick("Мои пресеты",labels.toArray(new String[0]),p->{
            int slot=ids.get(p);DrumBeat b=saved(slot);if(b==null)return;
            dialog=new AlertDialog.Builder(a).setTitle(b.name).setMessage(b.band()?Jam.progression(b):"Только барабаны")
                .setPositiveButton("Открыть",(d,i)->{b.volume=beat.volume;use(b,b.band());})
                .setNegativeButton("Назад",null).setNeutralButton("Удалить",(d,i)->{
                    dialog=new AlertDialog.Builder(a).setTitle("Удалить «"+b.name+"»?")
                        .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,y)->{
                            prefs.edit().remove("slot"+slot).apply();a.toast("Пресет удалён");
                        }).show();
                }).show();
        });
    }
    private void savePreset(){
        EditText name=input(beat.name,30,false);
        dialog=new AlertDialog.Builder(a).setTitle("Сохранить на телефоне").setView(name)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,k)->{
                String n=name.getText().toString().trim();
                if(n.isEmpty()){a.toast("Нужно название.");return;}
                int empty=-1;
                for(int i=0;i<SLOTS;i++){
                    DrumBeat old=saved(i);
                    if(old==null){if(empty<0)empty=i;continue;}
                    if(n.equalsIgnoreCase(old.name)){
                        int slot=i;
                        dialog=new AlertDialog.Builder(a).setTitle("Заменить «"+old.name+"»?")
                            .setNegativeButton("Отмена",null).setPositiveButton("Заменить",(x,y)->write(slot,n)).show();
                        return;
                    }
                }
                if(empty<0)a.toast("Все 24 места заняты. Освободи место в разделе «Мои».");
                else write(empty,n);
            }).show();
    }
    private void write(int i,String n){
        beat.name=n;change();prefs.edit().putString("slot"+i,beat.encode()).apply();
        a.toast("Сохранено в «Мои»");buildPage();
    }
    private void jamEditor(){
        LinearLayout panel=section(),roles=row();
        TextView bass=button("Бас",()->{remember();beat.bass=!beat.bass;change();buildPage();});
        TextView keys=button("Пианино",()->{remember();beat.keys=!beat.keys;change();buildPage();});
        colour(bass,beat.bass,MINT);colour(keys,beat.keys,MINT);
        stretch(roles,bass);gap(roles,6);stretch(roles,keys);
        panel.addView(roles,a.fill());gap(panel,10);
        LinearLayout other=row();
        TextView guitar=button("Ритм-гитара",()->{remember();beat.guitar=!beat.guitar;change();buildPage();});
        TextView synth=button("Синтезатор",()->{remember();beat.synth=!beat.synth;change();buildPage();});
        colour(guitar,beat.guitar,MINT);colour(synth,beat.synth,MINT);
        stretch(other,guitar);gap(other,6);stretch(other,synth);panel.addView(other,a.fill());gap(panel,8);
        LinearLayout tone=row();panel.addView(tone,a.fill());
        stretch(tone,button(beat.minor?"Минор":"Мажор",()->{remember();beat.minor=!beat.minor;change();buildPage();}));
        tone.addView(a.icon("minus","На полтона ниже",MINT,v->transpose(-1)));
        TextView key=button(Jam.NOTES[beat.key],()->pick("Тоника",Jam.NOTES,i->transpose(i-beat.key)));
        key.setTextSize(16);tone.addView(key,a.lp(dp(56),-2));
        tone.addView(a.icon("plus","На полтона выше",MINT,v->transpose(1)));
        gap(panel,8);
        chords=new TextView[beat.chords.length];LinearLayout line=null;
        for(int j=0;j<chords.length;j++){
            if(j%4==0){line=row();panel.addView(line,a.fill());if(j>0)line.setPadding(0,dp(5),0,0);}
            final int at=j;
            TextView c=button(Jam.chord(beat.chords[j],beat.key),()->editChord(at));
            c.setPadding(dp(1),dp(8),dp(1),dp(8));c.setTextSize(14);
            c.setContentDescription("Такт "+(j+1)+"   "+c.getText());chords[j]=c;
            if(j%4!=0)gap(line,5);stretch(line,c);
        }
        gap(panel,8);text(panel,"Каждый аккорд звучит один такт. Нажми на него, чтобы заменить.",12,MUTED);
        gap(panel,10);LinearLayout tools=row();panel.addView(tools,a.fill());
        stretch(tools,button(beat.chords.length+" такт.",()->pick("Длина круга",new String[]{"4 такта","8 тактов","12 тактов"},i->{
            int n=(i+1)*4;if(n==beat.chords.length)return;
            remember();int[] c=new int[n];for(int j=0;j<n;j++)c[j]=beat.chords[j%beat.chords.length];
            beat.chords=c;change();buildPage();
        })));
        gap(tools,6);stretch(tools,button("Сменить ритм",()->chooseDrums(true)));
        gap(panel,8);panel.addView(button("Сгенерировать аккорды",()->{
            remember();SongPlanner.progression(beat,rng);change();buildPage();
        }),a.fill());
    }
    private void transpose(int delta){
        if(delta==0)return;
        remember();beat.key=(beat.key+delta+12)%12;change();buildPage();
    }
    private void editChord(int at){
        String[] titles={"Мажор","Минор","Доминантсептаккорд","Малый минорный","Квинта","Большой мажорный"};
        pick("Такт "+(at+1)+"  ·  Основная нота",Jam.NOTES,n->{
            String[] labels=new String[titles.length];
            for(int i=0;i<labels.length;i++)labels[i]=Jam.NOTES[n]+Jam.QUALITY[i]+"   ·   "+titles[i];
            pick("Аккорд",labels,i->{remember();beat.chords[at]=(n-beat.key+12)%12+12*i;change();buildPage();});
        });
    }
    private void drumEditor(){
        LinearLayout box=section();
        LinearLayout met=row();
        stretch(met,button("Размер   "+DrumBeat.METERS[beat.meter],()->pick("Размер такта",DrumBeat.METERS,i->{
            if(beat.meter==i)return;
            remember();beat.meter=i;int mask=(1<<beat.steps())-1;
            for(int j=0;j<8;j++){beat.hit[j]&=mask;beat.accent[j]&=mask;}
            change();if(audio.playing()){audio.stop();audio.start();}buildPage();
        })));
        gap(met,6);stretch(met,button("120 ритмов",()->chooseDrums(true)));box.addView(met,a.fill());gap(box,8);
        if(beat.band()){
            TextView solo=button("Оставить только барабаны",()->{remember();beat.bass=beat.keys=beat.guitar=beat.synth=false;change();buildPage();});
            solo.setTextColor(MINT);box.addView(solo,a.fill());gap(box,8);
        }
        LinearLayout top=row();
        TextView select=button(LONG[activeRow],()->pick("Инструмент",LONG,i->{activeRow=i;buildPage();}));
        select.setTextColor(HUE[activeRow]);select.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,"down",MUTED,16),null);
        stretch(top,select);
        top.addView(a.icon("trash","Очистить дорожку",MUTED,v->{remember();beat.hit[activeRow]=beat.accent[activeRow]=0;change();buildPage();}));
        box.addView(top,a.fill());gap(box,8);
        int columns=beat.steps()==12?6:beat.steps()==14?7:8;
        for(int r=0;r<beat.steps()/columns;r++){
            LinearLayout line=row();
            for(int i=0;i<columns;i++){
                int c=r*columns+i;
                TextView pad=button(""+(c+1),()->editPad(c,false));
                pad.setTextSize(13);pad.setPadding(0,dp(10),0,dp(10));pad.setMinHeight(dp(42));
                pad.setOnLongClickListener(v->{editPad(c,true);return true;});
                pads[c]=pad;paintPad(c);
                if(i!=0)gap(line,i==columns/2?7:3);stretch(line,pad);
            }
            box.addView(line,a.fill());gap(box,6);
        }
        text(box,"Нажатие ставит или убирает удар. Удержание меняет акцент. Выбери дорожку ниже.",12,MUTED);
        gap(box,8);
        for(int i=0;i<8;i++){
            int id=i;boolean muted=(beat.muted&(1<<i))!=0;
            LinearLayout line=row();
            if(i==activeRow)line.setBackground(a.panel(0xff223347,9));
            ImageButton toggle=a.icon(muted?"quiet":"sound",(muted?"Включить ":"Приглушить ")+LONG[i],
                muted?ROSE:HUE[i],v->{remember();beat.muted^=1<<id;change();buildPage();});
            line.addView(toggle);
            LinearLayout selectRow=row();selectRow.setFocusable(true);
            selectRow.setContentDescription("Редактировать. "+LONG[i]+(muted?". Звук выключен":""));
            selectRow.setOnClickListener(v->{activeRow=id;buildPage();scroll.post(()->{
                if(scroll!=null&&page.getChildCount()>2)scroll.smoothScrollTo(0,page.getChildAt(2).getTop());
            });});
            selectRow.setBackground(a.press(a.panel(Color.TRANSPARENT,8),8));
            TextView label=a.txt(NAMES[i],12,i==activeRow?WHITE:MUTED,true);
            label.setGravity(Gravity.CENTER_VERTICAL);selectRow.addView(label,a.lp(dp(68),dp(44)));
            lanes[i]=new Lane(i);selectRow.addView(lanes[i],new LinearLayout.LayoutParams(0,dp(34),1));
            selectRow.setAlpha(muted?.5f:1);stretch(line,selectRow);box.addView(line,a.fill());
        }
        gap(box,8);box.addView(button("Сменить рисунок барабанов",()->chooseDrums(true)),a.fill());
    }
    private void editPad(int c,boolean accent){
        remember();beat.toggle(activeRow,c,accent);change();paintPad(c);
        for(Lane l:lanes)if(l!=null)l.invalidate();
    }
    private void paintPad(int i){
        TextView t=pads[i];if(t==null)return;
        boolean hit=(beat.hit[activeRow]&(1<<i))!=0,accent=(beat.accent[activeRow]&(1<<i))!=0;
        int tint=HUE[activeRow];
        int background=accent?tint:hit?blend(tint):((i&4)==0?0xff263649:0xff202b39);
        android.graphics.drawable.GradientDrawable shape=a.panel(background,8);
        if(prevStep==i)shape.setStroke(dp(2),WHITE);
        else if(hit&&!accent)shape.setStroke(dp(1),tint);
        t.setBackground(a.press(shape,8));t.setTextColor(accent?DARK:hit?WHITE:MUTED);
        t.setContentDescription("Шаг "+(i+1)+(accent?". Акцент":hit?". Удар":". Пауза"));
        t.setSelected(hit);
    }
    private static int blend(int c){
        return Color.rgb((Color.red(c)+24)/2,(Color.green(c)+36)/2,(Color.blue(c)+49)/2);
    }
    private final class Lane extends View{
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int track;
        Lane(int i){super(a);track=i;}
        @Override protected void onDraw(Canvas c){
            float w=(getWidth()-dp(4))/(float)beat.steps(),h=getHeight();
            if(w<1)return;
            for(int j=0;j<beat.steps();j++){
                int bit=1<<j;
                boolean accent=(beat.accent[track]&bit)!=0,hit=(beat.hit[track]&bit)!=0;
                float height=h*(accent?.67f:hit?.45f:.20f);
                float left=j*w+(j%4==0?dp(2):dp(1));
                ink.setColor(j==prevStep?WHITE:hit?HUE[track]:(j/4)%2==0?0xff42536a:0xff364454);
                c.drawRoundRect(left,(h-height)*.5f,(j+1)*w-1,(h+height)*.5f,dp(2),dp(2),ink);
            }
        }
    }
}
