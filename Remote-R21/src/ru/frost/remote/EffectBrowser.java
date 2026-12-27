package ru.frost.remote;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

import static ru.frost.remote.MainActivity.*;

/** Local catalogue for one slot. Only MainActivity.confirm can apply a selection. */
final class EffectBrowser extends Dialog {
    private final MainActivity a;
    private final Link link;
    private final PresetSync session;
    private final PresetSync.Snapshot shown;
    private final int slot,current;
    private final boolean demo;
    private final ArrayList<Filter> filters=new ArrayList<>();
    private final ArrayList<Effect> matches=new ArrayList<>();
    private final Results adapter=new Results();
    private EditText search;
    private TextView count;
    private ImageView clear;
    private ListView list;
    private HorizontalScrollView strip;
    private int filter;

    EffectBrowser(MainActivity a){
        super(a,android.R.style.Theme_Material_NoActionBar);
        this.a=a;link=a.link;demo=a.demo;session=a.presets;shown=session.shown;
        slot=a.selected;current=a.type[slot];
    }

    private static String normalize(String s){
        return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }
    // Product names stay as printed on the pedal. Russian searches should also
    // find models whose name is English and whose category is fairly broad.
    private static final String[][] ALIASES={
        {"chorus","хорус"},{"flang","фленжер флэнжер"},{"phaser","фазер фейзер"},
        {"tremolo","тремоло"},{"vibrato","вибрато"},{"wah","вау квакушка"},
        {"noise","шумодав шумоподавитель"},{"gate","гейт"},{"comp","компрессор"},
        {"delay","дилей дилэй эхо"},{"reverb","ревер реверб"},
        {"spring","пружинный"},{"dist","перегруз дисторшн"},{"fuzz","фузз фуз"},
        {"cabinet","кабинет импульс"},{"capture","захват нам"},{"octav","октавер"},
        {"tape","лента пленка"},{"shimmer","шиммер"},{"freeze","фриз заморозка"},
        {"harmonizer","гармонайзер гармонизатор гармония"},{"synth","синтезатор синт"},
        {"doubler","даблер удвоение"},{"granular","гранулярный"},{"pitch","питч высота"},
        {"bass","бас басовый"},{"filter","фильтр"},{"split","разделение"},{"whammy","вэмми"},
        {"metal zone","металзон метал зона"},{"black pill","блэк блек пилл"}
    };
    private static final class Filter {
        final String name;
        final ArrayList<Effect> items=new ArrayList<>();
        TextView chip;
        Filter(String name){this.name=name;}
    }
    private final class Effect {
        final int id,group;
        final String name,caption;
        String terms;
        Effect(int id){
            this.id=id;
            JSONObject f=a.fx(id);
            group=f.optInt("category");
            String raw=f.optString("name"),code=f.optString("short"),category=a.groups.optString(group);
            name=a.fxName(id);
            caption=a.title(category)+(name.startsWith(code)?"":"  ·  "+code);
            StringBuilder text=new StringBuilder(name).append(' ').append(code).append(' ').append(raw)
                .append(' ').append(a.tr(raw)).append(' ').append(category).append(' ').append(a.tr(category))
                .append(' ').append(LabFx.search(id));
            for(String word:raw.split(" "))text.append(' ').append(a.tr(word));
            terms=normalize(text.toString());
        }
    }
    private void collection(String label,int... ids){addCollection(filters.size(),label,ids);}
    private void addCollection(int index,String label,int... ids){
        Filter f=new Filter(label);
        for(int id:ids)for(Effect e:filters.get(0).items)if(e.id==id){
            f.items.add(e);e.terms+=" "+normalize(label);
        }
        if(!f.items.isEmpty())filters.add(index,f);
    }
    private void catalog(){
        Filter all=new Filter("Все");filters.add(all);
        int limit=demo?PresetSync.FX134_COUNT:session.count;
        for(int i=0;i<a.groups.length();i++){
            Filter f=new Filter(a.title(a.groups.optString(i)));
            JSONArray ids=a.picker.optJSONArray(i);
            if(ids==null)continue;
            for(int j=0;j<ids.length();j++){
                int id=ids.optInt(j,-1);
                if(id==255||!PresetSync.allowed(id,limit)||a.fx(id)==null)continue;
                Effect e=new Effect(id);
                f.items.add(e);all.items.add(e);
            }
            if(!f.items.isEmpty())filters.add(f);
        }
        // Pin the current effect in the complete list. Keep pedal order in each group.
        Collections.sort(all.items,(x,y)->x.id==y.id?0:x.id==current?-1:y.id==current?1:x.name.compareToIgnoreCase(y.name));
        if(limit==PresetSync.FX134_COUNT)
            addCollection(1,"Новое в FX134",LabFx.ARP,LabFx.FART,LabFx.SAMPLE);
        if(limit==PresetSync.FX131_COUNT||limit==PresetSync.FX134_COUNT){
            collection("Metal Zone",130,131,132,63);
            collection("Black Pill",117,118,119,120,121);
            collection("FX81",122,123,124,125,126,127,128,129);
            collection("Новое в FX131",109,110,111,112,113,114,115,116);
        }else{
            collection("Metal Zone",81,82,83,63);
            collection("Black Pill",68,69,70,71,72);
            collection("FX81",73,74,75,76,77,78,79,80);
            collection("Новое в FX87",84,85,86);
        }
        for(Effect e:all.items)for(String[] alias:ALIASES)
            if(e.terms.contains(alias[0]))e.terms+=" "+alias[1];
    }

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        catalog();
        LinearLayout root=a.box(1);
        int pad=a.dp(16);
        root.setBackgroundColor(BG);
        root.setPadding(pad,a.dp(6),pad,0);
        root.setFocusableInTouchMode(true);
        root.addView(header(),a.fill());
        a.gap(root,10);
        root.addView(searchField(),a.fill());
        a.gap(root,6);
        strip=new HorizontalScrollView(a);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=a.box(0);
        for(int i=0;i<filters.size();i++){
            final int index=i;
            Filter f=filters.get(i);
            if(i!=0)a.gap(chips,6);
            f.chip=a.txt(f.name,13,MUTED,true);
            f.chip.setGravity(Gravity.CENTER);f.chip.setFocusable(true);
            f.chip.setPadding(a.dp(14),a.dp(9),a.dp(14),a.dp(9));
            f.chip.setOnClickListener(v->{
                hideKeyboard();select(index);
                strip.smoothScrollTo(v.getLeft()-(strip.getWidth()-v.getWidth())/2,0);
            });
            chips.addView(f.chip);
        }
        strip.addView(chips);
        root.addView(strip,a.fill());
        count=a.txt("",12,MUTED,true);
        count.setPadding(0,a.dp(13),0,a.dp(9));
        root.addView(count,a.fill());
        list=new ListView(a);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(a.dp(5));
        list.setVerticalScrollBarEnabled(false);
        list.setPadding(0,0,0,a.dp(14));list.setClipToPadding(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,row,index,id)->pick((int)id));
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            @Override public void onScroll(AbsListView view,int first,int visible,int total){}
            @Override public void onScrollStateChanged(AbsListView view,int state){
                if(state==SCROLL_STATE_TOUCH_SCROLL&&search.hasFocus())hideKeyboard();
            }
        });
        LinearLayout empty=a.box(1);
        empty.setGravity(Gravity.CENTER);
        empty.addView(a.txt("Ничего не найдено",18,WHITE,true));
        a.gap(empty,14);
        empty.addView(a.button("Сбросить поиск и фильтр",false,v->{
            hideKeyboard();search.setText("");select(0);strip.scrollTo(0,0);
        }));
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        list.setEmptyView(empty);
        select(0);
        setContentView(root);
        Window w=getWindow();
        w.setLayout(-1,-1);
        w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private View header(){
        LinearLayout h=a.box(0);
        h.addView(icon("back","Назад",WHITE,v->dismiss()),a.lp(a.dp(44),a.dp(48)));
        int position=0;
        while(position<a.n&&a.order[position]!=slot)position++;
        LinearLayout info=a.box(1);
        String target=String.format(Locale.ROOT,"Блок %02d",position+1);
        if(current!=255&&a.fx(current)!=null)target+="  ·  "+a.fx(current).optString("short");
        info.addView(a.txt("Эффекты",21,WHITE,true));
        a.gap(info,2);info.addView(a.txt(target,12,MUTED,false));
        h.addView(info,a.flex());
        if(current!=255){
            TextView remove=a.button("Убрать",false,v->pick(255));
            remove.setTextColor(AMBER);remove.setContentDescription("Убрать эффект из блока");
            h.addView(remove);
        }
        return h;
    }
    private ImageView icon(String key,String label,int color,View.OnClickListener click){
        ImageView image=new ImageView(a);
        image.setImageDrawable(new Glyph(a,key,color,21));
        image.setScaleType(ImageView.ScaleType.CENTER);
        if(click!=null){
            image.setContentDescription(label);
            image.setBackground(new RippleDrawable(ColorStateList.valueOf(ROW),null,a.panel(WHITE,20)));
            image.setFocusable(true);image.setOnClickListener(click);
        }
        return image;
    }
    private View searchField(){
        LinearLayout line=a.box(0);
        line.setBackground(a.panel(PANEL,14));
        line.addView(icon("search",null,MUTED,null),a.lp(a.dp(42),a.dp(48)));
        search=new EditText(a);
        search.setHint("Название или категория");
        search.setSingleLine();search.setBackground(null);
        search.setPadding(0,a.dp(6),0,a.dp(6));search.setMinHeight(a.dp(48));
        search.setTextColor(WHITE);search.setTextSize(15);search.setHintTextColor(MUTED);
        search.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,id,key)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH)return false;
            hideKeyboard();return true;
        });
        line.addView(search,a.flex());
        clear=icon("close","Очистить поиск",MUTED,v->search.setText(""));
        line.addView(clear,a.lp(a.dp(44),a.dp(48)));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){refresh();}
        });
        return line;
    }
    private void select(int index){
        filter=index;
        for(int i=0;i<filters.size();i++){
            TextView chip=filters.get(i).chip;
            chip.setSelected(i==index);
            chip.setTextColor(i==index?BG:MUTED);
            chip.setBackground(a.panel(i==index?ACC:PANEL,18));
        }
        refresh();
    }
    private void refresh(){
        clear.setVisibility(search.length()==0?View.GONE:View.VISIBLE);
        String[] terms=normalize(search.getText().toString()).split(" ");
        matches.clear();
        Filter selected=filters.get(filter);
        outer: for(Effect e:selected.items){
            for(String term:terms)if(!e.terms.contains(term))continue outer;
            matches.add(e);
        }
        count.setText((filter==0?"Все эффекты":selected.name)+"   ·   "+matches.size()+
            (search.length()>0?" из "+selected.items.size():""));
        adapter.notifyDataSetChanged();
        list.setSelection(0);
    }

    private final class Row extends LinearLayout {
        final ImageView category=new ImageView(a),mark=new ImageView(a);
        final TextView name=a.txt("",15,WHITE,true),caption=a.txt("",12,MUTED,false);
        Row(){
            super(a);
            setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
            setPadding(a.dp(11),a.dp(10),a.dp(10),a.dp(10));
            category.setScaleType(ImageView.ScaleType.CENTER);
            addView(category,a.lp(a.dp(40),a.dp(40)));a.gap(this,12);
            LinearLayout label=a.box(1);
            label.addView(name,a.fill());a.gap(label,4);label.addView(caption,a.fill());
            addView(label,a.flex());a.gap(this,6);
            addView(mark,a.lp(a.dp(21),a.dp(21)));
        }
        void bind(Effect e){
            int tint=a.color(e.id);
            boolean picked=e.id==current;
            category.setBackground(a.panel((tint&0xffffff)|0x22000000,11));
            category.setImageDrawable(new Glyph(a,"fx"+e.group,tint,24));
            name.setText(e.name);name.setTextColor(picked?ACC:WHITE);
            caption.setText(e.caption);
            mark.setImageDrawable(new Glyph(a,picked?"check":"right",picked?ACC:MUTED,20));
            mark.setContentDescription(picked?"Текущий эффект":null);
            setBackground(new RippleDrawable(ColorStateList.valueOf(ROW),
                a.panel(picked?0xff163242:PANEL,13),null));
        }
    }
    private final class Results extends BaseAdapter {
        public int getCount(){return matches.size();}
        public Effect getItem(int index){return matches.get(index);}
        public long getItemId(int index){return getItem(index).id;}
        public View getView(int index,View view,ViewGroup parent){
            Row row=view instanceof Row?(Row)view:new Row();row.bind(getItem(index));return row;
        }
    }

    private void pick(int id){
        if(!isShowing()||a.isFinishing()||a.isDestroyed())return;
        if(a.presets!=session||a.demo!=demo||a.link!=link||(!demo&&link==null)||
           a.selected!=slot||a.type[slot]!=current||a.tunerPage||a.extra!=null){
            dismiss();a.toast("Цепочка изменилась. Выбери блок заново.");return;
        }
        if(!a.sameView(shown)){dismiss();return;}
        if(a.busy||!a.editable){a.toast("Подожди, пока блок станет доступен.");return;}
        dismiss();
        if(id!=current)a.confirm(id);
    }
    private void hideKeyboard(){
        if(search==null||search.getWindowToken()==null)return;
        InputMethodManager im=(InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if(im!=null)im.hideSoftInputFromWindow(search.getWindowToken(),0);
        search.clearFocus();
    }
    @Override public void dismiss(){hideKeyboard();super.dismiss();}
}
