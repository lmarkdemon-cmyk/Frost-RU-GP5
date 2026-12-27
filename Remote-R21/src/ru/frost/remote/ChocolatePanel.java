package ru.frost.remote;

import android.app.*;
import android.content.*;
import android.graphics.drawable.*;
import android.text.InputFilter;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.Chocolate.*;
import static ru.frost.remote.ChocWire.Snapshot;

/** Editor lives in a separate window so the pedal can continue receiving BLE status updates. */
final class ChocolatePanel {
    final MainActivity a;
    final boolean fx131;
    final SharedPreferences prefs;
    final Dialog window;
    final LinearLayout content;
    final ScrollView scroll;
    TextView write,read,state;
    int group,selected;
    int[] draft;
    Snapshot base;
    String message="";
    boolean running;
    static final String[] NAMES={"A","B","C","D"};
    static final String[] PRESS={"Нажатие","Двойное нажатие","Удержание  ·  2 с"};
    static final String SLOT="layout.";
    ChocolatePanel(MainActivity host){
        a=host;fx131=host.link==null||host.fx131();
        prefs=a.getSharedPreferences(fx131?"chocolate.fx131":"chocolate.v1",Context.MODE_PRIVATE);
        group=prefs.getInt("group",0);draft=load("draft."+group);
        window=new Dialog(a,android.R.style.Theme_Material_NoActionBar){
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                return running||super.dispatchTouchEvent(event);
            }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                return running||super.dispatchKeyEvent(event);
            }
        };
        LinearLayout root=a.box(1);root.setBackgroundColor(BG);
        root.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout header=a.box(0),brand=a.box(1);
        TextView tag=a.txt(a.link==null?"M-VAVE    /    USB":a.presets.fx134()?"M-VAVE    /    FX134":fx131?"M-VAVE    /    FX131":"M-VAVE    /    FX87",11,ACC,true);tag.setLetterSpacing(.1f);brand.addView(tag);
        a.gap(brand,4);brand.addView(a.txt("Chocolate Plus",23,WHITE,true));
        header.addView(brand,a.flex());
        header.addView(a.button("Готово",false,v->{if(!running)window.dismiss();}));
        root.addView(header,a.fill());gap(root,12);
        state=a.txt("",13,MUTED,false);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(state,a.fill());gap(root,6);
        content=a.box(1);content.setPadding(0,dp(8),0,dp(15));
        scroll=new ScrollView(a);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        gap(root,10);
        LinearLayout bar=a.box(0);
        read=a.button("Прочитать USB",false,v->transfer(null,false));
        write=a.button("Записать",true,v->confirm(false));
        bar.addView(read,a.flex());gap(bar,8);bar.addView(write,a.flex());root.addView(bar,a.fill());
        window.setContentView(root);
        window.setOnDismissListener(d->{if(a.chocolate==this)a.chocolate=null;});
        window.setCanceledOnTouchOutside(false);
    }
    void show(){
        window.show();
        window.getWindow().setLayout(-1,-1);
        window.getWindow().setStatusBarColor(BG);window.getWindow().setNavigationBarColor(BG);
        render();
    }
    int dp(int n){return a.dp(n);}
    void gap(LinearLayout parent,int value){a.gap(parent,value);}
    LinearLayout card(){
        LinearLayout box=a.box(1);box.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.setBackground(a.panel(PANEL,18));return box;
    }
    TextView info(String s){TextView t=a.txt(s,13,MUTED,false);t.setLineSpacing(dp(2),1);return t;}
    void row(LinearLayout parent,String l,String r,View.OnClickListener left,View.OnClickListener right){
        LinearLayout line=a.box(0);
        line.addView(a.button(l,false,left),a.flex());gap(line,8);line.addView(a.button(r,false,right),a.flex());
        parent.addView(line,a.fill());
    }
    interface Pick {void accept(int n);}
    void menu(String title,String[] names,Pick pick){
        new AlertDialog.Builder(a).setTitle(title).setItems(names,(d,i)->pick.accept(i))
            .setNegativeButton("Отмена",null).show();
    }
    int[] load(String key){
        try{
            JSONArray json=new JSONArray(prefs.getString(key,"[]"));
            if(json.length()==13){
                int[] data=empty();
                for(int i=0;i<data.length;i++)if(!valid(data[i]=json.getInt(i)))throw new JSONException("layout");
                return data;
            }
        }catch(Exception ignored){}
        return empty();
    }
    String serialized(int[] data){
        JSONArray json=new JSONArray();for(int x:data)json.put(x);return json.toString();
    }
    void changed(){
        message=base!=null&&prefs.getBoolean("pending."+group,false)?"Незавершённая запись. Выбери «Из копии».":"";
        prefs.edit().putString("draft."+group,serialized(draft)).apply();
        render();
    }
    int[] preview(){return base==null?draft.clone():new Layout(base.bytes,fx131).overlay(draft);}
    String backupKey(){return "copy."+group;}
    void render(){
        content.removeAllViews();
        int[] shown=preview();
        Layout original=base==null?null:new Layout(base.bytes,fx131);
        boolean dirty=!Arrays.equals(draft,empty());
        String caption=base==null?"Офлайн   ·   "+(dirty?"черновик сохранён":"можно настроить без USB"):
            base.id+"   ·   "+(base.mode==ADVANCED?"Advanced Custom":"режим "+base.mode);
        state.setText(message.isEmpty()?caption:message);
        state.setTextColor(message.isEmpty()?MUTED:ACC);
        LinearLayout bank=a.box(0);
        bank.addView(a.button("Группа "+(group+1)+" из 8   ▾",false,v->selectGroup()),a.flex());
        gap(bank,8);bank.addView(a.button("Раскладки",false,v->profiles()),a.flex());
        content.addView(bank,a.fill());gap(content,12);
        LinearLayout foot=card(),keys=a.box(0);
        foot.addView(a.txt("ФУТСВИТЧИ",11,MUTED,true));gap(foot,10);
        for(int i=0;i<4;i++){
            final int sw=i;
            boolean edit=false;for(int j=0;j<3;j++)if(draft[i*3+j]!=INHERIT)edit=true;
            if((i==1||i==2)&&draft[PAIR]!=INHERIT)edit=true;
            LinearLayout key=a.box(1);key.setGravity(Gravity.CENTER);
            GradientDrawable tile=a.panel(i==selected?0xff173f40:ROW,13);
            if(i==selected)tile.setStroke(dp(2),ACC);
            key.setBackground(tile);key.setPadding(dp(2),dp(10),dp(2),dp(8));
            View led=new View(a);led.setBackground(a.panel(edit?AMBER:i==selected?ACC:0xff526778,4));
            key.addView(led,a.lp(dp(17),dp(4)));gap(key,8);
            View cap=new View(a);
            GradientDrawable metal=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffdae5ed,0xff637988,0xffa7bfcd});
            metal.setShape(GradientDrawable.OVAL);metal.setStroke(dp(3),0xff0f202d);cap.setBackground(metal);
            cap.setElevation(dp(3));key.addView(cap,a.lp(dp(33),dp(33)));gap(key,5);
            key.addView(a.txt(NAMES[i],17,i==selected?ACC:WHITE,true));
            key.setContentDescription("Кнопка "+NAMES[i]+", "+labelFor(shown[i*3])+(edit?", изменена":""));
            key.setSelected(i==selected);key.setFocusable(true);key.setOnClickListener(v->{selected=sw;render();});
            if(i!=0)gap(keys,7);keys.addView(key,a.flex());
        }
        foot.addView(keys,a.fill());gap(foot,10);
        foot.addView(info(dirty?"Оранжевая метка — правка на телефоне.":"Выбери A, B, C или D, затем назначь действие."));
        content.addView(foot,a.fill());gap(content,12);
        LinearLayout actions=card();
        actions.addView(a.txt("Кнопка "+NAMES[selected],18,WHITE,true));
        if(original!=null&&!original.frost[selected]){
            gap(actions,7);actions.addView(info(original.actions[selected*3]<0?
                "Особая настройка CubeSuite. При редактировании кнопки оба её банка заменятся.":
                "Обычное MIDI-назначение. После правки кнопка перейдёт на жесты Frost."));
        }
        for(int j=0;j<3;j++){
            final int index=selected*3+j;
            String title=PRESS[j];
            String value=labelFor(shown[index]);
            if(shown[index]==INHERIT&&original!=null)value="Собственное назначение";
            if(shown[index]==INHERIT&&original!=null&&hasEdit(selected))value="Нет действия";
            actionRow(actions,title,value,index);
        }
        gap(actions,10);
        actions.addView(a.button("Отменить правки "+NAMES[selected],false,v->{
            Arrays.fill(draft,selected*3,selected*3+3,INHERIT);changed();
        }),a.fill());
        content.addView(actions,a.fill());gap(content,12);
        actionRow(content,"Вместе   B + C",labelFor(shown[PAIR]),PAIR);
        gap(content,12);
        content.addView(info("A+B и C+D меняют группу на Chocolate. Двойное нажатие срабатывает в пределах 0,4 с. Номера блоков зависят от порядка эффектов в пресете GP-5."));
        gap(content,12);
        row(content,"Сбросить правки","Из копии",v->reset(),v->confirm(true));
        gap(content,14);
        LinearLayout guide=card();
        guide.addView(a.txt("Подключение",16,WHITE,true));gap(guide,7);
        guide.addView(info("1. Выбери U на Chocolate Plus. Подключи разъём USB к телефону кабелем данных через OTG.\n\n2. Нажми «Прочитать USB». Правки на телефоне остаются поверх прочитанных настроек. Запись меняет только выбранную группу и при необходимости общий режим.\n\n3. Для игры выбери H и соедини HOST контроллера с GP-5. Настройки останутся в Chocolate."));
        content.addView(guide,a.fill());
        write.setEnabled(base!=null&&dirty&&!running);write.setAlpha(write.isEnabled()?1f:.4f);
        read.setEnabled(!running);
    }
    boolean hasEdit(int sw){
        for(int j=0;j<3;j++)if(draft[sw*3+j]!=INHERIT)return true;
        return (sw==1||sw==2)&&draft[PAIR]!=INHERIT&&
            (base==null?draft[PAIR]>0:draft[PAIR]!=new Layout(base.bytes,fx131).actions[PAIR]);
    }
    void actionRow(LinearLayout parent,String title,String value,int index){
        LinearLayout line=a.box(0),texts=a.box(1);line.setBackground(a.panel(ROW,12));
        line.setPadding(dp(13),dp(11),dp(12),dp(11));
        texts.addView(a.txt(title,12,draft[index]!=INHERIT?AMBER:MUTED,true));gap(texts,4);
        texts.addView(a.txt(value,16,WHITE,true));line.addView(texts,a.flex());
        line.addView(a.txt("›",22,ACC,true));line.setFocusable(true);
        line.setOnClickListener(v->choose(index));gap(parent,8);parent.addView(line,a.fill());
    }
    void selectGroup(){
        String[] options=new String[8];
        for(int i=0;i<8;i++)options[i]="Группа "+(i+1)+(Arrays.equals(load("draft."+i),empty())?"":"   ·   черновик");
        menu("Группы Chocolate",options,i->{
            if(i==group)return;
            group=i;selected=0;base=null;message="";prefs.edit().putInt("group",group).apply();
            draft=load("draft."+group);render();scroll.scrollTo(0,0);
        });
    }
    void set(int index,int action){
        int[] next=preview();next[index]=action;
        if(index!=PAIR){
            int start=index-index%3;
            if(next[start]==cc(fx131?104:85,127)&&next[start+1]>0){
                a.toast("Тап-темпо срабатывает сразу. Сначала убери двойное нажатие или замени тап-темпо.");return;
            }
        }
        draft[index]=action;changed();
    }
    private String labelFor(int action){return Chocolate.describe(action,fx131);}
    private int navAction(boolean next){
        return fx131?action(2,next?101:100,0,0):cc(next?87:88,127);
    }
    void choose(int index){
        int x=preview()[index];
        String title=index==PAIR?"B + C":NAMES[index/3]+"   ·   "+PRESS[index%3];
        menu(title,new String[]{"Предыдущий пресет","Следующий пресет","Пресет по номеру…",
            "Блок эффектов…","Группа CTL пресета","Тюнер","Байпас","Тап-темпо",
            "Сцена  ·  блоки 1–6","Сцена  ·  блоки 7–9","Параметр эффекта…","MIDI CC…",
            "Нет действия","Вернуть исходное назначение"},choice->{
            switch(choice){
                case 0:set(index,navAction(false));break;
                case 1:set(index,navAction(true));break;
                case 2:number("Номер пресета",1,60,kind(x)==2?a(x)+1:1,v->set(index,preset(v)));break;
                case 3:blocks(n->menu("Блок "+n,new String[]{"Переключать","Включать","Выключать"},m->
                    set(index,m==0?toggle((fx131?0:19)+n):cc((fx131?0:19)+n,m==1?127:0))));break;
                case 4:set(index,action(5,0,0,0));break;
                case 5:set(index,toggle(fx131?105:86));break;
                case 6:set(index,toggle(fx131?0:90));break;
                case 7:set(index,cc(fx131?104:85,127));break;
                case 8:case 9:scene(index,choice==9,x);break;
                case 10:blocks(n->parameter(index,n));break;
                case 11:number("Номер CC · канал 1",0,127,kind(x)==1?a(x):7,
                    n->value(index,n,kind(x)==1&&a(x)==n?b(x):127));break;
                case 12:set(index,0);break;
                case 13:draft[index]=INHERIT;changed();break;
            }
        });
    }
    void value(int index,int ccNumber,int def){
        number("Значение CC "+ccNumber,0,127,def,n->set(index,cc(ccNumber,n)));
    }
    void number(String title,int min,int max,int def,Pick pick){
        NumberPicker p=new NumberPicker(a);p.setMinValue(min);p.setMaxValue(max);
        p.setValue(Math.max(min,Math.min(def,max)));p.setWrapSelectorWheel(false);
        new AlertDialog.Builder(a).setTitle(title+"  ·  "+min+"–"+max).setView(p)
            .setPositiveButton("Выбрать",(d,i)->{p.clearFocus();pick.accept(p.getValue());})
            .setNegativeButton("Отмена",null).show();
    }
    int currentBlock(int n){
        if(a.link==null||!a.editable||n>a.n||a.demo)return -1;
        return a.type[a.order[n-1]];
    }
    String blockName(int n){
        int type=currentBlock(n);
        return "Блок "+n+(type<0?"":"   ·   "+a.fxName(type));
    }
    void blocks(Pick pick){
        String[] list=new String[9];for(int i=0;i<9;i++)list[i]=blockName(i+1);
        menu("Позиция в цепочке",list,i->pick.accept(i+1));
    }
    void parameter(int index,int n){
        String[] names=new String[fx131?10:8];JSONObject fx=a.fx(currentBlock(n));
        JSONArray params=fx==null?null:fx.optJSONArray("params");
        for(int i=0;i<names.length;i++){
            JSONObject p=params==null?null:params.optJSONObject(i);
            names[i]=(i+1)+"  ·  "+(p==null?"Параметр":a.title(p.optString("name")))+"  ·  CC "+knob(n,i+1,fx131);
        }
        menu("Параметр блока "+n,names,j->value(index,knob(n,j+1,fx131),127));
    }
    void scene(int index,boolean high,int old){
        int from=high?7:1,controller=fx131?(high?107:106):(high?118:89);
        boolean[] on=new boolean[high?3:6];String[] list=new String[on.length];
        for(int i=0;i<list.length;i++){
            list[i]=blockName(from+i);
            if(kind(old)==1&&a(old)==controller)on[i]=(b(old)&(1<<i))!=0;
            else if(currentBlock(from+i)>=0)on[i]=a.enabled[a.order[from+i-1]];
        }
        new AlertDialog.Builder(a).setTitle("Отмеченные блоки включатся, остальные в этой группе выключатся")
            .setMultiChoiceItems(list,on,(d,i,v)->on[i]=v)
            .setPositiveButton("Назначить",(d,i)->{
                int mask=0;for(int j=0;j<on.length;j++)if(on[j])mask|=1<<j;
                set(index,cc(controller,mask));
            }).setNegativeButton("Отмена",null).show();
    }
    void ask(String title,String description,String ok,Runnable onOk){
        new AlertDialog.Builder(a).setTitle(title).setMessage(description)
            .setNegativeButton("Отмена",null).setPositiveButton(ok,(d,i)->onOk.run()).show();
    }
    void reset(){
        ask("Сбросить правки группы "+(group+1)+"?","Удалится только черновик на телефоне. Именованные раскладки останутся.","Сбросить",()->{
            draft=empty();changed();
        });
    }
    void use(int[] next){
        Runnable change=()->{draft=next;changed();scroll.scrollTo(0,0);};
        if(Arrays.equals(draft,empty()))change.run();
        else ask("Заменить черновик?","На контроллере ничего не изменится до записи.","Применить",change);
    }
    void profiles(){
        ArrayList<String> custom=new ArrayList<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith(SLOT))custom.add(k.substring(SLOT.length()));
        Collections.sort(custom,String.CASE_INSENSITIVE_ORDER);
        ArrayList<String> rows=new ArrayList<>(Arrays.asList("Сохранить под именем…","Навигация · CTL и тюнер",
            "Эффекты · блоки 1–4","Пресеты · четыре подряд…"));
        for(String name:custom)rows.add("Моя  ·  "+name);
        menu("Раскладки группы",rows.toArray(new String[0]),i->{
            if(i==0){saveLayout();return;}
            int[] x=new int[13];
            if(i==1){
                x[0]=navAction(false);x[3]=navAction(true);x[6]=action(5,0,0,0);x[9]=toggle(fx131?105:86);
                x[8]=toggle(fx131?0:90);use(x);
            }else if(i==2){
                for(int j=0;j<4;j++)x[3*j]=toggle((fx131?1:20)+j);
                use(x);
            }else if(i==3){
                number("Первый пресет",1,57,group*4+1,n->{for(int j=0;j<4;j++)x[3*j]=preset(n+j);use(x);});
            }else{
                String name=custom.get(i-4);
                menu(name,new String[]{"Применить к группе "+(group+1),"Удалить с телефона"},k->{
                    if(k==0)use(load(SLOT+name));
                    else ask("Удалить раскладку?",name,"Удалить",()->prefs.edit().remove(SLOT+name).apply());
                });
            }
        });
    }
    void saveLayout(){
        int[] data=preview();
        if(Arrays.equals(data,empty())){a.toast("Сначала назначь действие или прочитай USB.");return;}
        EditText name=new EditText(a);name.setSingleLine(true);name.setHint("Например, концерт");
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        new AlertDialog.Builder(a).setTitle("Раскладка на телефоне").setView(name)
            .setMessage("Сохраняются назначения Frost. Для точной копии нестандартных банков CubeSuite используй автоматическую копию перед записью.")
            .setPositiveButton("Сохранить",(d,i)->{
                String key=name.getText().toString().trim();
                if(key.isEmpty()){a.toast("Нужно название.");return;}
                Runnable persist=()->{prefs.edit().putString(SLOT+key,serialized(data)).apply();a.toast("Сохранено · "+key);};
                if(prefs.contains(SLOT+key))ask("Перезаписать раскладку?",key,"Сохранить",persist);else persist.run();
            }).setNegativeButton("Отмена",null).show();
    }
    void confirm(boolean restoring){
        if(base==null){a.toast("Сначала прочитай эту группу через USB.");return;}
        try{
            Snapshot target;
            if(restoring){
                String data=prefs.getString(backupKey(),"");
                if(data.isEmpty()){a.toast("Для этой группы пока нет резервной копии.");return;}
                target=Snapshot.unpack(Base64.decode(data,Base64.NO_WRAP)).restoreOn(base);
            }else target=base.edit(draft,fx131);
            if(base.matches(target)){a.toast("Эти настройки уже на контроллере.");return;}
            String keys=base.changes(target);
            StringBuilder text=new StringBuilder(base.id+"   ·   группа "+(group+1));
            if(!keys.isEmpty())text.append("\nЗаменятся банки кнопок ").append(keys).append(".");
            if(!restoring){
                int[] actions=new Layout(target.bytes,fx131).actions;
                for(int i=0;i<4;i++)if(keys.contains(NAMES[i])){
                    text.append("\n\n").append(NAMES[i]).append("   ·   ").append(labelFor(actions[3*i]));
                    if(actions[3*i+1]>0)text.append("\nДважды — ").append(labelFor(actions[3*i+1]));
                    if(actions[3*i+2]>0)text.append("\nУдержание — ").append(labelFor(actions[3*i+2]));
                }
                if(draft[PAIR]!=INHERIT)text.append("\nB + C   ·   ").append(labelFor(actions[PAIR]));
                text.append("\n");
            }
            Layout prev=new Layout(base.bytes,fx131);
            for(int i=0;i<4;i++)if(keys.contains(NAMES[i])&&!prev.frost[i]){
                text.append("\nКнопка ").append(NAMES[i]).append(" потеряет прежние MIDI-команды.");
            }
            if(target.mode!=base.mode)text.append("\nОбщий режим для всех групп изменится на ")
                .append(target.mode==ADVANCED?"Advanced Custom":String.valueOf(target.mode)).append(".");
            if(restoring)text.append("\nВернутся назначения и режим из последней копии. Черновик этой группы будет сброшен.");
            else text.append("\nПеред записью сохранится копия на телефоне.");
            text.append("\n\nНе отключай кабель до проверки.");
            ask(restoring?"Вернуть группу из копии?":"Записать в Chocolate Plus?",text.toString(),
                restoring?"Восстановить":"Записать",()->transfer(target,restoring));
        }catch(Exception e){a.toast(e.getMessage()==null?"Не получилось открыть копию.":e.getMessage());}
    }
    void transfer(Snapshot target,boolean restoring){
        if(running||!window.isShowing())return;
        running=true;window.setCancelable(false);
        window.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        read.setEnabled(false);write.setEnabled(false);
        state.setTextColor(ACC);
        state.setText(target==null?"Читаю группу "+(group+1)+" по USB…":"Сверяю и записываю группу. Не отключай USB…");
        Snapshot prior=base;
        int index=group;
        String key=backupKey();
        String active="pending."+index;
        new Thread(()->{
            try(ChocUsb device=ChocUsb.open(a.getApplicationContext())){
                ChocWire wire=new ChocWire(device);
                Snapshot result=target==null?wire.fetch(index):wire.apply(prior,target,old->{
                    if(restoring){
                        if(!prefs.edit().putBoolean(active,true).commit())throw new IOException("Не удалось подготовить восстановление.");
                        return;
                    }
                    // Preserve the last intact backup across disconnects, including partial writes.
                    if(prefs.getBoolean(active,false))throw new IOException("Прошлая запись прервалась. Сначала восстанови копию.");
                    String encoded=Base64.encodeToString(old.pack(),Base64.NO_WRAP);
                    if(!prefs.edit().putString(key,encoded).putBoolean(active,true).commit())
                        throw new IOException("Не удалось сохранить резервную копию.");
                });
                if(target!=null&&!prefs.edit().remove(active).remove("draft."+index).commit())
                    throw new IOException("Контроллер записан, но состояние на телефоне не сохранилось.");
                a.main.post(()->complete(result,target!=null,null));
            }catch(Exception e){
                String failure=e instanceof IOException&&e.getMessage()!=null?e.getMessage():
                    "Не удалось открыть USB MIDI. Проверь доступ и кабель.";
                a.main.post(()->complete(null,target!=null,failure));
            }
        },"Chocolate-USB").start();
    }
    void complete(Snapshot result,boolean writing,String error){
        if(a.isDestroyed()||!window.isShowing())return;
        running=false;window.setCancelable(true);
        window.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        base=result;
        if(error!=null){
            message="USB   ·   нет подтверждения";
            String detail=error;
            if(writing)detail+="\n\nПрочитай группу повторно. Если часть кнопок уже изменилась, выбери «Из копии».";
            new AlertDialog.Builder(a).setTitle("Chocolate Plus").setMessage(detail).setPositiveButton("Понятно",null).show();
        }else if(writing){
            draft=empty();message="Проверено по USB   ·   группа "+(group+1);
            a.toast("Настройки сохранены в Chocolate Plus");
        }else{
            message="";
            String active="pending."+group;
            if(prefs.getBoolean(active,false)){
                try{
                    Snapshot original=Snapshot.unpack(Base64.decode(prefs.getString(backupKey(),""),Base64.NO_WRAP));
                    if(original.matches(result))prefs.edit().remove(active).apply();
                    else message="Незавершённая запись. Выбери «Из копии».";
                }catch(Exception e){message="Проверь резервную копию группы.";}
            }else a.toast("Группа "+(group+1)+" прочитана");
        }
        render();
    }
}
