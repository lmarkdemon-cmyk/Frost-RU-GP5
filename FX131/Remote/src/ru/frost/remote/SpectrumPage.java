package ru.frost.remote;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import static ru.frost.remote.MainActivity.*;

/** Displays the R17 recording tap without changing USB REC, level or effects. */
final class SpectrumPage {
    private final MainActivity a;
    private final Dialog window;
    private final SpectrumGraph graph;
    private TextView hz,level,left,right,state,freeze,compare,help,legend;
    private SpectrumFrame latest;
    private int[] ref;
    private boolean paused,unsupported,wetDry,closing,known;
    private int channel,lastSeq=-1;
    private long fresh=-1,next;
    private final Runnable pulse=this::poll;
    SpectrumPage(MainActivity owner){
        a=owner;
        window=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        graph=new SpectrumGraph(a);
    }
    void open(){
        Window w=window.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(BG));
        w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=a.box(1),head=a.box(0);
        head.setPadding(a.dp(6),a.dp(8),a.dp(16),a.dp(8));
        head.addView(a.icon("back","К эффектам",WHITE,v->window.dismiss()));
        head.addView(a.txt("Спектр",22,WHITE,true),a.flex());
        TextView tag=a.txt(a.demo?"ДЕМО":"GP-5  ·  BLE",12,a.demo?AMBER:ACC,true);
        tag.setPadding(a.dp(10),a.dp(6),a.dp(10),a.dp(6));tag.setBackground(a.panel(ROW,8));
        head.addView(tag);root.addView(head,a.fill());
        ScrollView scroll=new ScrollView(a);
        LinearLayout column=a.box(1);int pad=a.dp(14);
        column.setPadding(pad,a.dp(4),pad,a.dp(26));scroll.addView(column);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout source=a.box(0);
        left=a.button("Левый",false,v->select(0));right=a.button("Правый",false,v->select(1));
        source.addView(left,a.flex());a.gap(source,8);source.addView(right,a.flex());
        column.addView(source,a.fill());a.gap(column,12);
        LinearLayout card=a.box(1);card.setBackground(a.frame(PANEL,18,LINE));
        card.setPadding(a.dp(11),a.dp(14),a.dp(11),a.dp(10));
        LinearLayout readings=a.box(0);
        hz=a.txt("— Гц",25,WHITE,true);level=a.txt("— dBFS",17,ACC,true);
        readings.addView(hz,a.flex());readings.addView(level);
        card.addView(readings,a.fill());a.gap(card,4);
        state=a.txt("Жду сигнал GP-5…",13,MUTED,false);card.addView(state,a.fill());
        a.gap(card,12);card.addView(graph,a.lp(-1,a.dp(263)));
        legend=a.txt("Белые отметки показывают недавние пики",12,MUTED,false);
        card.addView(legend,a.fill());column.addView(card,a.fill());a.gap(column,12);
        LinearLayout actions=a.box(0);
        freeze=a.button("Пауза",true,v->toggle());
        compare=a.button("Запомнить",false,v->reference());
        actions.addView(freeze,a.flex());a.gap(actions,8);actions.addView(compare,a.flex());
        column.addView(actions,a.fill());a.gap(column,12);
        help=a.txt("",14,MUTED,false);help.setLineSpacing(a.dp(3),1f);
        column.addView(help,a.fill());a.gap(column,8);
        TextView tip=a.txt("25 полос  ·  63 Гц – 16 кГц  ·  пик в каждой полосе",12,MUTED,false);
        column.addView(tip,a.fill());
        window.setContentView(root);window.setOnDismissListener(d->finish());
        window.show();w.setLayout(-1,-1);
        controls();resume();
    }
    private void controls(){
        left.setText(wetDry?"После FX":"Левый");
        right.setText(wetDry?"Вход":"Правый");
        for(int i=0;i<2;i++){
            TextView b=i==0?left:right;boolean chosen=channel==i;
            b.setSelected(chosen);b.setTextColor(chosen?ACC:MUTED);
            b.setBackground(a.press(a.frame(chosen?0xff123040:PANEL,12,chosen?ACC:LINE),12));
            b.setEnabled(!paused&&!unsupported);
        }
        freeze.setText(paused?"Продолжить":"Пауза");
        compare.setText(ref==null?"Запомнить":"Убрать эталон");
        enable(freeze,latest!=null);
        enable(compare,ref!=null||latest!=null);
        legend.setText(ref==null?"Белые отметки показывают недавние пики":"Оранжевая линия — сохранённый спектр");
        legend.setTextColor(ref==null?MUTED:AMBER);
        if(unsupported){
            help.setText("Для живого спектра нужен контроллер FX131 R17. Текущая прошивка не передаёт спектр. Остальные функции редактора доступны.");
        }else if(a.demo){
            help.setText("Демонстрация без звука. Запомни кривую и переключи канал для сравнения.");
        }else{
            help.setText((wetDry?"В режиме WET+DRY можно сравнить вход с обработанным звуком. ":
                "Оба канала показывают звук после эффектов. Для сравнения со входом выбери WET+DRY в настройках записи GP-5. ")+
                "Громкость VOL и музыка с телефона на график не влияют.");
        }
    }
    private static void enable(TextView t,boolean yes){t.setEnabled(yes);t.setAlpha(yes?1f:.45f);}
    private void select(int ch){
        if(ch==channel||paused||unsupported)return;
        channel=ch;reset("Переключаю канал…");resume();
    }
    private void toggle(){
        if(latest==null)return;
        paused=!paused;graph.freeze(paused);controls();
        if(paused){a.main.removeCallbacks(pulse);state.setText("Пауза  ·  звук на педали продолжается");}
        else{reset("Обновляю спектр…");resume();}
    }
    private void reference(){
        if(ref!=null)ref=null;
        else if(latest!=null)ref=latest.db.clone();
        graph.reference(ref);controls();
    }
    private void reset(String message){
        graph.clear();latest=null;lastSeq=-1;fresh=-1;
        hz.setText("— Гц");level.setText("— dBFS");state.setText(message);controls();
    }
    void resume(){
        a.main.removeCallbacks(pulse);next=0;
        if(!closing&&!paused&&!unsupported&&a.foreground)a.main.post(pulse);
    }
    void background(){
        a.main.removeCallbacks(pulse);
        if(!paused&&!unsupported)reset("Обновляю спектр…");
    }
    private void poll(){
        if(closing||paused||unsupported||!a.foreground||a.spectrum!=this)return;
        long t=now();
        if(fresh>=0&&t-fresh>=750)reset("Нет свежих данных от GP-5");
        if(t>=next){
            if(a.demo){draw(SpectrumFrame.sample(t,channel));next=t+100;}
            else if(a.link!=null&&a.link.idle()&&!a.busy&&a.spectrumPending==null){
                a.spectrumPending=this;next=t+115;
                a.link.ask(SpectrumFrame.request(channel));
            }
        }
        a.main.postDelayed(pulse,Math.max(25,Math.min(85,next-t)));
    }
    void receive(byte[] data){
        if(closing||paused||!a.foreground)return;
        if(data!=null&&data.length==3&&data[2]==0){
            unsupported=true;reset("Обнови контроллер до R17");
            a.main.removeCallbacks(pulse);
            window.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            return;
        }
        SpectrumFrame f=SpectrumFrame.parse(data);
        if(f==null){next=now()+350;reset("Не удалось прочитать спектр. Повторяю…");return;}
        if(f.channel==channel)draw(f);
    }
    private void draw(SpectrumFrame f){
        if(!known||f.wetDry!=wetDry){
            known=true;wetDry=f.wetDry;reset("Собираю данные…");
        }
        if(!f.valid){if(latest==null)state.setText("Жду сигнал GP-5…");return;}
        if(f.seq==lastSeq)return;
        boolean first=latest==null;
        latest=f;lastSeq=f.seq;fresh=now();graph.update(f.db);
        hz.setText(f.hz==0?"— Гц":f.hz+" Гц");
        level.setText(f.level<=-90?"≤ −90 dBFS":(f.level==0?"0":"−"+(-f.level))+" dBFS");
        level.setTextColor(f.level>=-3?AMBER:ACC);
        state.setText(f.hz==0?"Тишина":a.demo?"Пример спектра":"Самая громкая частота");
        if(first)controls();
    }
    private void finish(){
        if(closing)return;
        closing=true;a.main.removeCallbacks(pulse);
        if(a.spectrum==this){
            a.spectrum=null;
            a.nextPreset=0;a.nextDsp=0;
            if(!a.demo&&a.foreground&&a.link!=null)a.later(0);
        }
    }
    void discard(){
        closing=true;a.main.removeCallbacks(pulse);
        if(a.spectrum==this)a.spectrum=null;
        window.setOnDismissListener(null);window.dismiss();
    }
}
