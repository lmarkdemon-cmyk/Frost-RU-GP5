package ru.frost.remote;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.text.*;
import java.util.*;
import org.json.*;
import static ru.frost.remote.MainActivity.*;
import static ru.frost.remote.R8.*;
import static ru.frost.remote.Wire.u;

/** Typed asset exports, set list and Frost storage-3 and storage-4 archives. */
final class Vault extends Studio {
    static final int EXPORT=380, IMPORT=381;
    byte[] outgoing;
    boolean stop;
    View cancelRead;
    @Override void lock(boolean on){
        super.lock(on);
        if(cancelRead!=null)cancelRead.setEnabled(!stop);
    }
    void stopScan(){
        stop=false;cancelRead=null;awake(false);hub();
    }
    @Override void readPart(Block b,Read cb){
        if(stop&&cancelRead!=null){stopScan();return;}
        super.readPart(b,cb);
    }
    Vault(MainActivity a){super(a);}
    void cabinet(int slot){
        start("Кабинет IR",()->request(b->{
            require(b.length==25&&u(b[3])==slot&&u(b[4])==state.cab[slot]);
            String name=b[4]==0?"Встроенный":text(b,8);
            say("IR "+num(u(b[4]))+"   ·   "+name,ACC);
            if(b[24]!=0)tip("Включён общий обход кабинетов.");
            if(b[5]!=0||b[6]!=0||b[7]==0)tip("Кабинет занят или недоступен. Проверь ячейку.");
            item("Вернуть встроенный IR 00",()->applyCab(slot,0,0));
            item("Все кабинеты",()->browse(2));
            if(Library.hasBank(a))item("Celestion  ·  IR-2",()->{close();new Library(a).showBank();});
        },126,25,slot));
    }
    void home(){
        start("Память GP-5",this::hub);
    }
    void chocolateCtl(){chocolateCtl(-1);}
    void chocolateCtl(int id){new CpEditor(a).show(id);}
    void hub(){
        page();progress="";say("GP-5   ·   "+a.presets.label(),ACC);
        if(!a.demo&&a.presets.fx134()){
            section("УПРАВЛЕНИЕ ПРЕСЕТОМ");
            item("Chocolate Plus   ·   CTL A–D",()->{close();chocolateCtl();});
        }
        section("БИБЛИОТЕКА");
        pairButtons("63 модели NAM",()->browse(1),"42 кабинета IR",()->browse(2));
        item("Загрузить NAM, FCM или WAV",()->{close();new Library(a).show();});
        item("Сет-лист",this::setlist);
        section("РЕЗЕРВНАЯ КОПИЯ");
        tip("В копию входят сохранённые пресеты, настройки, сет-лист, NAM и IR. Несохранённые правки и раскладки телефона в неё не входят.");
        item("Сохранить .frostbackup",()->scan(all->export("GP5-"+stamp()+".frostbackup",archive(all))));
        item("Восстановить из файла…",()->document(false,""));
        item("Копии перед восстановлением",this::previous);
        tip("При передаче оставь приложение открытым. Не переключай пресеты и не редактируй педаль с другого устройства.");
    }
    static String stamp(){return new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date());}
    void awake(boolean on){
        if(on)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override void error(String s){
        cancelRead=null;stop=false;awake(false);super.error(s);
        footer.removeAllViews();action("Вернуться к памяти",false,this::hub);
    }
    void browse(int kind){
        page();
        readDirectory(kind,1,new Entry[kind==1?63:42],list->{
            page();int used=0;for(Entry e:list)if(e.used)used++;
            say((kind==1?"NAM":"IR")+"   ·   занято "+used+" из "+list.length,ACC);
            item("00   ·   Встроенный",()->assign(kind,0,0));
            for(Entry e:list){
                String s=num(e.id)+"   ·   "+(e.used?e.name:"Свободно");
                if(e.used)item(s,()->asset(kind,e));
                else{content.addView(a.txt(s,14,MUTED,false));a.gap(content,8);}
            }
            action("В память GP-5",false,this::hub);
        });
    }
    void assign(int kind,int id,int crc){
        ArrayList<Integer> slots=new ArrayList<>();ArrayList<String> titles=new ArrayList<>();
        for(int i=0;i<a.n;i++){
            int s=a.order[i];
            if(a.type[s]==(kind==1?33:3)){
                slots.add(s);titles.add("Блок "+(i+1)+(kind==2?"  ·  сейчас IR "+num(state.cab[s]):""));
            }
        }
        if(slots.isEmpty()){a.toast("Сначала добавь блок "+(kind==1?"NAM":"IR")+" в цепочку.");return;}
        menu("Применить в цепочке",titles.toArray(new String[0]),k->{
            int s=slots.get(k);
            if(kind==2)applyCab(s,id,crc);
            else confirm("Выбрать NAM "+num(id)+"?","Изменится текущий звук.","Выбрать",()->
                change(a.presets.edit(126,21,s,0,id,0)));
        });
    }
    void asset(int kind,Entry e){
        String title=(kind==1?"NAM ":"IR ")+num(e.id)+"   ·   "+e.name;
        menu(title,new String[]{"Применить в цепочке",kind==1?"Экспорт FCM":"Экспорт WAV","Удалить из GP-5…"},i->{
            if(i==0){assign(kind,e.id,e.crc);return;}
            say("Сверяю ячейку…",MUTED);
            readBlock(storage.bank(kind,e.id),block->{
                int p=offset(kind,e.id),n=recordSize(kind);
                require(block.exists&&word(block.data,p+n-4)==e.crc);
                byte[] record=Arrays.copyOfRange(block.data,p,p+n);require(RemoteWire.goodCRC(record,0));
                if(i==1){
                    export(e.name.replaceAll("[^a-zA-Z0-9_-]","_")+(kind==1?".fcm":".wav"),kind==1?record:wav(record));return;
                }
                say(title,ACC);
                confirm("Удалить "+title+"?","Звук всех пресетов с этой ячейкой изменится. Сначала экспортируй файл или сделай резервную копию.","Удалить",()->{
                    byte[] next=block.data.clone();Arrays.fill(next,p,p+n,(byte)0);
                    awake(true);writeBlock(block,next,()->{awake(false);a.toast("Ячейка очищена.");browse(kind);});
                });
            });
        });
    }
    static byte[] wav(byte[] record){
        require(record.length==1048&&RemoteWire.goodCRC(record,0));
        ByteBuffer b=ByteBuffer.allocate(44+2048).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36+2048).putInt(0x45564157).putInt(0x20746d66).putInt(16)
            .putShort((short)3).putShort((short)1).putInt(44100).putInt(176400).putShort((short)4).putShort((short)32)
            .putInt(0x61746164).putInt(2048);
        float scale=Float.intBitsToFloat(word(record,16));
        for(int i=0;i<512;i++)b.putFloat(scale*Wire.i16(record,20+i*2));
        return b.array();
    }
    interface Scanned {void got(Block[] all);}
    void scan(Scanned cb){
        stop=false;page();awake(true);
        tip("Чтение сохранённых данных. Это может занять несколько минут.");
        cancelRead=a.button("Остановить чтение",false,v->{stop=true;v.setEnabled(false);say("Останавливаю чтение…",MUTED);});
        content.addView(cancelRead,a.fill());
        status(false,()->scanOne(0,new Block[storage.groups],cb));
    }
    void scanOne(int i,Block[] all,Scanned cb){
        if(stop){stopScan();return;}
        if(i==storage.groups){
            cancelRead=null;
            int epoch=state.epoch;
            status(false,()->{
                awake(false);
                if(epoch!=state.epoch){error("Память изменилась во время чтения. Повтори копирование.");return;}
                hub();cb.got(all);
            });return;
        }
        say("Чтение группы "+(i+1)+" / "+storage.groups+"   ·   "+storage.tag(i)+"-"+storage.index(i),ACC);
        readBlock(i,b->{
            if(b.exists)storage.validate(i,b.data);
            all[i]=b;scanOne(i+1,all,cb);
        });
    }
    static byte[] archive(Block[] blocks){return archive(blocks,Collections.emptySet());}
    // Include original zero-filled groups when an import is about to populate an
    // absent group. Otherwise restoring the automatic snapshot would skip it.
    static byte[] archive(Block[] blocks,Collection<Integer> replacing){
        try{
            require(blocks.length>0);Storage storage=blocks[0].storage;
            JSONObject root=new JSONObject().put("format","frost-backup").put("version",1).put("storage",storage.version);
            JSONArray files=new JSONArray();
            for(Block x:blocks)if(x.exists||(x.id!=storage.global&&replacing.contains(x.id))){
                require(x.storage==storage);storage.validate(x.id,x.data);
                files.put(new JSONObject().put("kind",storage.tag(x.id)).put("g",storage.index(x.id))
                    .put("data",Base64.encodeToString(x.data,Base64.NO_WRAP)));
            }
            require(files.length()>0);
            SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.ROOT);iso.setTimeZone(TimeZone.getTimeZone("UTC"));
            return root.put("created",iso.format(new Date())).put("files",files).toString().getBytes(StandardCharsets.UTF_8);
        }catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    static Map<Integer,byte[]> decode(byte[] bytes)throws JSONException{return decode(bytes,V3);}
    static Map<Integer,byte[]> decode(byte[] bytes,Storage storage)throws JSONException{
        JSONObject root=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        require(root.getString("format").equals("frost-backup")&&root.getInt("version")==1&&root.getInt("storage")==storage.version);
        JSONArray files=root.getJSONArray("files");require(files.length()>0&&files.length()<=storage.groups);
        Map<Integer,byte[]> map=new TreeMap<>();
        for(int i=0;i<files.length();i++){
            JSONObject f=files.getJSONObject(i);
            int id=storage.group(f.getString("kind"),f.getInt("g"));
            byte[] b=Base64.decode(f.getString("data"),Base64.DEFAULT);storage.validate(id,b);
            require(map.put(id,b)==null);
        }
        return map;
    }
    void export(String name,byte[] data){outgoing=data;document(true,name);}
    void document(boolean create,String file){
        Intent intent=new Intent(create?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE).setType(create?"application/octet-stream":"*/*");
        if(create)intent.putExtra(Intent.EXTRA_TITLE,file);
        try{a.startActivityForResult(intent,create?EXPORT:IMPORT);}
        catch(ActivityNotFoundException e){error("Не удалось открыть выбор файла.");}
    }
    static byte[] slurp(InputStream input)throws IOException{
        try(InputStream in=input;ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
            if(in==null)throw new IOException();
            byte[] chunk=new byte[8192];int count;
            while((count=in.read(chunk))!=-1){
                if(buffer.size()+count>512*1024)throw new IOException("Слишком большой файл.");
                buffer.write(chunk,0,count);
            }
            return buffer.toByteArray();
        }
    }
    void fileResult(int code,Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return;
        lock(true);say("Обработка файла…",MUTED);
        byte[] data=outgoing;outgoing=null;
        new Thread(()->{
            try{
                ContentResolver cr=a.getContentResolver();
                if(code==EXPORT){
                    try(OutputStream out=cr.openOutputStream(uri,"wt")){if(out==null||data==null)throw new IOException();out.write(data);}
                    a.main.post(()->{if(a.extra==this){lock(false);say("Файл сохранён",ACC);}});
                }else{
                    Map<Integer,byte[]> map=decode(slurp(cr.openInputStream(uri)),storage);
                    a.main.post(()->{if(a.extra==this){lock(false);prepare(map);}});
                }
            }catch(Exception e){a.main.post(()->{if(a.extra==this)error(code==EXPORT?"Не удалось сохранить файл.":"Нужна корректная .frostbackup с 9 блоками (storage "+storage.version+").");});}
        },"Frost-files").start();
    }
    void previous(){
        String[] files=a.fileList();ArrayList<String> names=new ArrayList<>();
        for(String s:files)if(s.startsWith("before-")&&s.endsWith(".frostbackup"))names.add(s);
        if(names.isEmpty()){a.toast("Копий перед восстановлением ещё нет.");return;}
        Collections.sort(names,Collections.reverseOrder());
        menu("Выбери копию",names.toArray(new String[0]),i->{
            try{prepare(decode(slurp(a.openFileInput(names.get(i))),storage));}
            catch(Exception e){error("Копия повреждена или от другой версии GP-5.");}
        });
    }
    void prepare(Map<Integer,byte[]> map){
        confirm("Проверить копию?", "Групп в файле — "+map.size()+". Сначала прочитаю содержимое педали и сравню изменения.","Сравнить",()->scan(all->{
            ArrayList<Integer> diff=new ArrayList<>();
            int presets=0,amps=0,irs=0;
            for(int g:map.keySet())if(!Arrays.equals(all[g].data,map.get(g))){
                diff.add(g);int len=storage.record(g);
                for(int i=0;i<storage.size(g);i+=len){
                    if(Arrays.equals(Arrays.copyOfRange(all[g].data,i,i+len),Arrays.copyOfRange(map.get(g),i,i+len)))continue;
                    if(g<storage.amp)presets++;else if(g<storage.ir)amps++;else if(g<storage.global)irs++;
                }
            }
            if(diff.isEmpty()){say("Все группы из копии совпадают.",ACC);return;}
            if(diff.contains(storage.global)&&!all[storage.global].exists){error("Сначала сохрани общие настройки на педали, чтобы можно было вернуть их из копии.");return;}
            String note="Изменятся пресеты — "+presets+", модели — "+amps+", IR — "+irs+". "+
                (diff.contains(storage.global)?"Также изменятся общие настройки и сет-лист. ":"")+
                "Группы из файла заменятся целиком, включая пустые ячейки. Отсутствующие группы останутся. Сохраню исходную копию на телефоне. Убавь громкость. Не прерывай связь.";
            confirm("Восстановить "+diff.size()+" групп?",note,"Восстановить",()->{
                try{
                    byte[] backup=archive(all,diff);String key="before-"+stamp()+"-"+System.currentTimeMillis()%1000+".frostbackup";
                    try(FileOutputStream stream=a.openFileOutput(key,Context.MODE_PRIVATE)){stream.write(backup);stream.getFD().sync();}
                    require(Arrays.equals(backup,slurp(a.openFileInput(key))));
                }catch(Exception e){error("Не удалось сохранить исходную копию. Запись отменена.");return;}
                page();awake(true);restore(0,diff,map,all);
            });
        }));
    }
    void restore(int n,ArrayList<Integer> diff,Map<Integer,byte[]> map,Block[] before){
        if(n==diff.size()){
            awake(false);progress="";done("Восстановлено групп — "+n+". Перезапусти GP-5 для загрузки сохранённого звука.");return;
        }
        int id=diff.get(n);
        progress="Проверено "+n+" / "+diff.size()+". Сейчас "+storage.tag(id)+"-"+storage.index(id)+". ";
        writeBlock(before[id],map.get(id),()->restore(n+1,diff,map,before));
    }
    SetSongs songs;Block original;
    void setlist(){
        say("Читаю сет-лист…",MUTED);
        readBlock(storage.global,b->{
            if(!b.exists){error("Сначала сохрани общие настройки педали.");return;}
            storage.validate(storage.global,b.data);original=b;songs=SetSongs.read(b.data);editSet();
        });
    }
    void editSet(){
        page();say("Сет-лист   ·   "+songs.order.size()+" из 64",ACC);
        item("Название   ·   "+songs.title,()->label("Название списка",songs.title,n->{songs.title=n;editSet();}));
        tip("Нажми песню для редактирования частей и порядка. Для выступления выбери «Сет-лист» в настройках главного экрана.");
        for(int i=0;i<songs.order.size();i++){
            int pos=i;Song song=songs.order.get(i);
            item(num(i+1)+"   "+song.name+"   ·   частей "+song.parts.size(),()->{
                menu(song.name,new String[]{"Изменить части","Переименовать","Выше","Ниже","Повторить песню","Убрать из порядка"},op->{
                    if(op==0){parts(song);return;}
                    if(op==1){label("Песня",song.name,n->{song.name=n;editSet();});return;}
                    if(op==2&&pos>0)Collections.swap(songs.order,pos,pos-1);
                    if(op==3&&pos+1<songs.order.size())Collections.swap(songs.order,pos,pos+1);
                    if(op==4&&songs.order.size()<64)songs.order.add(pos+1,song);
                    if(op==5)songs.order.remove(pos);
                    editSet();
                });
            });
        }
        for(Song song:new ArrayList<>(songs.songs))if(!songs.order.contains(song)){
            item("Вне порядка   ·   "+song.name,()->menu(song.name,new String[]{"Добавить в конец","Изменить части","Удалить песню"},op->{
                if(op==0&&songs.order.size()<64)songs.order.add(song);
                if(op==1){parts(song);return;}
                if(op==2)songs.songs.remove(song);
                editSet();
            }));
        }
        if(songs.order.size()<64&&songs.songs.size()<64)item("+   Песня",()->label("Новая песня","SONG "+(songs.songs.size()+1),s->{
            Song song=new Song(s);
            pickPreset(state.id,id->{song.add("INTRO",id);songs.songs.add(song);songs.order.add(song);parts(song);});
        }));
        action("Сохранить сет-лист",true,()->{
            try{
                byte[] data=songs.build(original.data);storage.validate(storage.global,data);
                confirm("Сохранить сет-лист?","Порядок и части на GP-5 заменятся. Общие настройки останутся.","Сохранить",()->{
                    awake(true);writeBlock(original,data,()->done("Сет-лист записан и проверен."));
                });
            }catch(IllegalArgumentException e){a.toast(e.getMessage());}
        });
        action("Выйти без записи",false,this::hub);
    }
    void pickPreset(int current,Choice fn){
        String[] nums=new String[60];for(int i=0;i<60;i++)nums[i]="Пресет "+num(i+1)+(i==current?"   ✓":"");
        menu("Выбери сохранённый пресет",nums,i->request(b->{
            require(b.length>=26&&u(b[3])==i);
            if(b[5]!=1){a.toast("Ячейка "+num(i+1)+" пуста.");return;}fn.pick(i);
        },126,56,i));
    }
    void parts(Song song){
        page();say("Песня   ·   "+song.name,ACC);
        tip("Нажми часть, чтобы назначить ей сохранённый пресет. У повторов песни общие части.");
        for(int i=0;i<song.parts.size();i++){
            int j=i;
            item(song.parts.get(i)+"   →   "+num(song.presets.get(i)+1),()->menu(song.parts.get(j),
                new String[]{"Выбрать пресет","Переименовать","Выше","Ниже","Убрать часть"},op->{
                    if(op==0){pickPreset(song.presets.get(j),id->{song.presets.set(j,id);parts(song);});return;}
                    if(op==1){label("Название части",song.parts.get(j),s->{song.parts.set(j,s);parts(song);});return;}
                    if(op==4){if(song.parts.size()>1)song.remove(j);else a.toast("В песне нужна хотя бы одна часть.");}
                    else{
                        int target=j+(op==2?-1:1);
                        if(target>=0&&target<song.parts.size()){Collections.swap(song.parts,j,target);Collections.swap(song.presets,j,target);}
                    }
                    parts(song);
                }));
        }
        if(song.parts.size()<16)item("+   Часть",()->label("Новая часть","PART "+(song.parts.size()+1),s->
            pickPreset(state.id,id->{song.add(s,id);parts(song);})));
        action("К списку песен",true,this::editSet);
    }
}
