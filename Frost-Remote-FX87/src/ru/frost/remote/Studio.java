package ru.frost.remote;
import android.app.*;
import android.content.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.R8.*;
import static ru.frost.remote.Wire.u;

/** One request at a time, shared by the chain, browser and storage pages. */
class Studio extends Extras {
    interface Reply {void got(byte[] v);}
    interface Choice {void pick(int value);}
    interface Label {void accept(String value);}
    interface Read {void got(Block block);}
    Reply response;
    int waiting;
    State state;
    String progress="";
    Studio(MainActivity a){super(a);}
    void start(String title,Runnable fn){
        open(title);
        if(a.demo){state=new State(new byte[]{126,54,1,8,0,0,0,0,0,0,0,0,0,-1,-1,-1,-1,-1,-1,-1,-1,-1,0,0,0,0,1,15,0});fn.run();}
        else status(true,fn);
    }
    void status(boolean same,Runnable fn){
        say("Сверяю состояние FX87…",MUTED);
        request(b->{
            state=new State(b);
            if(same&&!state.matches(a.presets)){stale();return;}
            fn.run();
        },126,54);
    }
    void stale(){a.toast("Пресет или цепочка изменились. Данные обновлены, повтори действие.");finishPage();}
    void finishPage(){close();if(a.link!=null&&!a.tunerPage)a.sync();}
    void clear(){
        response=null;
        if(dialog!=null)dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.clear();
    }
    void page(){content.removeAllViews();footer.removeAllViews();scroll.scrollTo(0,0);}
    void tip(String s){content.addView(a.txt(s,14,MUTED,false),a.fill());a.gap(content,9);}
    void item(String s,Runnable fn){
        content.addView(a.button(s,false,v->{if(!pending)fn.run();}),a.fill());a.gap(content,7);
    }
    void pairButtons(String left,Runnable first,String right,Runnable second){
        LinearLayout l=a.box(0);
        l.addView(a.button(left,false,v->{if(!pending)first.run();}),a.flex());a.gap(l,7);
        l.addView(a.button(right,false,v->{if(!pending)second.run();}),a.flex());content.addView(l,a.fill());a.gap(content,8);
    }
    void menu(String title,String[] items,Choice select){
        prompt=new AlertDialog.Builder(a).setTitle(title).setItems(items,(d,i)->{if(a.extra==this&&!pending)select.pick(i);})
            .setNegativeButton("Отмена",null).show();
    }
    void label(String title,String initial,Label fn){
        EditText field=new EditText(a);field.setSingleLine(true);field.setText(initial);field.selectAll();
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        prompt=new AlertDialog.Builder(a).setTitle(title).setView(field).setMessage("До 16 символов латиницей")
            .setPositiveButton("Продолжить",null).setNegativeButton("Отмена",null).show();
        AlertDialog local=prompt;
        local.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String s=field.getText().toString().trim();
            try{name(s);}catch(IllegalArgumentException ex){field.setError(ex.getMessage());return;}
            local.dismiss();if(a.extra==this&&!pending)fn.accept(s);
        });
    }
    void request(Reply cb,int... q){
        if(a.extra!=this)return;
        if(a.demo){a.toast("В деморежиме команды на GP-5 не отправляются.");return;}
        if(response!=null){error("Дождись ответа педали.");return;}
        response=cb;waiting=q[1];send(q);
    }
    @Override void missed(int cmd){
        if(response==null){super.missed(cmd);return;}
        response=null;
        error(cmd==54?"Для этой функции нужна FX87 RU R8. Проверь версию и связь.":"Нет подтверждения. Закрой окно и перечитай данные.");
    }
    @Override void error(String s){response=null;super.error(progress+s);}
    @Override void reply(byte[] v){
        Reply cb=response;response=null;lock(false);
        if(cb==null||u(v[1])!=waiting){error("Неожиданный ответ GP-5.");return;}
        if(v[2]!=1){
            if(waiting==54)error("Обнови контроллер GP-5 до FX87 RU R8.");
            else if(v[2]==3&&waiting==55)stale();
            else error(v[2]==5?"Неверная структура данных. Запись отклонена.":reason(u(v[2])));
            return;
        }
        try{cb.got(v);}catch(IllegalArgumentException|IndexOutOfBoundsException ex){error("Проверка ответа не прошла. Перечитай данные.");}
    }
    void later(int ms,Runnable job){
        lock(true);
        a.main.postDelayed(()->{if(a.extra==this){lock(false);job.run();}},ms);
    }
    void done(String msg){a.toast(msg);finishPage();}
    void change(int[] q){request(v->later(260,()->done("Команда принята. Для сохранения запиши пресет.")),q);}
    void readBlock(int id,Read cb){readPart(new Block(id),cb);}
    void readPart(Block b,Read cb){
        request(v->{if(b.accept(v))cb.got(b);else readPart(b,cb);},b.ask());
    }
    void writeBlock(Block b,byte[] data,Runnable after){
        if(b.exists&&Arrays.equals(b.data,data)){after.run();return;}
        int token=1+new Random().nextInt(255);
        try{
            request(v->{require(v.length==4&&u(v[3])==token);chunk(b,data,token,0,after);},b.begin(token,data));
        }catch(IllegalArgumentException e){error("Содержимое группы не прошло проверку. Запись отменена.");}
    }
    void chunk(Block b,byte[] data,int t,int off,Runnable after){
        say(progress+"Запись "+(off*100/data.length)+" %   ·   оставь приложение открытым",ACC);
        if(off==data.length){
            request(v->{
                require(v.length==4&&u(v[3])==t);
                say(progress+"Сверяю с памятью GP-5…",ACC);
                readBlock(b.id,x->{require(x.exists&&Arrays.equals(x.data,data));after.run();});
            },126,61,t);return;
        }
        int end=Math.min(data.length,off+48);
        request(v->{require(v.length==6&&u(v[3])==t&&R8.pair(v,4)==end);chunk(b,data,t,end,after);},
            join(new int[]{126,60,t,off&255,off>>>8},Arrays.copyOfRange(data,off,end)));
    }
    void applyCab(int slot,int cab,int crc){
        status(true,()->{
            int old=state.cab[slot];
            if(old>42){stale();return;}
            confirm(cab==0?"Вернуть встроенный кабинет?":"Выбрать IR "+num(cab)+"?",
                "Изменится текущий пресет. Для сохранения запиши его в память.","Выбрать",()->{
                    request(r->later(220,()->checkCab(slot,cab,12)),append(state.op(4,slot,cab,old),crc));
                });
        });
    }
    void checkCab(int slot,int cab,int retries){
        request(r->{
            require(r.length==25&&u(r[3])==slot);
            if(r[5]!=0&&retries>0){later(240,()->checkCab(slot,cab,retries-1));return;}
            if(u(r[4])!=cab||r[5]!=0||r[6]!=0||r[7]==0){error("Педаль не подтвердила выбор кабинета.");return;}
            a.selected=slot;done("IR "+num(cab)+" выбран."+(r[24]!=0?" Включён общий обход IR.":""));
        },126,25,slot);
    }
}
