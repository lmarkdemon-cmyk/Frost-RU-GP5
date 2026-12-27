package ru.frost.remote;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.text.InputFilter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.Wire.u;

final class Library extends Studio implements LocalConverter.Events {
    static final int PICK=301;
    Uri uri;String ext,label;
    LocalConverter converter;
    int kind=1,slot=1,offset,token,expected,target=-1;
    boolean verifying;
    byte[] record,meta;
    CheckBox full;EditText name;TextView slotText;ProgressBar bar;
    CabinetBank bank;
    boolean inBank;
    int model=-1,bankScroll;
    R8.Entry[] directory;
    Library(MainActivity a){super(a);}
    static boolean hasBank(MainActivity a){
        try(InputStream in=a.getAssets().open(CabinetBank.FILE)){return true;}
        catch(IOException absent){return false;}
    }
    void show(){
        open("NAM и IR");
        start();
    }
    void showBank(){open("NAM и IR");collection();}
    @Override void closePage(){
        if(pending)return;
        if(model>=0){collection();return;}
        if(inBank){start();return;}
        super.closePage();
    }
    void resetBank(){
        model=-1;slot=1;kind=2;record=meta=null;directory=null;
        slotText=null;bar=null;label=null;uri=null;verifying=false;
    }
    void start(){
        page();resetBank();inBank=false;bankScroll=0;
        say(a.demo?"Демо · Без записи на педаль":"Подготовка файлов на телефоне",MUTED);
        if(hasBank(a)){
            content.addView(CabinetViews.card(a,-1,v->{if(!pending)collection();}),a.fill());
        }
        section("УСИЛИТЕЛЬ  ·  NAM");
        note("Модели NAM A2 WaveNet преобразуются в формат Frost. Звучание может отличаться от оригинала. Готовые .fcm загружаются напрямую.");
        section("КАБИНЕТ  ·  IR");
        note("Выбери импульс WAV до 10 секунд. Приложение приведёт его к 512 отсчётам.");
        section("ПАМЯТЬ ПЕДАЛИ");
        note("63 ячейки усилителей и 42 кабинета. Встроенные модели 00 защищены.");
        if(!a.demo){
            a.gap(content,12);btn("Обзор, экспорт и удаление",()->{close();new Vault(a).home();});
            btn("Посмотреть усилители",()->browse(1));btn("Посмотреть кабинеты",()->browse(2));
        }
        action("Выбрать файл на телефоне",true,this::pick);
    }
    void collection(){
        if(pending)return;
        if(bank==null){
            try(InputStream in=a.getAssets().open(CabinetBank.FILE)){bank=new CabinetBank(in);}
            catch(IOException ex){start();say("Не удалось проверить коллекцию IR-2.",AMBER);return;}
        }
        page();resetBank();inBank=true;
        say("Celestion  ·  IR-2   /   9 кабинетов",ACC);
        for(int i=0;i<CabinetBank.models.length;i++){
            final int id=i;
            content.addView(CabinetViews.card(a,id,v->{
                if(!pending){bankScroll=scroll.getScrollY();chooseModel(id);}
            }),a.fill());
            a.gap(content,6);
        }
        scroll.post(()->{if(inBank&&model<0)scroll.scrollTo(0,bankScroll);});
    }
    void chooseModel(int id){
        model=id;kind=2;label=CabinetBank.models[id].key;record=bank.records[id];
        page();details();
        if(a.demo){
            say("Celestion  ·  IR-2   /   Демо",ACC);
            tip("Подключи GP-5, чтобы записать этот кабинет в память педали.");
            action("Все кабинеты IR-2",false,this::collection);return;
        }
        readDirectory(2,1,new R8.Entry[42],list->{
            directory=list;
            int pick=CabinetBank.preferred(list,record);
            if(pick!=0){slot=pick;lookup();return;}
            // Never preselect an occupied slot for replacement when the bank is full.
            say("Все 42 ячейки заняты",AMBER);
            tip("Выбери, какой кабинет заменить. Перед записью появится подтверждение.");
            action("Выбрать ячейку",true,this::selectSlot);
            action("Все кабинеты IR-2",false,this::collection);
        });
    }
    void details(){
        CabinetBank.Model m=CabinetBank.models[model];
        content.addView(CabinetViews.card(a,model,null),a.fill());a.gap(content,10);
        tip("Микрофон   ·   "+m.mic);
        section("АЧХ   ·   дБ / Гц");
        content.addView(new CabinetViews.Graph(a,record,CabinetViews.COLORS[model]),a.lp(-1,a.dp(146)));
        a.gap(content,9);tip("Пик принят за 0 дБ   ·   512 отсчётов");
        tip("Имя на педали   ·   "+label);
    }
    void note(String text){content.addView(a.txt(text,15,MUTED,false),a.fill());a.gap(content,10);}
    void btn(String title,Runnable fn){content.addView(a.button(title,false,x->fn.run()),a.fill());a.gap(content,9);}
    void browse(int k){kind=k;slot=1;record=null;lookup();}
    void pick(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try{a.startActivityForResult(i,PICK);}catch(ActivityNotFoundException ex){error("На телефоне нет приложения для выбора файла.");}
    }
    void picked(Uri data){
        if(data==null||!"content".equals(data.getScheme())){error("Выбери файл через системное меню.");return;}
        String title=data.getLastPathSegment();
        try(Cursor c=a.getContentResolver().query(data,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))title=c.getString(0);
        }catch(RuntimeException ignored){}
        if(title==null)title="";
        int dot=title.lastIndexOf('.');
        String suffix=dot>0?title.substring(dot+1).toLowerCase(Locale.ROOT):"";
        if(!suffix.matches("nam|wav|fcm")){error("Поддерживаются файлы .nam, .fcm и .wav.");return;}
        uri=data;ext=suffix;kind=ext.equals("wav")?2:1;slot=1;record=meta=null;
        content.removeAllViews();footer.removeAllViews();scroll.scrollTo(0,0);
        say("До подтверждения файл останется на телефоне.",MUTED);
        section(kind==2?"ИМПУЛЬС КАБИНЕТА":"МОДЕЛЬ УСИЛИТЕЛЯ");note(title);
        name=new EditText(a);name.setTextColor(WHITE);name.setHint("Имя в GP-5");name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(15)});
        String clean=title.substring(0,dot).replaceAll("[^A-Za-z0-9 ._-]","").trim();
        name.setText(clean.isEmpty()?kind==1?"AMP":"CAB":clean);
        content.addView(name,a.fill());note("Имя в GP-5 · до 15 символов латиницей.");
        full=null;
        if(ext.equals("nam")){
            full=new CheckBox(a);full.setText("Полный расчёт · 1500 шагов");full.setTextColor(WHITE);content.addView(full,a.fill());
            note("Быстрый режим использует 120 шагов. Полный точнее подбирает коэффициенты и может занять десятки минут. Оставь приложение открытым. «Назад» отменит расчёт.");
        }
        bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);content.addView(bar,a.fill());
        action("Подготовить файл",true,this::convert);action("Выбрать другой файл",false,this::pick);
    }
    void keep(boolean on){
        if(on)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void convert(){
        label=name.getText().toString().trim();
        if(converter!=null)return;
        if(!label.matches("[A-Za-z0-9 ._-]{1,15}")){error("Допустимы латинские буквы, цифры, пробел, точка, _ и дефис.");return;}
        name.clearFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        enable(footer,false);name.setEnabled(false);keep(true);say("Подготавливаю файл…",ACC);
        converter=new LocalConverter(a,this);if(full!=null)full.setEnabled(false);converter.start(uri,ext,label,full!=null&&full.isChecked());
    }
    @Override void clear(){if(converter!=null){converter.stop();converter=null;}super.clear();}
    @Override public void progress(int value){bar.setProgress(value);say("Преобразую NAM  ·  "+value+" %",ACC);}
    @Override public void done(byte[] r,String err){
        converter.stop();converter=null;keep(false);lock(false);
        if(err==null&&kind==1&&r!=null&&!RemoteWire.modelUsable(r)){
            error("Некорректная модель усилителя. Повтори конвертацию исходного NAM.");return;
        }
        if(err!=null||r==null||r.length!=(kind==1?400:1048)||!RemoteWire.goodCRC(r,0)){error(err!=null?err:"Не прошла проверка файла.");return;}
        record=r;bar.setProgress(100);
        if(a.demo){say("Проверено · "+r.length+" байт. Демо без записи.",ACC);footer.removeAllViews();action("Другой файл",false,this::pick);return;}
        lookup();
    }
    String tag(){return (kind==1?"NAM ":"IR ")+String.format(Locale.ROOT,"%02d",slot);}
    void lookup(){
        if(a.demo||pending||slot<1||slot>(kind==1?63:42))return;
        verifying=false;meta=null;say("Проверяю "+tag()+"…",MUTED);send(126,50,kind,slot);
    }
    void selectSlot(){
        int n=kind==1?63:42;
        String[] opts=new String[n];for(int j=0;j<n;j++)opts[j]=directory==null?R8.num(j+1):directory[j].title();
        prompt=new AlertDialog.Builder(a).setTitle("Ячейка "+(kind==1?"NAM":"IR")).setSingleChoiceItems(opts,meta==null?-1:slot-1,(d,i)->{
            d.dismiss();if(a.extra!=this||pending)return;slot=i+1;lookup();
        }).setNegativeButton("Отмена",null).show();
    }
    String oldName(){
        int end=10;while(end<26&&meta[end]!=0)end++;
        String old=new String(meta,10,end-10,StandardCharsets.US_ASCII).trim();return old.isEmpty()?"Без имени":old;
    }
    void showSlot(){
        page();
        boolean used=meta[5]!=0;
        boolean same=model>=0&&RemoteWire.matches(meta,record);
        if(directory!=null)directory[slot-1]=new R8.Entry(slot,meta,5);
        say(same?"Уже в памяти   ·   "+tag():used?"Ячейка занята":"Свободная ячейка",used&&!same?AMBER:ACC);
        if(model>=0)details();
        section("ЯЧЕЙКА НА GP-5");
        LinearLayout row=a.box(0);row.addView(a.button("−",false,x->{if(slot>1){slot--;lookup();}}));
        a.gap(row,8);slotText=a.button(tag()+"   ▾",false,x->selectSlot());row.addView(slotText,a.flex());a.gap(row,8);
        row.addView(a.button("+",false,x->{if(slot<(kind==1?63:42)){slot++;lookup();}}));content.addView(row,a.fill());
        a.gap(content,16);content.addView(a.txt(used?oldName():"Свободно",23,WHITE,true));
        if(record!=null&&!same){
            if(model<0){section("С ТЕЛЕФОНА");note(label+"  ·  "+record.length+" байт");}
            if(used)note("После замены изменится звук всех пресетов, использующих эту ячейку.");
            bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(record.length);content.addView(bar,a.fill());
            action(used?"Заменить в "+tag():"Записать в "+tag(),true,this::write);
        }else{
            if(used){
                section("ПРИМЕНИТЬ В ЦЕПОЧКЕ");boolean found=false;
                for(int j=0;j<a.n;j++){
                    int slotId=a.order[j];
                    if(a.type[slotId]==(kind==1?33:3)){found=true;btn("Выбрать в блоке "+(j+1),()->apply(slotId));}
                }
                if(!found)note("Добавь блок "+(kind==1?"NAM":"IR")+" в цепочку и вернись сюда для выбора.");
            }
            if(model<0)btn(kind==1?"К кабинетам IR":"К усилителям NAM",()->browse(3-kind));
        }
        if(model>=0)action("Все кабинеты IR-2",false,this::collection);
        else action("Выбрать другой файл",false,this::pick);
    }
    void apply(int block){
        if(meta==null||meta[5]!=1||u(meta[3])!=kind||u(meta[4])!=slot){lookup();return;}
        if(kind==2){
            applyCab(block,slot,R8.word(meta,6));return;
        }
        target=block;
        confirm("Выбрать "+tag()+"?","Звук изменится сразу. Для сохранения открой «Пресеты».","Выбрать",()->{
            send(a.presets.edit(126,21,block,0,slot,0));
        });
    }
    void write(){
        if(a.demo||pending||record==null)return;
        if(meta==null||u(meta[3])!=kind||u(meta[4])!=slot||slot<1||slot>(kind==1?63:42)){lookup();return;}
        if(model>=0&&RemoteWire.matches(meta,record)){showSlot();return;}
        if(record.length!=(kind==2?1048:400)||!RemoteWire.goodCRC(record,0)){error("Повреждены данные файла.");return;}
        boolean used=meta[5]!=0;
        confirm(used?"Заменить «"+oldName()+"»?":"Записать в "+tag()+"?",label+" → "+tag()+(used?"\nСтарый файл будет заменён во всех пресетах.":"")+"\nНе отключай питание до проверки.",used?"Заменить":"Записать",()->{
            token=1+new Random().nextInt(255);offset=0;keep(true);bar.setProgress(0);
            say("Начинаю передачу…",MUTED);send(RemoteWire.begin(meta,token));
        });
    }
    void next(){
        bar.setProgress(offset);
        if(offset==record.length){say("Сохраняю в GP-5…",ACC);send(126,53,token);return;}
        say("Передача  ·  "+offset*100/record.length+" %",ACC);
        int[] q=RemoteWire.chunk(record,offset,token);expected=offset+q.length-5;send(q);
    }
    @Override void error(String s){
        keep(false);super.error(s);
        if(model>=0){
            page();details();
            if(!a.demo){
                if(directory==null)action("Прочитать ячейки",true,()->chooseModel(model));
                else action("Проверить ячейку",true,this::lookup);
            }
            action("Все кабинеты IR-2",false,this::collection);return;
        }
        if(meta==null&&record==null&&slotText!=null&&!a.demo&&uri==null){
            content.removeAllViews();footer.removeAllViews();action("Повторить запрос",true,this::lookup);action("Другой файл",false,this::pick);
        }
        if(record!=null&&converter==null&&!a.demo){
            footer.removeAllViews();action("Проверить ячейку",true,this::lookup);action("Другой файл",false,this::pick);
        }
    }
    @Override void reply(byte[] b){
        if(response!=null){super.reply(b);return;}
        int cmd=u(b[1]);lock(false);
        if(b[2]!=1){error(reason(u(b[2])));return;}
        if(cmd==21||cmd==26){
            a.selected=target;close();a.toast("Педаль приняла выбор. Сохрани звук в разделе «Пресеты».");a.sync();return;
        }
        if(cmd==50){
            if(b.length!=26||u(b[3])!=kind||u(b[4])!=slot||u(b[5])>1){error("Неверный ответ о ячейке.");return;}
            meta=b;
            if(verifying){
                verifying=false;keep(false);
                if(!RemoteWire.matches(b,record)){error("Запись не подтверждена. Проверь ячейку.");return;}
                if(model<0)record=null;
                showSlot();say("Записано и проверено  ·  "+tag(),ACC);
            }else showSlot();
            return;
        }
        if(b.length<4||u(b[3])!=token){error("Передача прервана. Проверь ячейку.");return;}
        if(cmd==51){next();return;}
        if(cmd==52){
            if(b.length!=6||Wire.i16(b,4)!=expected){error("Неверный номер блока. Передача остановлена.");return;}
            offset=expected;next();return;
        }
        if(cmd==53){verifying=true;say("Проверяю запись…",ACC);send(126,50,kind,slot);}
    }
}
