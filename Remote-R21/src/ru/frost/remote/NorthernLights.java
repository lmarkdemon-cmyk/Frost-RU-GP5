package ru.frost.remote;

import java.io.DataInputStream;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
import static ru.frost.remote.R8.*;
import static ru.frost.remote.Wire.u;
import static ru.frost.remote.MainActivity.*;

/** Nine self-contained reference sounds. Never send a demo to the device. */
final class NorthernLights extends Studio {
    private static final String[] style={
        "Три новых эффекта","Арпеджио и эхо","Британский кранч и сэмпл",
        "Тёплый эмбиент","Чистый фанк","Кранч","Тяжёлый рифф","Соло","Эмбиент с октавой"};
    private static final String[] play={
        "Сыграй одну ноту и удерживай CTL. Кнопка A переключает арпеджио, а C перебирает шесть сэмплов.",
        "Сыграй ноту и коротко нажми CTL. Синтезатор запомнит высоту и сыграет восемь шагов пентатоники.",
        "В паузе между риффами нажми CTL для короткого сэмпла или B для синтезированного раската.",
        "Дай аккорду нарасти. Чтобы вернулась чёткая атака, нажми A. Кнопка C управляет гранулярным эхом.",
        "Для перехода от коротких приглушённых аккордов к открытому перебору нажми CTL.",
        "Включи перегруз и ленточное эхо одним нажатием CTL. Попробуй тремоло на B.",
        "Нажми CTL, чтобы добавить 2 дБ и короткое эхо для соло.",
        "Перед быстрым пассажем нажми CTL, чтобы убрать эхо и реверберацию.",
        "Сыграй высокий флажолет и дай верхней октаве раскрыться. Кнопка A смягчает атаку, D управляет октавой."};
    private final Block bank=new Block(4,V4_FX134);
    private final Block defaults=new Block(V4_FX134.global,V4_FX134);
    NorthernLights(MainActivity a){super(a);}
    void show(){
        if(!a.demo||a.link!=null)return;
        try(DataInputStream in=new DataInputStream(a.getAssets().open("northern-lights.bin"))){
            in.readFully(bank.data);require(in.read()==-1);
            bank.offset=bank.data.length;bank.exists=true;
            storage.validate(bank.id,bank.data);
        }catch(IOException|IllegalArgumentException ex){a.toast("Не удалось прочитать демобанк.");return;}
        open("Северное сияние");
        say("Демо  ·  9 пресетов  ·  без звука",ACC);
        tip("Выбери пресет, чтобы посмотреть настройки и кнопки. Для эмбиента начни с №45.");
        for(int j=0;j<9;j++){
            final int i=j;
            String name=text(bank.data,i*436+4);
            content.addView(listButton((i+37)+"    "+name+"\n"+style[i],a.demoTitle.equals((i+37)+"   "+name),"right",()->preview(i)),a.fill());
            a.gap(content,6);
        }
        item("Исходная демо-цепочка",()->{close();if(a.demo&&a.link==null)a.demo();});
    }
    private String members(CpGroups group,int mask){
        StringBuilder names=new StringBuilder();
        for(int i:group.order)if((mask&(1<<i))!=0){
            if(names.length()>0)names.append(" + ");
            names.append(a.fx(group.type[i]).optString("short"));
        }
        return names.length()==0?"—":names.toString();
    }
    private void preview(int i){
        if(!a.demo||a.link!=null||a.extra!=this)return;
        CpGroups p=new CpGroups(bank,36+i,defaults);
        int ctl=pair(bank.data,p.base+30);
        StringBuilder desc=new StringBuilder(play[i]).append("\n\nCTL     ").append(members(p,ctl));
        for(int k=0;k<4;k++)desc.append("\n").append("ABCD".charAt(k)).append("          ").append(members(p,p.masks[k]));
        desc.append("\n\nЗаменит только цепочку на экране деморежима.");
        confirm(p.title,desc.toString(),"Открыть в демо",()->{
            if(!a.demo||a.link!=null||a.extra!=this)return;
            for(int k=0;k<9;k++){
                int at=p.base+32+k*44,t=p.type[k];
                a.defaults(k,t);a.order[k]=p.order[k];a.enabled[k]=bank.data[at+1]!=0;
                if(t==255)continue;
                JSONArray params=a.fx(t).optJSONArray("params");
                for(int j=0;j<u(bank.data[at+3]);j++){
                    JSONObject q=params.optJSONObject(j);
                    // The built-in IR level is linear 0..2 in FPST. Other models here store display units.
                    float value=Float.intBitsToFloat(word(bank.data,at+4+j*4));
                    a.values[k][j]=Math.round(value*(t==3&&j==0?50:q.optInt("scale",1)));
                }
            }
            a.demoTitle=p.title;a.demoCtl=ctl;a.selected=i==1?3:i==8?6:0;
            a.foldedChain=false;a.selectEmpty=-1;
            close();a.render(true);
        });
    }
}
