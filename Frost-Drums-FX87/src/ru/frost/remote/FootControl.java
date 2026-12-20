package ru.frost.remote;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.HashSet;
import static android.view.KeyEvent.*;
import static ru.frost.remote.MainActivity.*;

/** Local player controls. All assignments and transport callbacks run on Main. */
final class FootControl {
    static final int PERMISSION=7114;
    private static final String[] ACTION={"Старт / стоп","Стоп","Набить темп"};
    private static final int[] CODES={KEYCODE_SPACE,KEYCODE_PAGE_DOWN,KEYCODE_PAGE_UP,
            KEYCODE_MEDIA_PLAY_PAUSE,KEYCODE_MEDIA_STOP,KEYCODE_MEDIA_PREVIOUS,KEYCODE_MEDIA_NEXT,
            KEYCODE_DPAD_LEFT,KEYCODE_DPAD_RIGHT,KEYCODE_ENTER};
    private static final String[] KEYS={"Пробел","Page Down","Page Up","Медиа · старт / пауза",
            "Медиа · стоп","Медиа · назад","Медиа · вперёд","Стрелка влево","Стрелка вправо","Enter"};
    private static final int[] TYPES={FootInput.CC,FootInput.PC,FootInput.NOTE};
    private static final String[] TYPE_NAMES={"CC","PC","Нота"};
    private final MainActivity a;
    private final Runnable[] controls;
    private final int[] hid=new int[3], midi=new int[3];
    private final HashSet<Long> held=new HashSet<>();
    private final FootMidi link;
    private final SharedPreferences prefs;
    private boolean enabled,requesting,closed;
    private Dialog window;
    private AlertDialog menu;
    private TextView notice,cancel,search,state,hidSwitch;
    private TextView[] keys,notes;
    private LinearLayout results;
    private int learn=-1;
    private boolean learnMidi;

    FootControl(MainActivity a,Runnable toggle,Runnable stop,Runnable tap){
        this.a=a;controls=new Runnable[]{toggle,stop,tap};
        prefs=a.getSharedPreferences("foot.v1",Context.MODE_PRIVATE);
        enabled=prefs.getBoolean("hid",true);
        for(int i=0;i<ACTION.length;i++){
            int key=prefs.getInt("key"+i,CODES[i]);
            if(allowed(key))FootInput.assign(hid,i,key);
            FootInput.assign(midi,i,FootInput.validMidi(prefs.getInt("midi"+i,0)));
        }
        link=new FootMidi(a,this::connection,code->pressed(true,code));
    }
    private void save(){
        SharedPreferences.Editor e=prefs.edit().putBoolean("hid",enabled);
        for(int i=0;i<ACTION.length;i++)e.putInt("key"+i,hid[i]).putInt("midi"+i,midi[i]);
        e.apply();
    }
    private static boolean allowed(int key){
        for(int k:CODES)if(k==key)return true;
        return key>=KEYCODE_A&&key<=KEYCODE_Z||key>=KEYCODE_0&&key<=KEYCODE_9
                ||key>=KEYCODE_F1&&key<=KEYCODE_F12||key>=KEYCODE_NUMPAD_0&&key<=KEYCODE_NUMPAD_9
                ||key==KEYCODE_NUMPAD_ENTER||key==KEYCODE_DPAD_UP||key==KEYCODE_DPAD_DOWN
                ||key==KEYCODE_DPAD_CENTER||key==KEYCODE_MOVE_HOME||key==KEYCODE_MOVE_END
                ||key==KEYCODE_MEDIA_PLAY||key==KEYCODE_MEDIA_PAUSE||key==KEYCODE_TAB
                ||KeyEvent.isGamepadButton(key);
    }
    private static boolean external(InputDevice device){
        if(device==null||device.isVirtual()||device.getId()<=0)return false;
        if(Build.VERSION.SDK_INT>=29)return device.isExternal();
        // Android 6–9 has no public isExternal(). Only accept identifiable
        // HID hardware or a physical alphabetic keyboard on these releases.
        return device.getKeyboardType()==InputDevice.KEYBOARD_TYPE_ALPHABETIC
                ||(device.getVendorId()!=0&&device.getProductId()!=0&&
                    (device.supportsSource(InputDevice.SOURCE_KEYBOARD)
                    ||device.supportsSource(InputDevice.SOURCE_GAMEPAD)));
    }
    private boolean active(){
        return !closed&&a.foreground&&!a.isFinishing()&&!a.isDestroyed();
    }
    boolean key(KeyEvent event){
        if(!active())return false;
        int code=event.getKeyCode();
        if(!allowed(code))return false; // never bind volume, power, back or system keys
        long id=((long)event.getDeviceId()<<32)|code;
        if(event.getAction()==ACTION_UP)return held.remove(id);
        if(event.getAction()!=ACTION_DOWN||event.isCanceled()||event.isCtrlPressed()
                ||event.isMetaPressed()||event.isAltPressed())return false;
        View focus=window==null?a.getCurrentFocus():window.getCurrentFocus();
        if(focus!=null&&focus.onCheckIsTextEditor())return false;
        boolean learning=learn>=0&&!learnMidi;
        if(!learning&&(!enabled||FootInput.action(hid,code)<0))return false;
        if(!external(event.getDevice()))return false;
        if(event.getRepeatCount()==0&&held.add(id))pressed(false,code);
        return true;
    }
    private static String label(boolean isMidi,int code){
        if(code==0)return "Назначить";
        if(isMidi){
            int kind=code>>>8&240;
            String type=kind==FootInput.CC?"CC":kind==FootInput.PC?"PC":"Нота";
            return type+" "+(code&127)+" · кан. "+((code>>>8&15)+1);
        }
        for(int i=0;i<CODES.length;i++)if(code==CODES[i])return KEYS[i];
        return KeyEvent.keyCodeToString(code).replace("KEYCODE_","").replace('_',' ');
    }
    private void pressed(boolean isMidi,int code){
        if(!active())return;
        int action=FootInput.action(isMidi?midi:hid,code);
        if(window==null){
            if(action>=0)controls[action].run();
        }else if(menu==null){
            // Settings double as a monitor. Never play or stop while learning.
            if(learn>=0){
                if(isMidi==learnMidi)bind(isMidi,learn,code);
            }else message(label(isMidi,code)+"  ·  "+(action<0?"Свободно":ACTION[action]));
        }
    }
    private void bind(boolean isMidi,int index,int code){
        int[] map=isMidi?midi:hid;
        int old=FootInput.action(map,code);
        FootInput.assign(map,index,code);
        if(!isMidi&&code!=0)enabled=true;
        save();learn=-1;refresh();
        String result=code==0?"Назначение снято":label(isMidi,code);
        if(old>=0&&old!=index)result+="  ·  снято с «"+ACTION[old]+"»";
        message(ACTION[index]+"  ·  "+result);
    }
    private void message(String s){if(window!=null)notice.setText(s);}
    private void learn(boolean isMidi,int index){
        if(isMidi&&!link.connected()){message("Сначала подключи MIDI-педаль ниже.");return;}
        learn=index;learnMidi=isMidi;refresh();
        message(ACTION[index]+"  ·  нажми "+(isMidi?"кнопку MIDI-педали":"внешнюю клавишу"));
    }
    private void cancelLearn(){
        learn=-1;refresh();message("Проверь кнопки здесь. Для управления плеером нажми «Готово».");
    }
    private void refresh(){
        if(window==null)return;
        hidSwitch.setText(enabled?"HID включён":"HID выключен");
        hidSwitch.setTextColor(enabled?ACC:MUTED);
        cancel.setVisibility(learn<0?View.GONE:View.VISIBLE);
        for(int i=0;i<ACTION.length;i++){
            style(keys[i],false,i,hid[i]);
            style(notes[i],true,i,midi[i]);
        }
    }
    private void style(TextView button,boolean isMidi,int index,int code){
        boolean waiting=index==learn&&isMidi==learnMidi;
        String s=waiting?"Жду нажатия…":label(isMidi,code);
        button.setText(s);
        button.setTextColor(waiting?AMBER:code==0?MUTED:WHITE);
        button.setContentDescription(ACTION[index]+(isMidi?", MIDI, ":", HID, ")+s);
    }
    private void popup(AlertDialog dialog){
        menu=dialog;
        dialog.setOnDismissListener(d->{if(menu==dialog)menu=null;});
        dialog.show();
    }
    private void choose(boolean isMidi,int index){
        cancelLearn();
        String[] options=new String[isMidi?3:KEYS.length+2];
        options[0]="Обучить нажатием";
        if(isMidi)options[1]="Тип, канал и номер…";
        else System.arraycopy(KEYS,0,options,1,KEYS.length);
        options[options.length-1]="Снять назначение";
        popup(new AlertDialog.Builder(a).setTitle(ACTION[index]+(isMidi?" · MIDI":" · HID"))
                .setItems(options,(d,i)->{
                    if(i==0)learn(isMidi,index);
                    else if(i==options.length-1)bind(isMidi,index,0);
                    else if(isMidi)manual(index);
                    else bind(false,index,CODES[i-1]);
                }).setNegativeButton("Отмена",null).create());
    }
    private NumberPicker picker(LinearLayout row,int min,int max,int value){
        NumberPicker p=new NumberPicker(a);
        p.setMinValue(min);p.setMaxValue(max);p.setValue(value);
        p.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        p.setWrapSelectorWheel(false);row.addView(p,a.flex());
        return p;
    }
    private void manual(int index){
        int old=midi[index];
        LinearLayout box=a.box(1),titles=a.box(0),row=a.box(0);
        box.setPadding(a.dp(12),a.dp(8),a.dp(12),0);
        for(String s:new String[]{"Тип","Канал","Номер"}){
            TextView t=a.txt(s,13,MUTED,true);t.setGravity(Gravity.CENTER);titles.addView(t,a.flex());
        }
        box.addView(titles,a.fill());box.addView(row,a.fill());
        int type=old>>>8&240;
        NumberPicker kind=picker(row,0,2,type==FootInput.PC?1:type==FootInput.NOTE?2:0);
        kind.setDisplayedValues(TYPE_NAMES);
        NumberPicker channel=picker(row,1,16,(old>>>8&15)+1),num=picker(row,0,127,old&127);
        popup(new AlertDialog.Builder(a).setTitle(ACTION[index]+" · MIDI").setView(box)
                .setNegativeButton("Отмена",null).setPositiveButton("Назначить",(d,w)->
                    bind(true,index,FootInput.code(TYPES[kind.getValue()],channel.getValue()-1,num.getValue())))
                .create());
    }
    private void connection(){
        if(window==null)return;
        if(learn>=0&&learnMidi&&!link.connected())cancelLearn();
        state.setText(link.state);
        state.setTextColor(link.connected()?ACC:MUTED);
        search.setText(link.connected()?"Отключить педаль":link.opening()?"Отменить подключение":
                link.scanning()?"Остановить поиск":"Найти MIDI-педаль");
        results.removeAllViews();
        for(FootMidi.Choice c:link.found.values()){
            a.gap(results,6);
            results.addView(a.button(c.name,false,v->link.connect(c)),a.fill());
        }
    }
    private void bluetooth(){
        if(requesting)return;
        if(link.connected()||link.opening()){link.disconnect("Педаль отключена");return;}
        if(link.scanning()){link.cancelSearch();return;}
        String[] permissions=Build.VERSION.SDK_INT>=31?
                new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"}:
                new String[]{"android.permission.ACCESS_FINE_LOCATION"};
        for(String p:permissions)if(a.checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED){
            requesting=true;
            try{a.requestPermissions(permissions,PERMISSION);}
            catch(RuntimeException denied){permission(false);}
            return;
        }
        link.search();
    }
    void permission(boolean granted){
        if(!requesting)return;
        requesting=false;
        if(closed||window==null||!window.isShowing())return;
        if(granted)link.search();
        else message(Build.VERSION.SDK_INT>=31?"Разреши доступ к устройствам поблизости.":
                "Для поиска BLE разреши геолокацию и включи её на телефоне.");
    }
    private void mappings(LinearLayout card,boolean isMidi){
        for(int i=0;i<ACTION.length;i++){
            int index=i;
            LinearLayout row=a.box(0);
            TextView b=a.button("",false,v->choose(isMidi,index));
            (isMidi?notes:keys)[i]=b;
            row.addView(a.txt(ACTION[i],14,WHITE,true),a.flex());
            row.addView(b,new LinearLayout.LayoutParams(0,-2,1.35f));
            a.gap(card,7);card.addView(row,a.fill());
        }
    }
    private LinearLayout card(LinearLayout list){
        LinearLayout panel=a.box(1);
        int p=a.dp(14);
        panel.setBackground(a.panel(PANEL,18));panel.setPadding(p,p,p,p);
        list.addView(panel,a.fill());a.gap(list,12);
        return panel;
    }
    void show(){
        if(closed||window!=null||a.isFinishing())return;
        Dialog d=window=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
        d.setOnKeyListener((dialog,key,event)->key(event));
        LinearLayout root=a.box(1),bar=a.box(0),list=a.box(1);
        root.setBackgroundColor(BG);
        root.setPadding(a.dp(14),a.dp(10),a.dp(14),a.dp(8));
        bar.addView(a.txt("Футсвитч",22,WHITE,true),a.flex());
        bar.addView(a.button("Готово",false,v->d.dismiss()));
        root.addView(bar,a.fill());a.gap(root,8);
        notice=a.txt("",13,ACC,false);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(notice,a.fill());
        cancel=a.button("Отменить обучение",false,v->cancelLearn());
        root.addView(cancel,a.fill());a.gap(root,10);
        ScrollView scroll=new ScrollView(a);scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        keys=new TextView[3];notes=new TextView[3];
        LinearLayout keyboard=card(list),head=a.box(0);
        head.addView(a.txt("Клавиатура",16,WHITE,true),a.flex());
        hidSwitch=a.button("",false,v->{enabled=!enabled;save();cancelLearn();});
        head.addView(hidSwitch);keyboard.addView(head,a.fill());a.gap(keyboard,6);
        keyboard.addView(a.txt("Подключи HID-педаль в настройках Bluetooth телефона. Нажми назначение, чтобы сменить клавишу.",13,MUTED,false));
        mappings(keyboard,false);
        LinearLayout ble=card(list);
        ble.addView(a.txt("Педаль MIDI",17,WHITE,true));a.gap(ble,7);
        ble.addView(a.txt("На Chocolate Plus выбери BLE MIDI. Найди педаль и нажми её имя. Настройки GP-5 не меняются.",13,MUTED,false));
        a.gap(ble,9);state=a.txt("",13,MUTED,true);ble.addView(state,a.fill());a.gap(ble,9);
        search=a.button("",true,v->bluetooth());ble.addView(search,a.fill());
        results=a.box(1);ble.addView(results,a.fill());
        mappings(ble,true);a.gap(ble,10);
        ble.addView(a.txt("Номера от 0 до 127. Для CC и нот нулевое значение означает отпускание.",12,MUTED,false));
        cancelLearn();connection();
        d.setContentView(root);
        d.setOnDismissListener(dialog->{
            if(window!=d)return;
            window=null;learn=-1;held.clear();link.cancelSearch();
            if(menu!=null)menu.dismiss();
            menu=null;keys=notes=null;results=null;notice=cancel=search=state=hidSwitch=null;
        });
        d.show();
        Window w=d.getWindow();
        w.setLayout(-1,-1);w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
    }
    void close(){
        closed=true;requesting=false;
        if(menu!=null)menu.dismiss();
        if(window!=null)window.dismiss();
        link.disconnect("Педаль отключена");held.clear();
    }
}
