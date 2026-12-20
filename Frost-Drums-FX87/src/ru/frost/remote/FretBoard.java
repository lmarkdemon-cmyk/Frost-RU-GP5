package ru.frost.remote;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import static ru.frost.remote.MainActivity.*;

/** A view of the current song. Browsing chords never edits the progression. */
final class FretBoard {
    private static final int MINT=0xff74e8b7, ROSE=0xffff8997;
    private static final String[] MODES={"Аккорд","Гамма","Пентатоника"};
    private final MainActivity a;
    private final DrumAudio audio;
    private final Runnable toggle;
    private Dialog window;
    private AlertDialog picker;
    private DrumBeat beat;
    private LinearLayout body;
    private TextView play,current,tones,counter,position,hint,scale;
    private TextView[] strip;
    private final TextView[] modes=new TextView[3];
    private ImageButton prev,next,left,right;
    private Neck neck;
    private int bar,mode=FretNotes.PENTA,start,columns,shown=-1,page;
    private int selectedRow=-1,selectedFret,root,chordMask,scaleMask;
    private boolean live;
    private final Runnable tick=new Runnable() {
        public void run() {
            if(window==null)return;
            refresh(false);
            a.main.postDelayed(this,live?60:300);
        }
    };

    FretBoard(MainActivity a,DrumAudio audio,Runnable toggle) {
        this.a=a;
        this.audio=audio;
        this.toggle=toggle;
    }

    void show(DrumBeat b) {
        if(window!=null||a.isFinishing()||a.isDestroyed())return;
        beat=new DrumBeat(b);
        bar=0;selectedRow=-1;shown=-1;
        Dialog d=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        window=d;
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setOnKeyListener((dialog,key,event)->a.drums!=null&&a.drums.foot.key(event));
        Window w=d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(BG));
        w.setStatusBarColor(BG); w.setNavigationBarColor(BG);
        LinearLayout outer=a.box(1),header=a.box(0);
        outer.setBackgroundColor(BG);
        header.setPadding(dp(4),dp(4),dp(12),dp(4));
        header.addView(a.icon("back","Закрыть гриф",ACC,v->close()));
        TextView title=a.txt("Гриф",20,WHITE,true);
        a.folded(title); header.addView(title,a.flex());
        header.addView(a.txt(Jam.NOTES[beat.key]+(beat.minor?" минор":" мажор"),14,AMBER,true));
        a.gap(header,12);
        play=button("",()->{toggle.run();refresh(true);});
        play.setCompoundDrawablePadding(dp(6));
        header.addView(play,a.lp(dp(103),-2));
        outer.addView(header,a.fill());
        body=a.box(1);
        outer.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        // This activity handles rotation without being recreated.
        body.addOnLayoutChangeListener((view,l,t,r,bottom,ol,ot,or,ob)->{
            if(window==d&&r>l&&bottom>t&&(r-l!=or-ol||bottom-t!=ob-ot))
                layout(r-l,bottom-t);
        });
        d.setContentView(outer);
        d.setOnDismissListener(dialog->{if(window==d)clear();});
        d.show(); w.setLayout(-1,-1);
        a.main.post(tick);
    }

    void close() {
        if(window==null)return;
        Dialog d=window;
        clear();
        d.dismiss();
    }

    private void clear() {
        a.main.removeCallbacks(tick);
        if(picker!=null)picker.dismiss();
        picker=null; window=null; body=null; beat=null; neck=null;
        strip=null; play=current=tones=counter=position=hint=scale=null;
        prev=next=left=right=null;
        java.util.Arrays.fill(modes,null);
    }

    private int dp(int value) { return a.dp(value); }
    private TextView button(String text,Runnable action) {
        TextView v=a.button(text,false,x->action.run());
        v.setPadding(dp(3),dp(7),dp(3),dp(7));
        v.setMinHeight(dp(44));v.setTextSize(13);
        return v;
    }
    private void selected(TextView v,boolean yes,int color) {
        v.setSelected(yes);
        v.setTextColor(yes?DARK:WHITE);
        v.setBackground(a.press(yes?a.panel(color,10):a.frame(ROW,10,LINE),10));
    }
    private void enable(View v,boolean enabled) {
        v.setEnabled(enabled);v.setAlpha(enabled?1f:.32f);
    }
    private LinearLayout column(float weight) {
        ScrollView scroll=new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout c=a.box(1);
        scroll.addView(c);
        if(weight>0)body.addView(scroll,new LinearLayout.LayoutParams(0,-1,weight));
        else body.addView(scroll,a.lp(-1,-1));
        return c;
    }
    private void layout(int width,int height) {
        body.removeAllViews();
        boolean wide=width>=dp(610)&&width>height;
        body.setOrientation(wide?0:1);
        body.setPadding(dp(10),dp(3),dp(10),dp(5));
        LinearLayout controls=column(wide?4:0);
        if(wide)a.gap(body,10);
        LinearLayout board=wide?column(6):controls;
        int boardWidth=wide?(width-dp(30))*6/10:width-dp(20);
        columns=Math.max(5,Math.min(13,(boardWidth-dp(40))/dp(46)));
        start=FretNotes.position(start,columns);
        if(selectedFret<start||selectedFret>=start+columns)selectedRow=-1;
        overview(controls,wide);
        LinearLayout box=a.box(1),toolbar=a.box(0);
        box.setBackground(a.frame(PANEL,15,LINE));box.setPadding(dp(4),dp(3),dp(4),dp(4));
        board.addView(box,a.fill());
        left=a.icon("back","На лад ниже",ACC,v->move(start-1));
        right=a.icon("right","На лад выше",ACC,v->move(start+1));
        position=button("",this::chooseFret);
        position.setBackground(a.press(a.panel(PANEL,10),10));
        position.setTextSize(15);
        position.setCompoundDrawablesWithIntrinsicBounds(null,null,new Glyph(a,"down",MUTED,16),null);
        toolbar.addView(left); toolbar.addView(position,a.flex()); toolbar.addView(right);
        box.addView(toolbar,a.fill());
        neck=new Neck();
        int gridHeight=wide?Math.max(dp(196),Math.min(dp(375),height-dp(62))):
                Math.max(dp(232),Math.min(dp(340),boardWidth*4/5));
        box.addView(neck,a.lp(-1,gridHeight));
        if(!wide)a.gap(controls,9);
        LinearLayout choices=a.box(0);
        for(int i=0;i<modes.length;i++) {
            final int value=i;
            modes[i]=button(MODES[i],()->{mode=value;refresh(true);});
            if(i>0)a.gap(choices,5);
            choices.addView(modes[i],new LinearLayout.LayoutParams(0,-2,i==2?1.52f:1));
        }
        controls.addView(choices,a.fill()); a.gap(controls,8);
        scale=a.txt("",14,WHITE,true);
        scale.setGravity(Gravity.CENTER);
        controls.addView(scale,a.fill());a.gap(controls,7);
        hint=a.txt("",13,MUTED,false);
        hint.setGravity(Gravity.CENTER);
        controls.addView(hint,a.fill());a.gap(controls,8);
        TextView legend=a.txt("■ Основа аккорда    ● Ноты аккорда",12,ACC,true);
        legend.setGravity(Gravity.CENTER);controls.addView(legend,a.fill());a.gap(controls,4);
        LinearLayout guide=a.box(0);guide.setGravity(Gravity.CENTER);
        guide.addView(a.txt("○ Гамма",12,MINT,true));a.gap(guide,10);
        guide.addView(a.txt("◎ Тоника",12,AMBER,true));
        controls.addView(guide,a.fill());a.gap(controls,8);
        refresh(true);
    }

    private void overview(LinearLayout box,boolean wide) {
        LinearLayout row=a.box(0),notes=a.box(1);
        current=a.txt("",wide?25:30,ACC,true);
        current.setGravity(Gravity.CENTER);
        tones=a.txt("",14,WHITE,true);
        tones.setGravity(Gravity.CENTER);
        notes.addView(current,a.fill());a.gap(notes,1);notes.addView(tones,a.fill());
        counter=button("",this::chooseBar);
        counter.setTextSize(13);
        row.addView(notes,new LinearLayout.LayoutParams(0,-2,1.16f));
        a.gap(row,5);row.addView(counter,a.flex());
        box.addView(row,a.fill());a.gap(box,6);
        row=a.box(0);
        prev=a.icon("back","Предыдущий такт",MUTED,v->selectBar(bar-1));
        next=a.icon("right","Следующий такт",MUTED,v->selectBar(bar+1));
        row.addView(prev);
        strip=new TextView[Math.min(wide?3:4,count())];
        for(int i=0;i<strip.length;i++) {
            final int index=i;
            TextView t=button("",()->selectBar(page+index));
            t.setTextSize(wide?12:13);t.setPadding(0,dp(5),0,dp(5));
            strip[i]=t;
            if(i>0)a.gap(row,4);
            row.addView(t,a.flex());
        }
        row.addView(next);
        box.addView(row,a.fill());a.gap(box,9);
    }

    private int count() {
        // Also let the player practise a saved progression over drums alone.
        return beat.songMode()?beat.bars():Math.max(beat.bars(),beat.chords.length);
    }
    private void selectBar(int index) {
        if(audio.playing())return;
        bar=(index+count())%count();
        refresh(true);
    }
    private void chooseBar() {
        if(audio.playing())return;
        String[] names=new String[count()];
        for(int i=0;i<names.length;i++)
            names[i]=(i+1)+"   ·   "+Jam.chord(beat.chordAt(i),beat.key)+"   ·   "+DrumBeat.SECTIONS[beat.sectionAt(i)];
        picker=new AlertDialog.Builder(a).setTitle("Выбрать такт")
                .setSingleChoiceItems(names,bar,(d,i)->{d.dismiss();selectBar(i);})
                .setNegativeButton("Отмена",null).show();
    }
    private void chooseFret() {
        String[] groups=new String[FretNotes.LAST+2-columns];
        for(int i=0;i<groups.length;i++)groups[i]=range(i);
        picker=new AlertDialog.Builder(a).setTitle("Позиция на грифе")
                .setSingleChoiceItems(groups,start,(d,i)->{d.dismiss();move(i);})
                .setNegativeButton("Отмена",null).show();
    }
    private String range(int first) {
        return "Лады "+first+"–"+(first+columns-1);
    }
    private void move(int first) {
        int to=FretNotes.position(first,columns);
        if(start==to)return;
        start=to;selectedRow=-1;
        refresh(true);
    }

    private void refresh(boolean force) {
        if(neck==null)return;
        boolean playing=audio.playing();
        if(playing)bar=audio.bar()%beat.bars();
        if(!force&&bar==shown&&playing==live)return;
        shown=bar;live=playing;
        int code=beat.chordAt(bar);
        root=FretNotes.root(beat.key,code);
        chordMask=FretNotes.chordMask(beat.key,code);
        scaleMask=FretNotes.scaleMask(beat.key,beat.minor,mode);
        body.setKeepScreenOn(live);
        play.setText(live?"Стоп":"Старт");
        play.setCompoundDrawablesWithIntrinsicBounds(new Glyph(a,live?"drumStop":"play",DARK,19),null,null,null);
        selected(play,true,live?ROSE:ACC);
        current.setText(Jam.chord(code,beat.key));
        tones.setText(FretNotes.list(root,Jam.TONES[code/12]));
        int section=beat.sectionAt(bar);
        counter.setText((section==0?"Такт":DrumBeat.SECTIONS[section])+"  "+(bar+1)+"/"+count());
        counter.setEnabled(!live);
        counter.setContentDescription((live?"Текущий такт ":"Выбрать такт ")+(bar+1)+" из "+count());
        page=FretNotes.page(bar,count(),strip.length);
        for(int i=0;i<strip.length;i++) {
            int index=page+i;
            String name=Jam.chord(beat.chordAt(index),beat.key);
            strip[i].setText(name);
            strip[i].setContentDescription("Такт "+(index+1)+" "+name);
            selected(strip[i],index==bar,ACC);
            strip[i].setEnabled(!live);
        }
        enable(prev,!live);enable(next,!live);
        position.setText(range(start));
        enable(left,start>0);enable(right,start+columns<=FretNotes.LAST);
        for(int i=0;i<modes.length;i++)selected(modes[i],mode==i,MINT);
        scale.setText(mode==FretNotes.CHORD?"Только ноты аккорда":
                FretNotes.list(beat.key,FretNotes.scale(beat.minor,mode)));
        neck.setContentDescription("Строй E A D G B E. "+range(start)+". "+current.getText()+". "+tones.getText());
        updateHint();
    }

    private void updateHint() {
        if(selectedRow<0)hint.setText("Коснитесь струны или сдвиньте гриф в сторону");
        else {
            int midi=FretNotes.midi(selectedRow,selectedFret),pc=midi%12;
            String role=pc==root?"основа аккорда":(chordMask&(1<<pc))!=0?"нота аккорда":
                    (scaleMask&(1<<pc))!=0?"нота гаммы":"";
            if(pc==beat.key)role=role.isEmpty()?"тоника":"тоника · "+role;
            hint.setText(Jam.NOTES[pc]+(midi/12-1)+"  ·  "+(selectedRow+1)+" стр.  ·  "+
                    (selectedFret==0?"открытая":selectedFret+" лад")+(role.isEmpty()?"":"  ·  "+role));
        }
        neck.invalidate();
    }

    private final class Neck extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String[] frets=new String[FretNotes.LAST+1],strings={"E","B","G","D","A","E"};
        private final int slop=ViewConfiguration.get(a).getScaledTouchSlop();
        private final float margin=dp(28),top=dp(23);
        private LinearGradient wood;
        private float cell,rowHeight,downX,downY;
        private int anchor;
        private boolean sliding;

        Neck() {
            super(a);
            for(int i=0;i<frets.length;i++)frets[i]=String.valueOf(i);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            setClickable(true);setFocusable(true);
        }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
            cell=(w-margin-dp(3))/columns;
            rowHeight=(h-top-dp(4))/6;
            wood=new LinearGradient(0,top,0,h,new int[]{0xff243242,0xff15202c,0xff233242},null,Shader.TileMode.CLAMP);
        }
        private void label(Canvas c,String text,float x,float y,float size,int color) {
            p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);
            c.drawText(text,x,y-(p.ascent()+p.descent())*.5f,p);
        }
        @Override protected void onDraw(Canvas c) {
            if(beat==null||cell<=0)return;
            float end=margin+cell*columns,bottom=top+rowHeight*6;
            p.setStyle(Paint.Style.FILL);p.setShader(wood);
            c.drawRoundRect(margin,top,end,bottom,dp(6),dp(6),p);
            p.setShader(null);
            for(int i=0;i<columns;i++) {
                int fret=start+i;
                float x=margin+cell*(i+.5f);
                label(c,frets[fret],x,top*.45f,dp(13),fret%12==0?AMBER:MUTED);
                p.setColor(fret==0?0xfff0deb8:0xff607082);
                p.setStrokeWidth(fret==0?dp(4):a.dp(1.25f));
                c.drawLine(x+cell*.5f,top,x+cell*.5f,bottom,p);
                p.setColor(0xff495966);
                int mark=fret%12;
                if(mark==0&&fret>0) {
                    c.drawCircle(x,top+rowHeight*2,dp(4),p);
                    c.drawCircle(x,top+rowHeight*4,dp(4),p);
                } else if(mark==3||mark==5||mark==7||mark==9)
                    c.drawCircle(x,top+rowHeight*3,dp(4),p);
            }
            float dot=Math.min(dp(19),.389f*Math.min(cell,rowHeight));
            for(int s=0;s<6;s++) {
                float y=top+(s+.5f)*rowHeight;
                label(c,strings[s],margin*.43f,y,dp(13),WHITE);
                p.setColor(s<3?0xffa9b9ca:0xffc0ad8b);
                p.setStrokeWidth(Math.max(1,(.78f+.275f*s)*getResources().getDisplayMetrics().density));
                c.drawLine(margin,y,end,y,p);
                for(int i=0;i<columns;i++) {
                    int fret=start+i,pc=FretNotes.midi(s,fret)%12;
                    boolean member=(chordMask&(1<<pc))!=0,guide=(scaleMask&(1<<pc))!=0;
                    boolean tapped=selectedRow==s&&selectedFret==fret;
                    if(!member&&!guide&&!tapped)continue;
                    float x=margin+cell*(i+.5f),radius=member?dot:dot*.91f;
                    p.setStyle(Paint.Style.FILL);p.setColor(member?ACC:0xff122535);
                    if(pc==root)c.drawRoundRect(x-radius,y-radius,x+radius,y+radius,radius*.46f,radius*.46f,p);
                    else c.drawCircle(x,y,radius,p);
                    p.setStyle(Paint.Style.STROKE);
                    if(!member) {
                        p.setColor(guide?MINT:WHITE);p.setStrokeWidth(a.dp(1.4f));
                        c.drawCircle(x,y,radius,p);
                    }
                    if(pc==beat.key) {
                        p.setColor(AMBER);p.setStrokeWidth(dp(2));
                        c.drawCircle(x,y,radius+a.dp(2.4f),p);
                    }
                    if(tapped) {
                        p.setColor(WHITE);p.setStrokeWidth(dp(2));
                        c.drawRoundRect(x-cell*.46f,y-rowHeight*.46f,x+cell*.46f,y+rowHeight*.46f,dp(5),dp(5),p);
                    }
                    label(c,Jam.NOTES[pc],x,y,Math.min(dp(16),radius*.94f),member?DARK:guide?MINT:WHITE);
                }
            }
        }
        @Override public boolean performClick() { super.performClick();return true; }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if(beat==null||cell<=0)return false;
            float x=e.getX(),y=e.getY();
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX=x;downY=y;anchor=start;sliding=false;return true;
                case MotionEvent.ACTION_MOVE:
                    if(Math.abs(x-downX)>slop&&Math.abs(x-downX)>Math.abs(y-downY))sliding=true;
                    if(sliding) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                        move(anchor+Math.round((downX-x)/cell));
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if(!sliding&&y>=top&&y<top+6*rowHeight&&x>=margin&&x<margin+columns*cell) {
                        int s=(int)((y-top)/rowHeight),f=start+(int)((x-margin)/cell);
                        selectedRow=s==selectedRow&&f==selectedFret?-1:s;
                        selectedFret=f;
                        updateHint();performClick();
                    }
                    return true;
                default:return true;
            }
        }
    }
}
