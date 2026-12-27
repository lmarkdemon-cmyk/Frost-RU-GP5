package ru.frost.remote;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import static ru.frost.remote.MainActivity.*;

/** The visible editor is a projection of the last verified preset snapshot. */
final class Board {
    final MainActivity a;
    final LinearLayout body;
    final boolean tight;
    final int columns;
    int d(float v){return a.dp(v);}
    Board(MainActivity a){
        this.a=a;body=a.body;
        android.content.res.Configuration conf=a.getResources().getConfiguration();
        tight=conf.screenWidthDp<345||conf.fontScale>1.2f;
        columns=conf.screenWidthDp>=620?4:tight?2:3;
    }
    int mix(int base,int color,int amount){
        float t=amount/100f;
        return Color.rgb(Math.round(Color.red(base)*(1-t)+Color.red(color)*t),
                Math.round(Color.green(base)*(1-t)+Color.green(color)*t),
                Math.round(Color.blue(base)*(1-t)+Color.blue(color)*t));
    }
    LinearLayout horizontal(){return a.box(0);}
    TextView txt(String s,int size,int color,boolean emphasis){return a.txt(s,size,color,emphasis);}
    void gap(LinearLayout p,int size){a.gap(p,size);}
    void rule(LinearLayout p){View v=new View(a);v.setBackgroundColor(LINE);p.addView(v,a.lp(-1,Math.max(1,d(.7f))));}
    void preset(){
        LinearLayout bar=horizontal(),pick=horizontal();pick.setMinimumHeight(d(48));
        int idx=a.presets.preset;
        boolean valid=!a.demo&&idx>=0&&idx<60;
        String number=valid?String.format(Locale.ROOT,"%02d",idx+1):a.demo?"FX":"—";
        TextView num=txt(number,16,ACC,true);num.setTypeface(Typeface.create("monospace",Typeface.BOLD));
        num.setGravity(Gravity.CENTER);num.setMinWidth(d(37));num.setMinHeight(d(34));num.setBackground(a.panel(0xff153243,9));
        pick.addView(num);gap(pick,10);
        String title=a.demo?a.demoTitle:valid&&a.presets.name.length()>0?a.presets.name:valid?"Пресет "+number:"Без пресета";
        TextView name=txt(title,tight?18:21,WHITE,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setLetterSpacing(-.02f);
        pick.addView(name,a.flex());
        ImageView arrow=new ImageView(a);arrow.setImageDrawable(new Glyph(a,"down",MUTED,18));pick.addView(arrow,a.lp(d(25),d(40)));
        pick.setContentDescription("Открыть пресеты. "+(valid?number+" ":"")+title);
        pick.setBackground(a.press(a.panel(Color.TRANSPARENT,10),10));
        pick.setOnClickListener(v->a.openPresets());pick.setFocusable(true);
        bar.addView(pick,a.flex());gap(bar,6);
        ImageButton save=a.icon(a.demo?"play":"save",a.demo?"Сцены":"Сохранить пресет",WHITE,v->a.ready(()->{
            if(a.demo)a.openScenes();else new Deck(a).quickSave();
        }));
        save.setBackground(a.press(a.frame(PANEL,12,LINE),12));bar.addView(save,a.lp(d(44),d(43)));
        body.addView(bar,a.fill());gap(body,9);
    }
    void chain(){
        LinearLayout heading=horizontal();
        TextView title=txt("Цепочка",15,WHITE,true);
        title.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,a.foldedChain?"down":"up",MUTED,17),null);
        title.setCompoundDrawablePadding(d(6));title.setMinHeight(d(44));title.setGravity(Gravity.CENTER_VERTICAL);
        title.setContentDescription(a.foldedChain?"Развернуть цепочку":"Свернуть цепочку");
        title.setBackground(a.press(a.panel(Color.TRANSPARENT,10),10));
        title.setOnClickListener(v->a.ready(()->{a.foldedChain=!a.foldedChain;a.render(true);}));
        heading.addView(title);heading.addView(a.marks.summary,a.flex());
        TextView ctl=txt("Порядок и CTL",12,ACC,true);ctl.setCompoundDrawablePadding(d(6));
        ctl.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,"arrows",ACC,16),null,null,null);
        ctl.setPadding(d(8),0,d(3),0);ctl.setMinHeight(d(43));ctl.setGravity(Gravity.CENTER);
        ctl.setBackground(a.press(a.panel(Color.TRANSPARENT,8),8));ctl.setOnClickListener(v->a.openChain());heading.addView(ctl);
        body.addView(heading,a.fill());
        int pos=0;
        for(int j=0;j<a.n;j++)if(a.order[j]==a.selected)pos=j;
        for(int j=0;!a.foldedChain&&j<a.n;j+=3){
            LinearLayout row=horizontal();
            for(int k=0;k<3;k++){
                int cursor=j+k,slot=a.order[cursor];
                if(k>0){
                    View cable=new View(a);cable.setBackgroundColor(0xff48576a);row.addView(cable,a.lp(d(7),d(1.5f)));
                }
                row.addView(block(cursor,slot),new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            }
            body.addView(row,a.fill());if(j+3<a.n)gap(body,6);
        }
        if(!a.foldedChain)gap(body,14);
        detail(pos);
    }
    View block(int pos,int slot){
        int id=a.type[slot];boolean pick=a.selected==slot,empty=id==255,on=!empty&&a.enabled[slot];
        JSONObject f=a.fx(id);
        int accent=empty?ACC:a.color(id), fg=on?accent:pick?WHITE:MUTED;
        String label=empty?"Добавить":f==null?"?":f.optString("short");
        LinearLayout card=a.box(1);
        card.setPadding(d(tight?7:10),d(7),d(tight?7:10),d(7));
        card.setMinimumHeight(d(54));card.setGravity(Gravity.CENTER_VERTICAL);
        int bg=pick?mix(PANEL,accent,16):on?mix(PANEL,accent,6):empty?0xff0f151e:PANEL;
        GradientDrawable shape=a.frame(bg,11,pick?accent:on?mix(LINE,accent,21):LINE);
        if(pick)shape.setStroke(d(1.6f),accent);
        else if(empty)shape.setStroke(Math.max(1,d(.8f)),0xff34404e,d(4),d(4));
        card.setBackground(a.press(shape,11));
        LinearLayout line=horizontal();
        TextView num=txt("0"+(pos+1),10,empty?0xff738397:fg,true);num.setLetterSpacing(.06f);
        line.addView(num);
        if(!empty){
            line.addView(a.marks.badge(slot,card,new Glyph(a,"fx"+(f==null?6:f.optInt("category")),fg,17)),
                    new LinearLayout.LayoutParams(0,d(16),1));
            gap(line,5);
            View led=new View(a);GradientDrawable bulb=a.panel(on?accent:Color.TRANSPARENT,8);
            if(!on)bulb.setStroke(d(1.2f),MUTED);led.setBackground(bulb);line.addView(led,a.lp(d(7),d(7)));
        }
        card.addView(line,a.fill());gap(card,3);
        TextView name=txt(empty?"＋":label,tight?11:13,on||pick?WHITE:MUTED,true);
        if(empty){
            name.setTextColor(pick?ACC:MUTED);name.setTextSize(17);
            name.setGravity(Gravity.CENTER);
        }
        if(!empty&&android.os.Build.VERSION.SDK_INT>=26){
            name.setAutoSizeTextTypeUniformWithConfiguration(9,tight?12:13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name,a.lp(-1,Math.max(d(19),Math.round(15*a.getResources().getDisplayMetrics().scaledDensity))));
        card.setSelected(pick);card.setContentDescription("Блок "+(pos+1)+", "+label+(empty?"":on?", включён":", выключен"));
        card.setFocusable(true);
        card.setOnClickListener(v->{
            if(a.busy||a.dragging)return;
            if(slot==a.selected&&empty&&a.editable){a.choose();return;}
            a.selected=slot;
            if(empty&&a.editable){
                if(a.demo)a.render(false);else a.selectEmpty=slot;
                if(a.demo){a.choose();return;}
            }
            if(a.demo)a.render(false);else a.sync();
        });
        return card;
    }
    void detail(int pos){
        LinearLayout panel=a.box(1);a.detail=panel;
        int id=a.type[a.selected];JSONObject fx=a.fx(id);int accent=fx==null?ACC:a.color(id);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{mix(PANEL,accent,6),PANEL,0xff111822});
        bg.setCornerRadius(d(17));bg.setStroke(d(1),mix(LINE,accent,12));panel.setBackground(bg);
        panel.setPadding(d(12),d(11),d(12),d(12));body.addView(panel,a.fill());
        LinearLayout head=horizontal(),titles=a.box(1);
        String category=fx==null?"Пустой блок":a.title(a.groups.optString(fx.optInt("category")));
        TextView group=txt("0"+(pos+1)+"   /   "+category,11,accent,true);group.setLetterSpacing(.035f);
        titles.addView(group);gap(titles,3);
        String name=a.fxName(id);
        if(name.contains(" · "))name=name.substring(0,name.indexOf(" · "));
        TextView effect=txt(name,17,WHITE,true);effect.setMaxLines(2);titles.addView(effect);
        head.addView(titles,a.flex());
        if(fx!=null){
            final int slot=a.selected;
            boolean on=a.enabled[slot];
            ImageButton replace=a.icon("arrows","Заменить "+name,WHITE,v->{if(!a.busy&&a.editable)a.choose();});
            replace.setEnabled(a.editable);head.addView(replace);
            gap(head,4);
            ImageButton power=a.icon("power",on?"Выключить эффект":"Включить эффект",on?DARK:MUTED,v->{
                if(slot==a.selected&&id==a.type[slot]&&!a.dragging)a.set(22,0,on?0:1);
            });
            power.setBackground(a.press(a.frame(on?accent:ROW,13,on?accent:LINE),13));
            power.setSelected(on);power.setEnabled(a.editable);head.addView(power,a.lp(d(44),d(44)));
        }
        panel.addView(head,a.fill());gap(panel,11);
        if(fx==null){
            TextView add=a.button("Добавить эффект",true,v->{if(a.editable&&!a.busy)a.choose();});
            add.setEnabled(a.editable);panel.addView(add,a.fill());return;
        }
        rule(panel);gap(panel,12);
        JSONArray params=fx.optJSONArray("params");List<Integer> knobs=new ArrayList<>(),options=new ArrayList<>();
        // HOLD/HIT is a gesture on the wire. A permanent ON/OFF control would
        // present a stale value and could interfere with a physical press.
        boolean lab=LabFx.isLab(id);
        if(lab)labPanel(panel,id,a.selected,accent);
        for(int i=lab?1:0;i<params.length();i++)(params.optJSONObject(i).optJSONArray("labels")==null?knobs:options).add(i);
        int perRow=columns;
        if(knobs.size()==4&&!tight){
            float room=d((a.getResources().getConfiguration().screenWidthDp-52)/4f-3);
            TextView test=txt("",13,WHITE,true);boolean fits=true;
            for(int index:knobs){
                JSONObject spec=params.optJSONObject(index);
                if(test.getPaint().measureText(a.title(spec.optString("name")))>room||
                    test.getPaint().measureText(a.format(spec,spec.optInt("min")))>room||
                    test.getPaint().measureText(a.format(spec,spec.optInt("max")))>room)fits=false;
            }
            if(fits)perRow=4;
        }
        for(int j=0;j<knobs.size();){
            int remaining=knobs.size()-j;
            int count=remaining==4&&perRow==3?2:Math.min(perRow,remaining);
            LinearLayout row=horizontal();row.setGravity(Gravity.TOP);
            for(int k=0;k<count;k++){
                int index=knobs.get(j++);JSONObject spec=params.optJSONObject(index);
                LinearLayout cell=a.box(1);cell.setGravity(Gravity.CENTER_HORIZONTAL);
                TextView readout=txt("",13,accent,true);readout.setGravity(Gravity.CENTER);
                Dial knob=new Dial(a,index,spec,readout,accent);
                TextView label=txt(knob.label,12,WHITE,false);
                label.setGravity(Gravity.CENTER);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                readout.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(label,a.fill());gap(cell,3);cell.addView(knob,a.lp(-1,d(count==4?69:76)));
                cell.addView(readout,a.fill());cell.setOnClickListener(v->knob.open());
                row.addView(cell,a.flex());
            }
            panel.addView(row,a.fill());if(j<knobs.size())gap(panel,16);
        }
        for(int index:options)option(index,params.optJSONObject(index),panel,accent);
        if(id==3&&!a.demo){
            gap(panel,10);panel.addView(a.button("Выбрать кабинет IR",false,v->a.ready(()->new Vault(a).cabinet(a.selected))),a.fill());
        }
        gap(body,10);
        final int slot=a.selected;
        int tint=a.editable?0xffff999e:MUTED;
        TextView remove=a.button("Удалить эффект",false,v->{
            if(a.detail==panel&&slot==a.selected&&id==a.type[slot])a.confirm(255);
        });
        remove.setTextColor(tint);remove.setMinHeight(d(48));
        remove.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,"trash",tint,20),null,null,null);
        remove.setPadding(d(16),d(10),d(36),d(10));
        remove.setBackground(a.press(a.frame(0xff20171d,12,0xff583039),12));
        remove.setEnabled(a.editable);body.addView(remove,a.fill());
        if(!knobs.isEmpty()){
            gap(body,10);
            TextView hint=txt("Потяни ручку для настройки или нажми для точной регулировки.",12,MUTED,false);
            hint.setGravity(Gravity.CENTER);body.addView(hint,a.fill());
        }
    }
    void labPanel(LinearLayout panel,int id,int slot,int accent){
        final PresetSync owner=a.presets;
        final PresetSync.Snapshot shown=owner.shown;
        int[] values=a.values[slot];
        boolean pulse=LabFx.canPulse(id,values);
        String note=LabFx.hint(id,values);
        if(a.demo)note+=" В деморежиме звука нет.";
        else if(!a.enabled[slot])note+=" Включи блок кнопкой питания.";
        else if(!a.editable)note+=" Выйди из меню GP‑5.";
        else if(values[0]!=0)note+=" Дождись отпускания кнопки.";
        else if(!pulse)note+=" Для запуска с телефона выбери «Один проход».";
        TextView hint=txt(note,13,WHITE,false);hint.setLineSpacing(d(2),1);
        panel.addView(hint,a.fill());gap(panel,7);
        if(!a.demo&&owner.fx134()&&shown!=null&&a.editable&&a.enabled[slot]&&pulse){
            String warning="Сначала убавь громкость. GP‑5 может пометить пресет как изменённый.";
            panel.addView(txt(warning,12,AMBER,false),a.fill());gap(panel,7);
            TextView play=a.button("Запустить один раз на GP‑5",false,v->a.ready(()->{
                if(!a.foreground||a.demo||a.link==null||!a.editable||a.detail!=panel||
                   !v.isAttachedToWindow()||owner!=a.presets||!a.sameView(shown)||
                   slot!=a.selected||id!=a.type[slot]||!a.enabled[slot]||
                   !LabFx.canPulse(id,a.values[slot]))return;
                // R21.1 lab_service clears p0 itself after the DSP ACK. A
                // delayed phone key-up could target a different preset.
                a.set(21,0,1);
            }));
            play.setMinHeight(d(48));play.setTextColor(accent);
            play.setContentDescription(play.getText()+". "+warning);
            panel.addView(play,a.fill());gap(panel,8);
        }
        TextView group=txt("Для CTL назначь только этот блок в разделе «Порядок и CTL».",12,MUTED,false);
        panel.addView(group,a.fill());gap(panel,14);
    }
    void option(int index,JSONObject p,LinearLayout panel,int accent){
        int lo=p.optInt("min"),slot=a.selected,val=a.values[slot][index];
        int id=a.type[slot];
        PresetSync.Snapshot snapshot=a.presets.shown;
        LinearLayout line=horizontal();line.setMinimumHeight(d(48));
        String raw=p.optString("name");
        TextView key=txt(LabFx.title(id,raw,a.title(raw)),14,WHITE,false);
        line.addView(key,a.flex());gap(line,5);
        JSONArray labels=p.optJSONArray("labels");String[] list=new String[labels.length()];
        for(int i=0;i<list.length;i++){
            String choice=labels.optString(i);list[i]=LabFx.title(id,choice,a.title(choice));
        }
        TextView formatted=txt(val>=lo&&val-lo<list.length?list[val-lo]:a.format(p,val),14,accent,true);
        formatted.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,"down",accent,17),null);
        formatted.setCompoundDrawablePadding(d(5));formatted.setMaxWidth(d(158));line.addView(formatted);
        line.setBackground(a.press(a.panel(Color.TRANSPARENT,9),9));line.setFocusable(true);
        line.setContentDescription(key.getText()+", "+formatted.getText());
        line.setOnClickListener(v->{
            if(!a.busy&&a.editable)a.prompt=new AlertDialog.Builder(a).setTitle(key.getText()).setSingleChoiceItems(list,val-lo,(dialog,j)->{
                dialog.dismiss();if(j+lo!=val&&slot==a.selected&&a.sameView(snapshot))a.set(21,index,j+lo);
            }).show();
        });
        panel.addView(line,a.fill());
    }
}
