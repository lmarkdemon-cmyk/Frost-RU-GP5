package ru.frost.remote;

import android.app.AlertDialog;
import android.content.*;
import android.content.res.ColorStateList;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.R8.*;
import static ru.frost.remote.Wire.u;

final class Deck extends Studio {
    final Entry[] list=new Entry[60];
    final int[] order=new int[9];
    int ctl,active;
    long lastTap;
    boolean saveOnOpen;
    final SharedPreferences scenes;
    Deck(MainActivity a){super(a);scenes=a.getSharedPreferences("scenes8",Context.MODE_PRIVATE);}
    String current(){return a.demo?"Демо · без связи с педалью":a.presets.label()+(state.changed?"   •   есть правки":"");}
    void chain(){
        start("Цепочка и CTL",()->{
            System.arraycopy(a.order,0,order,0,9);ctl=a.demo?a.demoCtl:state.ctl;
            for(int i=0;i<9;i++)if(a.enabled[i])active|=1<<i;
            chainForm();
        });
    }
    String block(int pos){int s=order[pos];return num(pos+1)+"  "+(a.fx(a.type[s])==null?"—":a.fx(a.type[s]).optString("short"));}
    void move(int from,int to){
        if(from<0||from>8||to<0||to>8||from==to)return;
        int slot=order[from],y=scroll.getScrollY(),dir=to>from?1:-1;
        for(int i=from;i!=to;i+=dir)order[i]=order[i+dir];order[to]=slot;
        chainForm();scroll.post(()->scroll.scrollTo(0,y));
    }
    void chainForm(){
        page();say(current(),state.changed?AMBER:ACC);
        tip("Перетащи блок за имя или используй стрелки. Назначения CTL останутся с эффектами.");
        for(int j=0;j<9;j++){
            final int pos=j,s=order[j],bit=1<<s;
            LinearLayout row=a.box(0);row.setBackground(a.panel(PANEL,12));row.setPadding(a.dp(8),0,0,0);
            boolean empty=a.type[s]==255;
            TextView label=a.txt(block(j),13,empty?MUTED:WHITE,true);
            label.setMinHeight(a.dp(48));label.setGravity(Gravity.CENTER_VERTICAL);
            label.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,"drag",empty?MUTED:a.color(a.type[s]),16),null,null,null);
            label.setCompoundDrawablePadding(a.dp(5));
            label.setOnLongClickListener(v->{
                if(pending)return false;
                ClipData clip=ClipData.newPlainText("position",Integer.toString(pos));
                if(Build.VERSION.SDK_INT>=24)return v.startDragAndDrop(clip,new View.DragShadowBuilder(v),pos,0);
                return v.startDrag(clip,new View.DragShadowBuilder(v),pos,0);
            });
            row.setOnDragListener((v,event)->{
                if(!(event.getLocalState() instanceof Integer)||pending)return false;
                switch(event.getAction()){
                    case DragEvent.ACTION_DRAG_ENTERED:v.setBackground(a.panel(ROW,12));break;
                    case DragEvent.ACTION_DRAG_EXITED:case DragEvent.ACTION_DRAG_ENDED:v.setBackground(a.panel(PANEL,12));break;
                    case DragEvent.ACTION_DROP:
                        int from=(Integer)event.getLocalState();a.main.post(()->{if(a.extra==this&&!pending)move(from,pos);});break;
                }return true;
            });
            row.addView(label,a.flex());
            CheckBox check=checkBox("CTL",12);
            check.setContentDescription("CTL "+block(j));check.setChecked((ctl&bit)!=0);
            check.setEnabled(!empty);if(empty)check.setAlpha(.38f);
            check.setOnCheckedChangeListener((v,on)->{if(a.type[s]!=255)ctl=on?ctl|bit:ctl&~bit;});
            row.addView(check);
            moveButton(row,pos,-1);moveButton(row,pos,1);
            content.addView(row,a.fill());a.gap(content,5);
        }
        a.gap(content,5);
        if(!a.demo&&a.presets.fx134()){
            tip("Нажми футсвитч на экране «Пресет». Для запуска ARP HOLD, FART или SAMPLE назначь на CTL только этот блок. При нескольких назначениях CTL переключает блоки.");
            if(state.id<60&&!state.changed){
                item("Chocolate Plus · CTL A–D",()->{
                    if(ctl!=state.ctl||!Arrays.equals(order,a.order)){
                        a.toast("Сначала примени и сохрани изменения порядка и CTL.");return;
                    }
                    close();new Vault(a).chocolateCtl();
                });
            }else tip("Сохрани пресет на GP‑5, чтобы настроить CTL A–D в его меню.");
        }else tip("CTL переключает каждый отмеченный блок. С R9 нажми футсвитч на экране «Пресет». На R8 выбери «Группа CTL» в настройках. Сохрани назначения в пресете.");
        action("Применить порядок и CTL",true,()->applyChain(false));
        action(!a.demo&&a.presets.fx134()?"Применить и переключить блоки":"Применить и переключить CTL",false,()->applyChain(true));
    }
    void moveButton(LinearLayout row,int pos,int delta){
        int next=pos+delta;
        TextView b=iconButton(delta<0?"up":"down",block(pos)+(delta<0?" выше":" ниже"),v->{
            if(!pending)move(pos,next);
        });
        if(next<0||next>=order.length){b.setEnabled(false);b.setAlpha(.28f);}
        row.addView(b,a.lp(a.dp(44),a.dp(44)));
    }
    CheckBox checkBox(String title,int size){
        CheckBox check=new CheckBox(a);check.setText(title);check.setTextSize(size);
        check.setMinHeight(a.dp(46));check.setPadding(a.dp(3),0,a.dp(6),0);
        check.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{ACC,MUTED}));
        check.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{ACC,MUTED}));
        return check;
    }
    void applyChain(boolean fire){
        if(fire&&ctl==0){a.toast("Отметь хотя бы один эффект.");return;}
        if(a.demo){
            System.arraycopy(order,0,a.order,0,9);a.demoCtl=ctl;
            if(fire)for(int i=0;i<9;i++)if((ctl&(1<<i))!=0)a.enabled[i]=!a.enabled[i];
            close();a.render(false);return;
        }
        if(!Arrays.equals(a.order,order)){
            request(v->later(250,()->checkRoute(9,fire)),state.op(2,order));
        }else applyCtl(fire);
    }
    void checkRoute(int attempts,boolean fire){
        request(v->{
            require(v.length==37);
            if(v[34]==0&&attempts>0){later(150,()->checkRoute(attempts-1,fire));return;}
            for(int i=0;i<9;i++)if(u(v[3+i])!=a.type[i]||u(v[12+i])!=order[i]){
                done("Порядок не подтверждён. Перечитай цепочку.");return;
            }
            int id=state.id,revision=word(v,30),oldCtl=state.ctl;
            status(false,()->{
                if(state.id!=id||state.rev!=revision||oldCtl!=state.ctl){stale();return;}
                applyCtl(fire);
            });
        },126,24);
    }
    void applyCtl(boolean fire){
        Runnable next=()->{if(fire)change(state.op(9));else done("Цепочка и CTL применены. Сохрани пресет.");};
        if(ctl==state.ctl)next.run();
        else request(v->next.run(),state.op(1,state.ctl,state.ctl>>8,ctl,ctl>>8));
    }
    void quickSave(){
        if(a.demo){a.toast("В деморежиме запись на GP-5 недоступна.");return;}
        if(a.busy||a.extra!=null||a.link==null)return;
        saveOnOpen=true;
        presets();
    }
    void presets(){
        if(a.demo){open("Пресеты");for(int i=0;i<60;i++)list[i]=new Entry(i,new byte[21],0);
            say("Демо · память педали не читается",AMBER);presetPage();return;}
        start("Пресеты",()->readNames(0));
    }
    void readNames(int off){
        say("Читаю пресеты   ·   "+off+" / 60",MUTED);
        request(r->{
            require(r.length==89&&u(r[3])==off&&r[4]==4);
            for(int i=0;i<4;i++)list[off+i]=new Entry(off+i,r,5+i*21);
            if(off+4<60)readNames(off+4);
            else{
                say(current(),state.changed?AMBER:ACC);presetPage();
                if(saveOnOpen){saveOnOpen=false;saveCurrent();}
            }
        },126,56,off);
    }
    void saveCurrent(){
        if(a.demo||pending||a.extra!=this)return;
        if(state.id<60)save(list[state.id],false);else selectDest(null);
    }
    void presetPage(){presetPage(0);}
    void presetPage(int mode){
        page();
        int used=0;
        for(Entry e:list)if(e.used)used++;
        tabs(new String[]{"Все  "+list.length,"Занято  "+used,"Пусто  "+(list.length-used)},mode,this::presetPage);
        for(Entry e:list){
            if((mode==1&&!e.used)||(mode==2&&e.used))continue;
            boolean pick=state!=null&&state.id==e.id;
            TextView btn=listButton(e.title(),pick,pick?"check":e.used?"right":"plus",()->{if(!a.demo)options(e);});
            if(a.demo){btn.setEnabled(false);btn.setCompoundDrawables(null,null,null,null);}
            btn.setSelected(pick);
            if(!e.used&&!pick)btn.setTextColor(MUTED);
            content.addView(btn,a.fill());a.gap(content,6);
        }
        if(content.getChildCount()==0)tip(mode==1?"Сохранённых пресетов нет.":"Нет свободных ячеек.");
        if(!a.demo){
            action("Сохранить текущий пресет",true,this::saveCurrent);
            action("Сохранить как…",false,()->selectDest(null));
        }
    }
    void options(Entry e){
        if(!e.used){save(e,true);return;}
        String[] options={"Загрузить","Сохранить текущий звук сюда","Переименовать","Копировать сохранённый пресет…"};
        if(!a.demo&&a.presets.fx134()){
            options=Arrays.copyOf(options,5);options[4]="Chocolate Plus · CTL A–D";
        }
        menu(e.title(),options,op->{
            if(op==0){
                Runnable load=()->request(v->later(300,()->loaded(e.id,12)),e.add(state.op(7)));
                if(state.changed)confirm("Загрузить "+e.title()+"?","Несохранённые изменения текущего звука будут потеряны.","Загрузить",load);
                else load.run();
            }else if(op==1)save(e,true);
            else if(op==2)copy(e,e);
            else if(op==3)selectDest(e);
            else if(op==4){close();new Vault(a).chocolateCtl(e.id);}
        });
    }
    void loaded(int id,int attempts){
        status(false,()->{
            if(!state.ready&&attempts>0){later(220,()->loaded(id,attempts-1));return;}
            if(!state.ready||state.id!=id){done("Педаль не подтвердила загрузку. Проверь пресет и лимит DSP.");return;}
            done("Загружен "+list[id].title());
        });
    }
    void selectDest(Entry source){
        String[] names=new String[60];for(int i=0;i<60;i++)names[i]=list[i].title();
        menu("Ячейка назначения",names,j->{if(source==null)save(list[j],true);else copy(source,list[j]);});
    }
    void save(Entry e,boolean rename){
        Label proceed=label->confirm("Сохранить в "+num(e.id+1)+"?",(e.used?"Будет заменён "+e.title()+". ":"")+"Запишутся звук, порядок, кабинеты и CTL.","Сохранить",()->{
            int[] q=e.add(state.op(8));
            request(v->later(300,()->pollSave(e.id,18)),label.isEmpty()?q:join(q,name(label)));
        });
        if(rename)label("Имя пресета",e.used?e.name:"PRESET "+num(e.id+1),proceed);
        else proceed.accept("");
    }
    void pollSave(int id,int attempts){
        request(v->{
            require(v.length==8);
            if(v[3]!=0&&attempts>0){later(180,()->pollSave(id,attempts-1));return;}
            if(v[3]!=0||v[4]!=0||u(v[5])!=id){error("Запись не подтверждена. Код "+u(v[6]));return;}
            done("Пресет "+num(id+1)+" сохранён.");
        },126,32);
    }
    void copy(Entry src,Entry dst){
        label("Имя в ячейке "+num(dst.id+1),src.name,text->{
            Runnable run=()->request(v->done("Сохранено · "+text),
                join(dst.add(src.add(new int[]{126,57})),name(text)));
            if(src!=dst&&dst.used)confirm("Заменить "+dst.title()+"?","Копируется сохранённая версия "+src.title()+".","Заменить",run);
            else run.run();
        });
    }
    void play(){
        start("Сцены и управление",()->{
            if(a.demo)state.ctl=a.demoCtl;
            for(int i=0;i<9;i++)if(a.enabled[a.order[i]])active|=1<<i;
            playPage();
        });
    }
    void playPage(){
        page();say(current(),state.changed?AMBER:ACC);
        pairButtons(state.bypass?"Вернуть звук":"Общий байпас",()->{
            if(a.demo){state.bypass=!state.bypass;playPage();return;}
            request(r->status(true,this::playPage),state.op(5,state.bypass?0:1));
        },!a.demo&&a.presets.fx134()?"Байпас блоков CTL":"Переключить CTL",()->{
            if(state.ctl==0){a.toast("Отметь эффекты на экране «Цепочка и CTL».");return;}
            if(a.demo){
                for(int i=0;i<9;i++)if((state.ctl&(1<<i))!=0)a.enabled[i]=!a.enabled[i];
                close();a.render(false);return;
            }
            change(state.op(9));
        });
        if(!a.demo&&a.presets.fx134())for(int i=0;i<9;i++){
            if((state.ctl&(1<<i))!=0&&LabFx.isLab(a.type[i])){
                tip("Кнопка выше меняет состояние блоков. Для запуска эффекта нажми назначенную кнопку на GP‑5 или Chocolate Plus.");
                break;
            }
        }
        TextView tap=a.button("TAP TEMPO   ·   нажми дважды",true,null);
        tap.setOnClickListener(v->{
            long now=SystemClock.elapsedRealtime(),dt=lastTap==0?0:now-lastTap;lastTap=now;
            if(dt<200||dt>2000){tap.setText("TAP   ·   ещё раз");return;}
            tap.setText(Math.round(60000.0/dt)+" BPM   ·   "+dt+" мс");lastTap=0;
            if(!a.demo)request(r->later(250,()->done("Темп отправлен в блоки с поддержкой TAP.")),state.op(6,(int)dt,(int)(dt>>8)));
        });
        content.addView(tap,a.fill());
        section("СЦЕНЫ");
        String key=(a.fx131()?"fx131.":"")+(a.demo?"demo.":"preset.")+state.id+".";
        String signature=Arrays.toString(a.type)+Arrays.toString(a.order);
        for(int row=0;row<2;row++){
            LinearLayout pair=a.box(0);
            for(int column=0;column<2;column++){
                int index=2*row+column;
                if(column!=0)a.gap(pair,8);
                pair.addView(scenePad(index,key,signature),a.flex());
            }
            content.addView(pair,a.fill());a.gap(content,8);
        }
        section("БЛОКИ СЦЕНЫ");
        tip("Отметь блоки для одновременного включения. Сохрани сцену на телефоне или сразу примени выбор.");
        LinearLayout row=null;int shown=0;
        for(int j=0;j<9;j++){
            int bit=1<<j,s=a.order[j];order[j]=s;
            if(a.type[s]==255)continue;
            if(shown++%2==0){
                row=a.box(0);content.addView(row,a.fill());a.gap(content,5);
            }else a.gap(row,7);
            CheckBox c=checkBox(block(j),13);
            surface(c,PANEL,10,false);
            c.setChecked((active&bit)!=0);c.setOnCheckedChangeListener((x,on)->active=on?active|bit:active&~bit);
            row.addView(c,a.flex());
        }
        if(shown==0)tip("В цепочке пока нет эффектов.");
        a.gap(content,7);item("Журнал MIDI",()->log(0));
        action("Применить отмеченные блоки",true,()->applyScene(active));
        action("Запомнить сцену…",false,()->{
            String[] names=new String[4];
            for(int i=0;i<4;i++)names[i]=sceneLetter(i)+(scenes.getInt(key+i,-1)<0?"   ·   свободно":"   ·   заменить");
            menu("Куда сохранить сцену?",names,i->memorize(i,key,signature,false));
        });
    }
    String sceneLetter(int index){return Character.toString("ABCD".charAt(index));}
    void memorize(int index,String key,String signature,boolean tappedPad){
        String id=key+index,letter=sceneLetter(index);
        boolean used=scenes.getInt(id,-1)>=0;
        Runnable save=()->{
            scenes.edit().putInt(id,active).putString(id+".chain",signature).apply();
            playPage();a.toast("Сцена "+letter+" сохранена на телефоне.");
        };
        if(used||tappedPad)confirm((used?"Обновить":"Запомнить")+" сцену "+letter+"?",
            used?"Сцена на телефоне будет заменена выбранным набором блоков.":"Сохранятся отмеченные блоки для этого пресета на телефоне.",
            used?"Обновить":"Запомнить",save);
        else save.run();
    }
    LinearLayout scenePad(int index,String key,String signature){
        String id=key+index,letter=sceneLetter(index);int mask=scenes.getInt(id,-1);
        boolean empty=mask<0,ready=!empty&&signature.equals(scenes.getString(id+".chain",""));
        int tint=empty?MUTED:ready?ACC:AMBER;
        LinearLayout pad=a.box(1),top=a.box(0),leds=a.box(0);
        surface(pad,ready?ROW:PANEL,13,false);
        pad.setFocusable(true);pad.setPadding(a.dp(12),a.dp(10),a.dp(12),a.dp(12));
        top.addView(a.txt(letter,22,tint,true));a.gap(top,6);
        TextView stateText=a.txt(empty?"Пусто":ready?"Запустить":"Другая цепь",12,tint,false);
        stateText.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        stateText.setCompoundDrawablePadding(a.dp(4));
        stateText.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,empty?"plus":ready?"play":"sync",tint,15),null);
        top.addView(stateText,a.flex());pad.addView(top,a.fill());a.gap(pad,8);
        for(int j=0;j<9;j++){
            int type=a.type[a.order[j]];
            int color=ready&&type!=255&&(mask&(1<<j))!=0?a.color(type):ready?BG:ROW;
            View led=new View(a);led.setBackground(a.panel(color,1));
            if(j>0)a.gap(leds,2);
            leds.addView(led,new LinearLayout.LayoutParams(0,a.dp(4),1));
        }
        pad.addView(leds,a.fill());
        pad.setContentDescription(empty?"Запомнить сцену "+letter:ready?"Запустить сцену "+letter:"Сцена "+letter+" для другой цепочки");
        pad.setOnClickListener(v->{
            if(pending||a.extra!=this)return;
            if(empty){memorize(index,key,signature,true);return;}
            if(!signature.equals(scenes.getString(id+".chain",""))){
                a.toast("Состав цепочки изменился. Пересохрани сцену.");return;
            }
            applyScene(mask);
        });
        return pad;
    }
    void applyScene(int mask){
        if(a.demo){for(int i=0;i<9;i++)a.enabled[a.order[i]]=(mask&(1<<i))!=0;close();a.render(false);return;}
        change(state.op(3,mask,mask>>8));
    }
    void log(int first){
        request(b->{
            require(b.length>=23&&b.length==23+8*u(b[13]));
            int kept=u(b[11]);
            if(first==0&&kept>8){log(kept-8);return;}
            StringBuilder s=new StringBuilder("Всего событий   ").append(word(b,3)&0xffffffffL).append("\n");
            for(int k=23;k<b.length;k+=8){
                int status=u(b[k+5]);
                int time=word(b,k);
                s.append("\n").append(time&0x7fffffff).append(" мс").append(time<0?"   ·   GP-5":"");
                if(status<240)s.append("   ·   канал ").append((status&15)+1);
                s.append("\n");
                s.append((status&240)==192?"PC ":(status&240)==176?"CC ":"MIDI ").append(u(b[k+6]));
                if((status&240)!=192)s.append("   ·   ").append(u(b[k+7]));
            }
            prompt=new AlertDialog.Builder(a).setTitle("Последние события").setMessage(s)
                .setPositiveButton("Обновить",(d,j)->log(0)).setNegativeButton("Закрыть",null).show();
        },126,34,first);
    }
    void a4(){
        open("Эталон A4");
        status(false,()->{
            int hz=a.reference;
            say("На GP-5   "+state.ref+" Гц      ·      На телефоне   "+hz+" Гц",ACC);
            item("Взять с GP-5",()->{
                a.reference=state.ref;a.changeRef(0);close();a.later(10);
            });
            item("Сохранить "+hz+" Гц на GP-5",()->request(v->status(false,()->{
                if(state.ref!=hz){error("Педаль вернула другое значение.");return;}
                a.changeRef(0);a.toast("A4 сохранён на GP-5");close();a.later(10);
            }),state.op(10,hz-425)));
        });
    }
}
