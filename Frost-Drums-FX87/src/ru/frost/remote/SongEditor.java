package ru.frost.remote;

import android.app.*;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import static ru.frost.remote.MainActivity.*;

/** Modal draft. Generation, order and duration changes commit together. */
final class SongEditor {
    interface Accept{void take(DrumBeat b);}
    interface Pick{void take(int i);}
    private final MainActivity a;
    private final Accept commit;
    private final Random rng=new Random();
    private DrumBeat b;
    private Dialog sheet;
    private AlertDialog popup;
    private LinearLayout content;
    private ScrollView scroller;
    private DrumStyles style;
    private boolean generating;
    private int seconds=120;
    private static final int MINT=0xff74e8b7;
    SongEditor(MainActivity a,Accept commit){this.a=a;this.commit=commit;}
    void close(){if(popup!=null)popup.dismiss();if(sheet!=null)sheet.dismiss();}
    private void pick(String title,String[] names,Pick on){
        popup=new AlertDialog.Builder(a).setTitle(title).setItems(names,(d,i)->on.take(i))
            .setNegativeButton("Назад",null).show();
    }
    void chooseStyle(boolean empty,Pick on){
        LinkedHashSet<String> genres=new LinkedHashSet<>();
        for(DrumStyles s:DrumStyles.ALL)genres.add(s.genre);
        ArrayList<String> names=new ArrayList<>();
        names.add("По размеру такта");
        names.addAll(genres);
        if(empty)names.add("Создать пустой такт");
        pick(DrumStyles.ALL.length+" ритмов",names.toArray(new String[0]),i->{
            if(i==0)pick("Размер",DrumBeat.METERS,j->filtered(null,j,on));
            else if(empty&&i==names.size()-1)on.take(DrumStyles.ALL.length);
            else filtered(names.get(i),-1,on);
        });
    }
    private void filtered(String genre,int meter,Pick on){
        ArrayList<String> text=new ArrayList<>();
        ArrayList<Integer> ids=new ArrayList<>();
        for(int j=0;j<DrumStyles.ALL.length;j++){
            DrumStyles s=DrumStyles.ALL[j];
            if(genre==null?s.meter==meter:s.genre.equals(genre)){
                text.add(s.name+"   ·   "+DrumBeat.METERS[s.meter]+"   ·   "+s.bpm);ids.add(j);
            }
        }
        pick(genre==null?DrumBeat.METERS[meter]:genre,text.toArray(new String[0]),i->on.take(ids.get(i)));
    }
    private int dp(int x){return a.dp(x);}
    private void gap(int n){a.gap(content,n);}
    private LinearLayout row(){LinearLayout r=a.box(0);content.addView(r,a.fill());return r;}
    private TextView button(String label,Runnable tap){
        TextView t=a.button(label,false,v->tap.run());
        t.setPadding(dp(8),dp(10),dp(8),dp(10));return t;
    }
    private void twin(String l,Runnable left,String r,Runnable right){
        LinearLayout box=row();box.addView(button(l,left),a.flex());a.gap(box,7);box.addView(button(r,right),a.flex());gap(8);
    }
    private void label(String l){content.addView(a.txt(l,13,MUTED,false),a.fill());gap(8);}
    private void item(String title,String caption,Runnable tap){
        TextView v=button(caption,tap);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setCompoundDrawablePadding(dp(6));
        v.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,"right",MUTED,15),null);
        v.setPadding(dp(12),dp(9),dp(9),dp(9));
        if(title!=null)label(title);content.addView(v,a.fill());gap(10);
    }
    private void number(String title,int value,int min,int max,Pick cb){
        EditText box=new EditText(a);box.setInputType(InputType.TYPE_CLASS_NUMBER);box.setSingleLine(true);
        box.setText(""+value);box.selectAll();
        popup=new AlertDialog.Builder(a).setTitle(title+" · "+min+"–"+max).setView(box)
            .setNegativeButton("Отмена",null).setPositiveButton("Применить",(d,i)->{
                try{int t=Integer.parseInt(box.getText().toString());if(t>=min&&t<=max){cb.take(t);return;}}catch(NumberFormatException ignored){}
                a.toast("Введи целое число от "+min+" до "+max+".");
            }).show();
    }
    void generate(DrumBeat beat){open(beat,true);}
    void show(DrumBeat beat){open(beat,false);}
    private void open(DrumBeat beat,boolean generator){
        if(sheet!=null)return;
        b=new DrumBeat(beat);generating=generator;style=DrumStyles.ALL[0];
        for(DrumStyles s:DrumStyles.ALL)if(s.name.equals(b.name)&&s.meter==b.meter){style=s;break;}
        if(style.meter!=b.meter)for(DrumStyles s:DrumStyles.ALL)if(s.meter==b.meter){style=s;break;}
        if(b.songMode())seconds=Math.max(30,Math.min(300,Math.round(b.frames(44100)/44100f)));
        if(!generator&&!b.songMode()){SongPlanner.arrange(b,seconds);if(b.fill==0)b.fill=8;}
        sheet=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w=sheet.getWindow();w.setBackgroundDrawable(new ColorDrawable(BG));w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
        LinearLayout root=a.box(1),head=a.box(0);root.setBackgroundColor(BG);
        head.setPadding(dp(4),dp(6),dp(14),dp(6));
        head.addView(a.icon("back","Отменить",MUTED,v->sheet.dismiss()));
        head.addView(a.txt(generator?"Генератор песни":"Конструктор песни",20,WHITE,true),a.flex());
        root.addView(head,a.fill());
        scroller=new ScrollView(a);content=a.box(1);content.setPadding(dp(15),dp(8),dp(15),dp(16));
        scroller.addView(content);root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=a.box(0);footer.setPadding(dp(15),dp(10),dp(15),dp(12));footer.setBackgroundColor(PANEL);
        TextView apply=a.button(generator?"Создать песню":"Применить",true,v->{
            DrumBeat result=generating?SongPlanner.create(style,b.key,b.minor,b.bpm,seconds,b.volume,rng):b;
            sheet.dismiss();commit.take(result);
        });
        footer.addView(apply,a.flex());root.addView(footer,a.fill());
        sheet.setContentView(root);sheet.setOnDismissListener(d->{if(d==sheet){sheet=null;content=null;scroller=null;}});
        draw();sheet.show();w.setLayout(-1,-1);
    }
    private void draw(){
        if(content==null)return;
        content.removeAllViews();
        if(generating){
            item("Жанр и ритм",style.genre+"  ·  "+style.name+"  ·  "+DrumBeat.METERS[style.meter],
                ()->chooseStyle(false,i->{style=DrumStyles.ALL[i];b.meter=style.meter;b.bpm=style.bpm;draw();}));
            label("Тональность и лад");
            twin(Jam.NOTES[b.key],()->pick("Тоника",Jam.NOTES,i->{b.key=i;draw();}),
                b.minor?"Минор":"Мажор",()->{b.minor=!b.minor;draw();});
            label("Темп и длина");
            twin(b.bpm+" BPM",()->tempo(),seconds+" сек",this::duration);
            DrumBeat preview=new DrumBeat(b);
            SongPlanner.arrange(preview,seconds);
            content.addView(a.txt(preview.bars()+" такт.   ·   "+SongPlanner.time(preview),20,MINT,true),a.fill());gap(8);
            label("Длительность округляется до целых тактов. Внутри песни сменяются вступление, куплет, припев, соло и финал.");
            label("Аккорды и партии подбираются при создании. Нажми «Песня», чтобы изменить порядок частей.");
            return;
        }
        content.addView(a.txt(b.name,20,WHITE,true),a.fill());gap(6);
        content.addView(a.txt(DrumBeat.METERS[b.meter]+"    ·    "+b.bars()+" такт.    ·    "+SongPlanner.time(b),16,AMBER,true),a.fill());gap(12);
        twin(b.bpm+" BPM",this::tempo,"Автоформа",this::duration);
        item(null,b.songMode()?"Вернуться к циклу":"Добавить вступление и финал",()->{
            if(b.songMode())b.form=new int[0];
            else b.form=new int[]{DrumBeat.part(1,0,2),DrumBeat.part(2,0,b.chords.length),DrumBeat.part(5,0,2)};
            draw();
        });
        if(b.songMode()){
            label("Нажми часть для настройки её длины, первого аккорда и места в песне.");
            for(int i=0;i<b.form.length;i++){
                final int index=i;int p=b.form[i];
                String start=Jam.chord(b.chords[DrumBeat.offset(p)%b.chords.length],b.key);
                item(null,(i+1)+"   "+DrumBeat.SECTIONS[DrumBeat.role(p)]+"     ·    "+DrumBeat.size(p)+" такт.    ·   "+start,()->part(index));
            }
        }else label("Цикл играет до нажатия «Стоп». Для однократного исполнения добавь части.");
        TextView plus=button("+   Добавить часть",()->kind(k->add(b.form.length,DrumBeat.part(k,0,k==1||k==5?2:b.chords.length))));
        plus.setTextColor(MINT);content.addView(plus,a.fill());gap(10);
        label("Общая последовательность аккордов на вкладке «Минусовка». Каждый раздел начинает её с выбранного аккорда. В последнем такте финала звучит первый аккорд.");
        if(b.frames(44100)>600*44100)label("Для экспорта WAV сократи длительность до 10 минут.");
    }
    private void tempo(){number("Темп BPM",b.bpm,40,240,n->{b.bpm=n;draw();});}
    private void duration(){
        number(generating?"Секунды":"Собрать форму заново, секунд",seconds,30,300,n->{
            seconds=n;if(!generating)SongPlanner.arrange(b,n);draw();
        });
    }
    private void kind(Pick on){
        pick("Часть песни",Arrays.copyOfRange(DrumBeat.SECTIONS,1,6),i->on.take(i+1));
    }
    private void add(int index,int p){
        int old=b.form.length;
        if(old>=32||(old>0?b.bars():0)+DrumBeat.size(p)>512){a.toast("Максимум 32 части и 512 тактов.");return;}
        int[] parts=Arrays.copyOf(b.form,old+1);
        System.arraycopy(b.form,index,parts,index+1,old-index);parts[index]=p;b.form=parts;draw();
    }
    private void part(int i){
        int p=b.form[i],kind=DrumBeat.role(p),offset=DrumBeat.offset(p),n=DrumBeat.size(p);
        pick((i+1)+"   "+DrumBeat.SECTIONS[kind],new String[]{"Длина в тактах","Первый аккорд","Тип части","Переместить выше","Переместить ниже","Дублировать","Убрать"},op->{
            if(op==0)number("Такты",n,1,Math.min(64,512-b.bars()+n),m->{b.form[i]=DrumBeat.part(kind,offset,m);draw();});
            if(op==1){
                String[] names=new String[b.chords.length];
                for(int j=0;j<names.length;j++)names[j]=(j+1)+"   ·   "+Jam.chord(b.chords[j],b.key);
                pick("Начать с аккорда",names,k->{b.form[i]=DrumBeat.part(kind,k,n);draw();});
            }
            if(op==2)kind(k->{b.form[i]=DrumBeat.part(k,offset,n);draw();});
            if(op==3||op==4){
                int j=i+(op==3?-1:1);
                if(j<0||j>=b.form.length)return;
                b.form[i]=b.form[j];b.form[j]=p;draw();
            }
            if(op==5)add(i+1,p);
            if(op==6){
                int[] s=new int[b.form.length-1];System.arraycopy(b.form,0,s,0,i);
                System.arraycopy(b.form,i+1,s,i,s.length-i);b.form=s;draw();
            }
        });
    }
}
