package ru.frost.remote;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import static ru.frost.remote.MainActivity.*;

/** Physical slot keys survive reordering. Only the displayed numbers use chain order. */
final class BlockMarks {
    static final int RED=0xffff929b;
    final MainActivity a;
    final Badge[] badges=new Badge[9];
    final TextView summary;
    int ctl=-2,clips=-2,demoMask;
    final Runnable endExample=()->{demoMask=0;update();};

    BlockMarks(MainActivity a){
        this.a=a;
        summary=a.txt("",11,MUTED,true);
        summary.setGravity(Gravity.CENTER);
        summary.setMinHeight(a.dp(42));summary.setSingleLine();
        summary.setBackground(a.press(a.panel(Color.TRANSPARENT,9),9));
        summary.setFocusable(true);
        summary.setOnClickListener(v->a.ready(this::explain));
    }
    View badge(int slot,View card,Glyph category){
        return badges[slot]=new Badge(card,category);
    }
    void example(){
        int s=a.selected;
        if(a.type[s]==255||!a.enabled[s]){
            for(int i=0;i<a.n;i++){
                int candidate=a.order[i];
                if(a.enabled[candidate]&&a.type[candidate]!=255){s=candidate;break;}
            }
        }
        if(a.type[s]==255||!a.enabled[s]){a.toast("Включи эффект для примера.");return;}
        demoMask=1<<s;
        update();a.main.removeCallbacks(endExample);a.main.postDelayed(endExample,3000);
    }
    int first(int mask){
        if(mask<=0)return 0;
        for(int i=0;i<a.n;i++)if((mask&(1<<a.order[i]))!=0)return i+1;
        return 0;
    }
    void update(){
        if(a.marks!=this)return;
        int rev=a.presets.shown==null?-1:a.presets.shown.revision;
        int assigned=a.demo?a.demoCtl:a.levels.ctl(a.presets.preset,rev);
        int peak=a.demo?demoMask:a.levels.clips(a.presets.preset,rev,now());
        for(int s=0;s<a.n;s++){
            if(assigned>=0&&a.type[s]==255)assigned&=~(1<<s);
            if(peak>=0&&(a.type[s]==255||!a.enabled[s]))peak&=~(1<<s);
        }
        if(assigned==ctl&&peak==clips)return;
        ctl=assigned;clips=peak;
        for(int s=0;s<a.n;s++){
            if(badges[s]!=null)badges[s].show(ctl>0&&(ctl&(1<<s))!=0,clips>0&&(clips&(1<<s))!=0);
        }
        int pos=first(clips);
        String text=pos>0?"CLIP "+R8.num(pos):ctl>0?"CTL "+R8.num(first(ctl))+
                (Integer.bitCount(ctl)>1?"+":""):clips>=0?"CLIP —":ctl==0?"CTL —":"";
        summary.setText(text);summary.setTextColor(pos>0?RED:ctl>0?ACC:MUTED);
        summary.setContentDescription("Пики и CTL. "+text);
    }
    String names(int mask){
        StringBuilder s=new StringBuilder();
        for(int i=0;i<a.n;i++){
            int slot=a.order[i];
            if((mask&(1<<slot))==0)continue;
            if(s.length()>0)s.append(", ");
            if(a.fx(a.type[slot])!=null)s.append(R8.num(i+1)).append(' ').append(a.fx(a.type[slot]).optString("short"));
        }
        return s.toString();
    }
    void explain(){
        String first=clips>0?"Порог 0 dBFS после "+names(clips)+".":clips==0?
            "Пиков 0 dBFS после эффектов сейчас нет.":"Пики блоков недоступны. Для них нужны DSP и контроллер R13.";
        String group=ctl>0?"В группе CTL — "+names(ctl)+".":ctl==0?
            "Группа CTL пуста.":"Назначения CTL недоступны.";
        String help=(a.demo?"Демо без звука. Пример показывает условный пик.\n\n":"")+first+
            "\n\nCLIP отмечает выход блока. В заголовке указан первый такой блок по порядку цепочки. "
            +"Внутри DSP есть запас уровня. Проверь также шкалу выхода.\n\n"+group+
            "\n\nНазначения меняются в разделе «Порядок и CTL».";
        a.prompt=new AlertDialog.Builder(a).setTitle("Пики и CTL").setMessage(help)
            .setPositiveButton("Закрыть",null).show();
    }

    final class Badge extends View {
        final View card;
        final Glyph category;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean assigned,peak;
        String base;
        Badge(View card,Glyph category){
            super(a);this.card=card;this.category=category;
            p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void show(boolean group,boolean hot){
            if(group==assigned&&hot==peak)return;
            if(base==null)base=String.valueOf(card.getContentDescription());
            assigned=group;peak=hot;
            card.setContentDescription(base+(group?", назначен CTL":"")+(hot?", пик после блока":""));
            invalidate();
        }
        void chip(Canvas c,String s,float x,float w,int bg,int fg){
            p.setColor(bg);c.drawRoundRect(x,0,x+w,14,4,4,p);p.setColor(fg);
            c.drawText(s,x+w/2,7-(p.ascent()+p.descent())/2,p);
        }
        @Override protected void onDraw(Canvas c){
            if(!assigned&&!peak){
                int size=getHeight();category.setBounds(getWidth()-size,0,getWidth(),size);
                category.draw(c);return;
            }
            float w=(assigned?24:0)+(peak?29:0)+(assigned&&peak?2:0);
            float k=Math.min(getWidth()/(w+2),getHeight()/15f);
            c.translate(getWidth()-w*k,(getHeight()-14*k)/2);c.scale(k,k);p.setTextSize(9.5f);
            if(assigned)chip(c,"CTL",0,24,0xff154259,0xff8beaff);
            if(peak)chip(c,"CLIP",w-29,29,0xffbc1a37,Color.WHITE);
        }
    }
}
