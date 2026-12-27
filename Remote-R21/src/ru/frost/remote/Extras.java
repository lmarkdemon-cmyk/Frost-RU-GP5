package ru.frost.remote;

import android.app.*;
import android.view.*;
import android.widget.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import java.util.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.Wire.u;

class Extras {
    final MainActivity a;
    Dialog dialog;AlertDialog prompt;
    LinearLayout content,footer;TextView info,back;ScrollView scroll;
    private LinearLayout tabs;
    private int settingsPage;
    boolean pending;byte[] original;int[] v;
    Extras(MainActivity a){this.a=a;}
    void surface(View view,int color,int radius,boolean outline){
        GradientDrawable base=a.panel(color,radius);
        if(outline)base.setStroke(a.dp(1),ACC);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x29ffffff),base,null));
    }
    TextView iconButton(String glyph,String description,View.OnClickListener run){
        TextView b=a.button("",false,run);
        b.setPadding(a.dp(11),0,0,0);b.setMinHeight(a.dp(44));
        b.setContentDescription(description);
        b.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,glyph,WHITE,22),null,null,null);
        surface(b,PANEL,12,false);return b;
    }
    boolean settingsChanged(){return original!=null&&v!=null&&!Arrays.equals(v,RemoteWire.settings(original));}
    void closePage(){
        if(settingsChanged()){
            confirm("Закрыть без сохранения?","Правки настроек будут потеряны.","Закрыть",dialog::dismiss);
        }else dialog.dismiss();
    }
    void open(String title){
        a.busy=true;a.extra=this;
        dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar){
            @Override public void cancel(){if(!pending)closePage();}
        };
        dialog.setCanceledOnTouchOutside(false);
        LinearLayout page=a.box(1);page.setBackgroundColor(BG);int pad=a.dp(16);
        page.setPadding(pad,a.dp(12),pad,a.dp(12));
        LinearLayout head=a.box(0),caption=a.box(1);
        back=iconButton("back","Назад",x->{if(!pending)closePage();});
        head.addView(back,a.lp(a.dp(44),a.dp(44)));a.gap(head,12);
        caption.addView(a.txt(title,20,WHITE,true),a.fill());a.gap(caption,3);
        info=a.txt("",12,MUTED,false);info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        caption.addView(info,a.fill());head.addView(caption,a.flex());page.addView(head,a.fill());
        a.gap(page,14);
        tabs=a.box(1);page.addView(tabs,a.fill());
        content=a.box(1);scroll=new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));a.gap(page,8);
        footer=a.box(1);page.addView(footer,a.fill());
        dialog.setContentView(page);dialog.setOnDismissListener(x->clear());dialog.show();
        dialog.getWindow().setLayout(-1,-1);
        dialog.getWindow().setStatusBarColor(BG);dialog.getWindow().setNavigationBarColor(BG);
    }
    interface SelectTab {void pick(int index);}
    void tabs(String[] labels,int selected,SelectTab cb){
        tabs.removeAllViews();
        LinearLayout bar=a.box(0);bar.setBackground(a.panel(PANEL,13));
        int p=a.dp(3);bar.setPadding(p,p,p,p);
        for(int i=0;i<labels.length;i++){
            final int index=i;
            TextView t=a.txt(labels[i],12,i==selected?ACC:MUTED,true);
            t.setPadding(p,p,p,p);t.setMinHeight(a.dp(42));t.setGravity(Gravity.CENTER);
            t.setSelected(i==selected);t.setFocusable(true);
            surface(t,i==selected?ROW:PANEL,10,false);
            t.setOnClickListener(view->{if(!pending&&index!=selected)cb.pick(index);});
            bar.addView(t,a.flex());
        }
        tabs.addView(bar,a.fill());a.gap(tabs,10);
    }
    void clear(){
        if(prompt!=null)prompt.dismiss();
        if(a.extra!=this)return;
        a.extra=null;a.busy=false;if(a.link!=null)a.later(80);
    }
    void close(){if(dialog!=null)dialog.dismiss();clear();}
    void say(String s,int color){info.setText(s);info.setTextColor(color);}
    void lock(boolean b){
        pending=b;dialog.setCancelable(!b);back.setEnabled(!b);back.setAlpha(b?.45f:1);
        enable(tabs,!b);enable(content,!b);enable(footer,!b);
    }
    final HashSet<View> disabled=new HashSet<>();
    void enable(View v,boolean on){
        if(!on){if(v.isEnabled()){disabled.add(v);v.setEnabled(false);}}
        else if(disabled.remove(v))v.setEnabled(true);
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)enable(g.getChildAt(i),on);}
    }
    void send(int... q){
        if(a.link==null){error("Нет связи с GP-5.");return;}
        lock(true);a.edit(()->{if(a.extra==this&&a.link!=null)a.link.ask(q);});
    }
    void error(String s){lock(false);say(s,AMBER);}
    void missed(int cmd){error(cmd==49||cmd==53?"Нет подтверждения записи. Прочитай данные заново.":"Нет ответа. Проверь связь и версию прошивки Remote на GP-5.");}
    String reason(int r){
        return r==2?"Педаль занята. Выйди из меню или тюнера и повтори.":r==3?"Данные изменились на педали. Прочитай их ещё раз.":r==4?"Ошибка памяти. Проверь свободное место и данные.":"Педаль отклонила запрос.";
    }
    void section(String name){
        a.gap(content,content.getChildCount()>0?14:3);
        LinearLayout line=a.box(0);
        TextView label=a.txt(name,11,ACC,true);label.setLetterSpacing(.095f);
        line.addView(label);a.gap(line,10);
        View rule=new View(a);rule.setBackgroundColor(ROW);
        line.addView(rule,new LinearLayout.LayoutParams(0,a.dp(1),1));
        content.addView(line,a.fill());a.gap(content,9);
    }
    void action(String title,boolean primary,Runnable run){
        if(footer.getChildCount()>0)a.gap(footer,6);
        footer.addView(a.button(title,primary,x->{if(!pending)run.run();}),a.fill());
    }
    void confirm(String title,String message,String yes,Runnable r){
        prompt=new AlertDialog.Builder(a).setTitle(title).setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton(yes,(d,i)->{if(a.extra==this&&!pending)r.run();}).show();
    }
    void settings(){
        open("Настройки GP-5");
        if(a.demo){v=new int[]{20,100,0,1,0,12,12,12,10,0,1,0,0,0,15,1,0,0,0,1,0,0,0};form();say("Демо · без записи на педаль",AMBER);}
        else read();
    }
    void read(){say("Читаю параметры педали…",MUTED);send(126,48);}
    void reply(byte[] b){
        lock(false);
        if(b[2]!=1){error(reason(u(b[2])));return;}
        int[] got=RemoteWire.settings(b);
        if(got==null||a.fx131()!=(got.length==23)){error("Неверный формат настроек или контрольная сумма.");return;}
        boolean saved=b[1]==49;
        if(saved&&!Arrays.equals(got,v)){error("Педаль вернула другие значения. Обнови настройки.");return;}
        original=b;v=got;a.getPreferences(android.content.Context.MODE_PRIVATE).edit().putInt("reference",425+v[14]).apply();form();say(saved?"Настройки сохранены на GP-5":"Общие для всех пресетов",saved?ACC:MUTED);
    }
    void form(){
        content.removeAllViews();footer.removeAllViews();scroll.scrollTo(0,0);
        tabs(new String[]{"Звук","Экран","Управление"},settingsPage,i->{settingsPage=i;form();});
        if(settingsPage==0){
            section("СИГНАЛ");
            range(0,"Вход",-20,1," дБ");range(1,"Выход",0,1," %");
            if(a.fx131()){
                choice(22,"Инструмент","Гитара","Бас");
                choice(2,"Формат выхода","Моно","Стерео","Балансный моно");
                choice(21,"Запись по USB","Стерео","Эффекты + сухой");
            }else choice(2,"Формат выхода","Моно","Стерео");
            toggle(3,"Прямой мониторинг USB");toggle(4,"Обход всех кабинетов IR");
            section("ОБЩИЙ ЭКВАЛАЙЗЕР");
            range(5,"Низкие",-12,1," дБ");range(6,"Средние",-12,1," дБ");range(7,"Высокие",-12,1," дБ");
        }else if(settingsPage==1){
            section("ДИСПЛЕЙ");
            range(8,"Яркость",0,10," %");choice(9,"Главный экран","Цепочка","Пресет","Блок","Сет-лист");
            if(a.fx131())choice(20,"Список","Пресеты","Сет-лист");
            choice(10,"Размер цепочки","Мелкая","Средняя","Крупная");
            section("ИНДИКАТОР");
            choice(12,"Эффект включён","Мятный","Зелёный","Синий","Ледяной","Фиолетовый","Розовый","Красный","Оранжевый","Жёлтый","Белый","Цвет эффекта");
            choice(13,"Эффект выключен","Тусклый красный","Без подсветки","Тусклый синий","Тусклый белый","Цвет эффекта");
        }else{
            section("ФУТСВИТЧ");
            if(a.fx131())choice(11,"Короткое нажатие","Выбранный блок","Группа CTL","Пресеты A/B");
            else choice(11,"Короткое нажатие","Выбранный блок","Группа CTL");
            content.addView(a.txt(a.fx131()
                ?"На экране «Пресет» всегда работает CTL. На экране «Цепочка» можно переключать пресеты A/B, в остальных режимах переключается выбранный эффект. На экране «Блок» доступны CTL и управление эффектом."
                :"С R9 эта настройка относится к экрану «Блок». На экране «Пресет» футсвитч переключает CTL, на экране «Цепочка» — выбранный эффект.",13,MUTED,false));a.gap(content,8);
            if(a.fx131()){
                choice(19,"Удержание","Тюнер","Назад");
                content.addView(a.txt("На главных экранах «Назад» выбирает предыдущий пресет или часть сет-листа. На экране «Блок» у отдельных эффектов и темпа есть свои действия.",13,MUTED,false));a.gap(content,8);
            }else choice(19,"Удержание в сет-листе","Тюнер","Предыдущая часть");
            section("ТЮНЕР");range(14,"Строй A4",425,1," Гц");
            section("ТЕМП");toggle(15,"Мигание в темп");toggle(16,"Задать темп ногой");
            choice(17,"Длительность","1/4","1/8 с точкой","1/8");choice(18,"Куда применить темп","Выбранный блок","Вся цепочка");
        }
        a.gap(content,8);
        if(!a.demo){
            LinearLayout buttons=a.box(0);
            TextView refresh=iconButton("sync","Перечитать настройки с педали",x->{
                if(pending)return;
                if(settingsChanged())confirm("Прочитать настройки с GP-5?","Несохранённые правки будут потеряны.","Прочитать",this::read);
                else read();
            });
            buttons.addView(refresh,a.lp(a.dp(44),a.dp(44)));a.gap(buttons,8);
            buttons.addView(a.button("Сохранить на GP-5",true,x->{
                if(pending)return;
                if(!settingsChanged()){say("Нет изменений.",MUTED);return;}
                confirm("Сохранить настройки?","Изменения затронут все пресеты. Перед изменением уровня убавь громкость.","Сохранить",()->{say("Сохраняю…",MUTED);send(RemoteWire.save(original,v));});
            }),a.flex());
            footer.addView(buttons,a.fill());
        }
    }
    void changedSetting(){
        if(a.demo)return;
        boolean changed=settingsChanged();
        say(changed?"Есть несохранённые настройки":"Общие для всех пресетов",changed?AMBER:MUTED);
    }
    void toggle(int i,String label){
        Switch s=new Switch(a);
        s.setText(label);s.setTextSize(14);s.setTextColor(WHITE);s.setMinHeight(a.dp(49));s.setGravity(Gravity.CENTER_VERTICAL);
        s.setSwitchPadding(a.dp(8));s.setChecked(v[i]!=0);
        int[][] states={{android.R.attr.state_checked},{}};
        s.setThumbTintList(new ColorStateList(states,new int[]{ACC,MUTED}));
        s.setTrackTintList(new ColorStateList(states,new int[]{(ACC&0xffffff)|0x66000000,ROW}));
        s.setOnCheckedChangeListener((b,on)->{v[i]=on?1:0;changedSetting();});
        content.addView(s,a.fill());
    }
    void choice(int i,String label,String... opts){
        LinearLayout row=a.box(0);row.addView(a.txt(label,14,WHITE,false),a.flex());a.gap(row,8);
        TextView b=a.txt(opts[v[i]],13,ACC,true);b.setMaxWidth(a.dp(156));b.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        b.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,"right",MUTED,17),null);
        b.setCompoundDrawablePadding(a.dp(5));row.setMinimumHeight(a.dp(49));row.setFocusable(true);
        surface(row,BG,9,false);
        row.setOnClickListener(x->prompt=new AlertDialog.Builder(a).setTitle(label).setSingleChoiceItems(opts,v[i],(d,j)->{
            v[i]=j;b.setText(opts[j]);changedSetting();d.dismiss();
        }).setNegativeButton("Отмена",null).show());
        row.addView(b);content.addView(row,a.fill());
    }
    void range(int i,String label,int offset,int step,String unit){
        LinearLayout card=a.box(1);card.setPadding(a.dp(12),a.dp(9),a.dp(12),0);
        card.setBackground(a.panel(PANEL,12));
        LinearLayout row=a.box(0);row.addView(a.txt(label,14,WHITE,false),a.flex());
        TextView value=a.txt(""+(offset+step*v[i])+unit,14,ACC,true);
        row.addView(value);card.addView(row,a.fill());SeekBar bar=new SeekBar(a);
        bar.setProgressTintList(ColorStateList.valueOf(ACC));bar.setThumbTintList(ColorStateList.valueOf(ACC));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(ROW));
        bar.setPadding(a.dp(10),0,a.dp(10),0);
        bar.setMax(RemoteWire.limits[i]);bar.setProgress(v[i]);bar.setContentDescription(label);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){changedSetting();}
            public void onProgressChanged(SeekBar b,int k,boolean user){if(user){v[i]=k;value.setText(""+(offset+step*k)+unit);}}
        });card.addView(bar,a.lp(-1,a.dp(42)));content.addView(card,a.fill());a.gap(content,6);
    }
}
