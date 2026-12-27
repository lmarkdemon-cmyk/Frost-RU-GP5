package ru.frost.remote;

import android.view.*;
import android.widget.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.R8.*;
import static ru.frost.remote.Wire.u;

/** A–D are read from a saved preset, never inferred from the live chain. */
final class CpEditor extends Studio {
    private CpGroups groups;
    private Block source;
    private int epoch;
    private boolean committing;
    private TextView save;
    CpEditor(MainActivity a){super(a);}

    void show(int id){
        if(a.demo||storage!=V4_FX134){a.toast("Для CTL A–D подключи GP-5 с R21 или R21.1.");return;}
        start("Chocolate Plus  ·  CTL A–D",()->{
            int selected=id<0?state.id:id;
            if(selected<60)readSaved(selected);
            else error("Выбери сохранённый пресет.");
        });
    }
    private void pick(){
        String[] names=new String[60];
        for(int i=0;i<60;i++)names[i]="Пресет  "+num(i+1)+(state!=null&&state.id==i?"   ·   текущий":"");
        menu("Показать без переключения звука",names,id->{
            groups=null;
            status(true,()->readSaved(id));
        });
    }
    private void readSaved(int id){
        page();say("Читаю пресет "+num(id+1)+"…",MUTED);
        awake(true);
        // An absent global record means firmware defaults. Its optional CP
        // extension and its independent CRC fit in the first 64-byte page.
        Block global=new Block(storage.global,storage);
        request(r->{
            global.accept(r);
            readBlock(id/9,b->{
                int p=id%9*436;
                if(!b.exists||zero(b.data,p,p+436)){error("Ячейка "+num(id+1)+" пуста.");return;}
                source=b;
                CpGroups loaded=new CpGroups(b,id,global);
                int prior=state.epoch;
                status(true,()->{
                    if(prior!=state.epoch){error("За время чтения память изменилась. Выбери пресет ещё раз.");return;}
                    epoch=state.epoch;groups=loaded;
                    awake(false);formGroups();
                });
            });
        },global.ask());
    }
    private void awake(boolean on){
        if(on)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private boolean dirtyTarget(){return state.changed&&state.id==groups.id;}
    private void discard(Runnable next){
        if(groups!=null&&groups.changed())
            confirm("Выйти без записи?","Новые назначения A–D на телефоне будут потеряны.","Выйти",next);
        else next.run();
    }
    @Override void closePage(){discard(this::finishPage);}
    @Override void error(String message){
        awake(false);groups=null;page();
        super.error(message);
        if(committing)tip("Подтверждения записи нет. Перечитай пресет перед повторным изменением.");
        committing=false;
        action("Выбрать пресет",false,this::pick);
    }
    private void refresh(){
        boolean edited=groups.changed();
        say(groups.title+(edited?"   •   есть правки":""),edited?AMBER:ACC);
        save.setText(groups.local?"Записать CTL A–D":"Вернуть общие назначения");
        save.setEnabled(edited);save.setAlpha(edited?1f:.5f);
    }
    private void cell(TextView t,int key,int slot,String name){
        boolean assigned=(groups.masks[key]&(1<<slot))!=0;
        t.setSelected(assigned);
        t.setTextColor(assigned?DARK:WHITE);
        t.setBackground(a.press(a.panel(assigned?ACC:ROW,10),10));
        t.setContentDescription("CTL "+t.getText()+", "+name+(assigned?", назначено":", свободно"));
    }
    private void formGroups(){
        page();
        boolean blocked=dirtyTarget();
        say(groups.title,ACC);
        if(blocked)tip("Показана сохранённая версия. На педали есть несохранённые правки. Сохрани их или загрузи пресет заново, затем открой назначения.");
        else tip("Нажимай буквы напротив блоков. Голубая кнопка означает назначение. Одну кнопку можно связать с несколькими эффектами.");
        section("СОХРАНЁННАЯ ЦЕПОЧКА");
        for(int pos=0;pos<9;pos++){
            final int slot=groups.order[pos],type=groups.type[slot];
            if(type==255)continue;
            String name=num(pos+1)+"  "+(a.fx(type)==null?"FX "+type:a.fx(type).optString("short","FX "+type));
            LinearLayout row=a.box(0);
            TextView title=a.txt(name,13,WHITE,true);
            title.setMinHeight(a.dp(46));title.setGravity(Gravity.CENTER_VERTICAL);
            title.setContentDescription(num(pos+1)+" "+a.fxName(type));
            row.addView(title,a.flex());
            for(int k=0;k<4;k++){
                final int key=k;
                TextView t=a.button(String.valueOf((char)('A'+key)),false,null);
                t.setPadding(0,0,0,0);
                cell(t,key,slot,name);t.setEnabled(!blocked);
                t.setOnClickListener(v->{
                    if(pending||blocked||groups==null)return;
                    groups.toggle(key,slot);cell(t,key,slot,name);refresh();
                });
                a.gap(row,4);row.addView(t,a.lp(a.dp(44),a.dp(46)));
            }
            content.addView(row,a.fill());a.gap(content,5);
        }
        if(groups.occupied==0)tip("Пресет без эффектов.");
        if(!groups.wasLocal)tip("Сейчас пресет использует общие позиции A–D. Первая запись закрепит назначения за блоками этого пресета.");
        if(!groups.usb)tip("Для работы контроллера включи на GP-5 пункт ПЕДАЛЬ → CHOCOLATE → USB MIDI.");
        if(!blocked&&groups.occupied!=0){
            item("Взять общие позиции A–D",()->{groups.reset();formGroups();});
            tip("Работает с R21 и R21.1. Изменения затронут только сохранённый пресет. Кнопка CTL на GP-5 останется без изменений.");
            save=a.button("",true,v->{if(!pending&&groups!=null&&groups.changed())saveGroups();});
            footer.addView(save,a.fill());refresh();
        }
        action("Другой пресет",false,()->discard(this::pick));
    }
    private void guard(Runnable next){
        status(true,()->{
            if(!state.ready||dirtyTarget()||state.epoch!=epoch){
                error("Состояние GP-5 изменилось или педаль занята. Запись отменена. Перечитай пресет.");
                return;
            }
            next.run();
        });
    }
    private void saveGroups(){
        String note=(groups.local?"Запишутся назначения A–D.":"Пресет снова будет использовать общие позиции A–D.")+
            " Проверь версию в меню педали. Нужна R21 или R21.1. Не переключай пресеты во время записи."+
            (state.id==groups.id?" После записи загрузи этот пресет заново, прежде чем сохранять звук.":" Текущий звук останется без изменений.");
        confirm("Записать "+groups.title+"?",note,"Записать",()->{
            awake(true);
            guard(()->writeBlock(source,groups.encode(),this::verified));
        });
    }
    @Override void chunk(Block b,byte[] data,int token,int off,Runnable after){
        // The BLE transfer may take seconds. Check the live preset and dirty
        // flag again before committing, in addition to the group CAS in R8.
        if(off==data.length){
            guard(()->{committing=true;super.chunk(b,data,token,off,after);});
        }else super.chunk(b,data,token,off,after);
    }
    private void verified(){
        boolean active=state.id==groups.id;
        String title=groups.title;
        awake(false);committing=false;groups=null;
        page();say(title,ACC);
        section("ЗАПИСЬ ПРОВЕРЕНА");
        tip(active?"Для применения открой «Пресеты» и снова загрузи "+title+". До этого не сохраняй текущий звук, иначе старые назначения заменят новые.":
            "Назначения вступят в силу при следующей загрузке этого пресета.");
        action("Готово",true,this::finishPage);
    }
}
