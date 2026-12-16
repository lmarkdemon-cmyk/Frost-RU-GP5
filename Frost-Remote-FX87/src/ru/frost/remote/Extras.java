package ru.frost.remote;

import android.app.*;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.ColorDrawable;
import java.util.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.Wire.u;

class Extras {
    final MainActivity a;
    Dialog dialog;AlertDialog prompt;
    LinearLayout content,footer;TextView info,back;ScrollView scroll;
    boolean pending;byte[] original;int[] v;
    Extras(MainActivity a){this.a=a;}
    void open(String title){
        a.busy=true;a.extra=this;
        dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        dialog.setCanceledOnTouchOutside(false);
        LinearLayout page=a.box(1);page.setBackgroundColor(BG);int pad=a.dp(18);
        page.setPadding(pad,pad,pad,pad);
        LinearLayout head=a.box(0);head.addView(a.txt(title,23,WHITE,true),a.flex());
        back=a.button("Назад",false,x->dialog.dismiss());head.addView(back);page.addView(head,a.fill());
        a.gap(page,12);info=a.txt("",14,MUTED,false);page.addView(info,a.fill());a.gap(page,10);
        content=a.box(1);scroll=new ScrollView(a);scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));a.gap(page,10);
        footer=a.box(1);page.addView(footer,a.fill());
        dialog.setContentView(page);dialog.setOnDismissListener(x->clear());dialog.show();
        dialog.getWindow().setStatusBarColor(BG);dialog.getWindow().setNavigationBarColor(BG);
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
        enable(content,!b);enable(footer,!b);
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
    void section(String name){a.gap(content,14);content.addView(a.txt(name,15,ACC,true));a.gap(content,8);}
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
        if(a.demo){v=new int[]{20,100,0,1,0,12,12,12,10,0,1,0,0,0,15,1,0,0,0,1};form();say("Демо · Изменения не записываются",AMBER);}
        else read();
    }
    void read(){say("Читаю параметры педали…",MUTED);send(126,48);}
    void reply(byte[] b){
        lock(false);
        if(b[2]!=1){error(reason(u(b[2])));return;}
        int[] got=RemoteWire.settings(b);
        if(got==null){error("Неверный формат настроек или контрольная сумма.");return;}
        boolean saved=b[1]==49;
        if(saved&&!Arrays.equals(got,v)){error("Педаль вернула другие значения. Обнови настройки.");return;}
        original=b;v=got;a.getPreferences(android.content.Context.MODE_PRIVATE).edit().putInt("reference",425+v[14]).apply();form();say(saved?"Настройки сохранены на GP-5.":"Изменения вступят в силу после сохранения.",saved?ACC:MUTED);
    }
    void form(){
        content.removeAllViews();footer.removeAllViews();scroll.scrollTo(0,0);
        section("ЗВУК");range(0,"Вход",-20,1," дБ");range(1,"Выход",0,1," %");
        choice(2,"Выходной сигнал","Моно","Стерео");toggle(3,"Прямой мониторинг USB");toggle(4,"Обход всех кабинетов IR");
        section("ОБЩИЙ ЭКВАЛАЙЗЕР");range(5,"Низкие",-12,1," дБ");range(6,"Средние",-12,1," дБ");range(7,"Высокие",-12,1," дБ");
        section("ЭКРАН И ПОДСВЕТКА");range(8,"Яркость",0,10," %");choice(9,"Главный экран","Цепочка","Пресет","Педаль","Сет-лист");
        choice(10,"Размер цепочки","Мелкая","Средняя","Крупная");
        choice(12,"Эффект включён","Мятный","Зелёный","Синий","Ледяной","Фиолетовый","Розовый","Красный","Оранжевый","Жёлтый","Белый","Цвет эффекта");
        choice(13,"Эффект выключен","Тусклый красный","Без подсветки","Тусклый синий","Тусклый белый","Цвет эффекта");
        section("ФУТСВИТЧ И ТЮНЕР");choice(11,"Короткое нажатие","Выбранный блок","Группа CTL");choice(19,"Удержание в сет-листе","Тюнер","Предыдущая часть");
        range(14,"Строй A4",425,1," Гц");
        section("ТЕМП");toggle(15,"Мигание в темп");toggle(16,"Задать темп ногой");
        choice(17,"Длительность","1/4","1/8 с точкой","1/8");choice(18,"Куда применить темп","Выбранный блок","Вся цепочка");a.gap(content,16);
        if(!a.demo){
            action("Сохранить в GP-5",true,()->{
                if(Arrays.equals(v,RemoteWire.settings(original))){say("Нет изменений.",MUTED);return;}
                confirm("Сохранить настройки?","Изменения затронут все пресеты. Перед изменением уровня убавь громкость.","Сохранить",()->{say("Сохраняю…",MUTED);send(RemoteWire.save(original,v));});
            });
            action("Перечитать с педали",false,this::read);
        }
    }
    void toggle(int i,String label){choice(i,label,"Выкл.","Вкл.");}
    void choice(int i,String label,String... opts){
        LinearLayout row=a.box(0);row.addView(a.txt(label,15,WHITE,false),a.flex());a.gap(row,8);
        TextView b=a.button(opts[v[i]],false,null);b.setMaxWidth(a.dp(166));
        b.setOnClickListener(x->prompt=new AlertDialog.Builder(a).setTitle(label).setSingleChoiceItems(opts,v[i],(d,j)->{
            v[i]=j;b.setText(opts[j]);d.dismiss();
        }).setNegativeButton("Отмена",null).show());
        row.addView(b);content.addView(row,a.fill());a.gap(content,8);
    }
    void range(int i,String label,int offset,int step,String unit){
        LinearLayout row=a.box(0);row.addView(a.txt(label,15,WHITE,false),a.flex());
        TextView value=a.txt(""+(offset+step*v[i])+unit,16,ACC,true);
        row.addView(value);content.addView(row,a.fill());SeekBar bar=new SeekBar(a);
        bar.setMax(RemoteWire.limits[i]);bar.setProgress(v[i]);bar.setContentDescription(label);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int k,boolean user){if(user){v[i]=k;value.setText(""+(offset+step*k)+unit);}}
        });content.addView(bar,a.lp(-1,a.dp(44)));a.gap(content,6);
    }
}
