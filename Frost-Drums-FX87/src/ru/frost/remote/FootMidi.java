package ru.frost.remote;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.media.midi.*;
import android.os.*;
import java.io.Closeable;
import java.io.IOException;
import java.util.*;

/** User-selected, receive-only BLE MIDI connection. No GATT writes or GP-5 transport. */
final class FootMidi {
    static final class Choice {
        final BluetoothDevice device;
        final String name;
        Choice(BluetoothDevice device,String name){this.device=device;this.name=name;}
    }
    private static final ParcelUuid SERVICE=ParcelUuid.fromString("03b80e5a-ede8-4b33-a751-6ce34ec4c700");
    private final Context app;
    private final Runnable redraw;
    private final FootInput.Sink sink;
    // Dedicated handler so late opens can still close after the activity is destroyed.
    private final Handler main=new Handler(Looper.getMainLooper());
    private BluetoothLeScanner scanner;
    private ScanCallback scan;
    private MidiManager manager;
    private MidiManager.DeviceCallback watcher;
    private MidiDevice device;
    private MidiOutputPort output;
    private MidiReceiver receiver;
    private volatile int generation;
    private boolean opening;
    final Map<String,Choice> found=new LinkedHashMap<>();
    String state="Педаль MIDI не подключена";

    FootMidi(Context context,Runnable redraw,FootInput.Sink sink){
        app=context.getApplicationContext();
        this.redraw=redraw;
        this.sink=sink;
    }
    boolean scanning(){return scan!=null;}
    boolean opening(){return opening;}
    boolean connected(){return output!=null;}
    private void status(String text){state=text;redraw.run();}
    private final Runnable finishSearch=()->{
        stopSearch();
        status(found.isEmpty()?"Нет MIDI-педалей. Проверь режим BLE MIDI и повтори поиск.":"Выбери свою педаль");
    };
    private final Runnable expire=()->disconnect("Нет ответа от педали. Повтори подключение.");

    private void stopSearch(){
        main.removeCallbacks(finishSearch);
        ScanCallback old=scan;
        scan=null;
        if(old!=null&&scanner!=null)try{scanner.stopScan(old);}catch(RuntimeException ignored){}
        scanner=null;
    }
    void cancelSearch(){
        stopSearch();found.clear();
        if(!opening&&!connected())status("Педаль MIDI не подключена");
    }
    void search(){
        if(connected()||opening||scanning())return;
        found.clear();
        try{
            manager=(MidiManager)app.getSystemService(Context.MIDI_SERVICE);
            if(manager==null){status("В этой системе нет поддержки MIDI. Используй клавиатуру HID.");return;}
            BluetoothManager bm=(BluetoothManager)app.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter=bm==null?null:bm.getAdapter();
            if(adapter==null||!adapter.isEnabled()){status("Включи Bluetooth на телефоне.");return;}
            scanner=adapter.getBluetoothLeScanner();
            if(scanner==null){status("Поиск Bluetooth LE недоступен.");return;}
            scan=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult result){
                    main.post(()->{if(scan==this)consider(result);});
                }
                @Override public void onScanFailed(int error){
                    main.post(()->{
                        if(scan!=this)return;
                        stopSearch();status("Ошибка поиска "+error+". Повтори через несколько секунд.");
                    });
                }
            };
            // Some Chocolate units advertise a controller name without the service UUID.
            scanner.startScan(null,new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scan);
            main.postDelayed(finishSearch,12000);
            status("Ищу MIDI-педали рядом…");
        }catch(RuntimeException error){
            stopSearch();status("Поиск недоступен. Проверь разрешения Bluetooth.");
        }
    }
    private void consider(ScanResult result){
        if(result==null||result.getDevice()==null||found.size()>=24)return;
        try{
            BluetoothDevice d=result.getDevice();
            String address=d.getAddress();
            ScanRecord record=result.getScanRecord();
            if(address==null||record==null)return;
            String advertised=record.getDeviceName();
            if(FootInput.excluded(advertised)){
                if(found.remove(address)!=null)redraw.run();
                return;
            }
            if(found.containsKey(address))return;
            List<ParcelUuid> ids=record.getServiceUuids();
            boolean midi=ids!=null&&ids.contains(SERVICE);
            if(!midi&&!FootInput.pedal(advertised))return;
            String cached=d.getName();
            if(FootInput.excluded(cached))return;
            String name=advertised==null||advertised.trim().isEmpty()?cached:advertised;
            if(name==null||name.trim().isEmpty())return; // Do not offer anonymous MIDI devices.
            name=name.replace('\n',' ').replace('\r',' ').trim();
            if(name.length()>36)name=name.substring(0,36);
            String suffix=address.substring(Math.max(0,address.length()-5));
            found.put(address,new Choice(d,name+"  ·  "+suffix));
            redraw.run();
        }catch(SecurityException denied){stopSearch();status("Проверь разрешение на устройства поблизости.");}
    }
    void connect(Choice choice){
        if(manager==null||!found.containsValue(choice)||connected()||opening)return;
        stopSearch();found.clear();
        final int token=++generation;
        try{
            if(FootInput.excluded(choice.name)||FootInput.excluded(choice.device.getName())){
                status("Выбери MIDI-футсвитч.");return;
            }
            opening=true;
            status("Подключаю "+choice.name+"…");
            main.postDelayed(expire,14000);
            manager.openBluetoothDevice(choice.device,d->opened(token,d,choice.name),main);
        }catch(RuntimeException e){disconnect("Не удалось открыть Bluetooth MIDI.");}
    }
    @SuppressWarnings("deprecation")
    private void opened(int token,MidiDevice d,String name){
        if(token!=generation||!opening){release(d);return;}
        main.removeCallbacks(expire);opening=false;
        device=d;
        if(d==null){disconnect("Педаль не ответила. Проверь режим BLE MIDI.");return;}
        try{
            MidiDeviceInfo info=d.getInfo();
            if(info==null||info.getType()!=MidiDeviceInfo.TYPE_BLUETOOTH||info.getOutputPortCount()==0
                    ||FootInput.excluded(info.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME))){
                disconnect("На педали нет доступного выхода MIDI.");return;
            }
            int id=info.getId();
            watcher=new MidiManager.DeviceCallback(){
                @Override public void onDeviceRemoved(MidiDeviceInfo removed){
                    if(generation==token&&removed.getId()==id)disconnect("Связь с педалью прервалась.");
                }
            };
            if(Build.VERSION.SDK_INT>=33)
                manager.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM,main::post,watcher);
            else manager.registerDeviceCallback(watcher,main);
            output=d.openOutputPort(0);
            if(output==null){disconnect("Выход MIDI занят. Закрой другой MIDI-редактор.");return;}
            receiver=new MidiReceiver(){
                private final FootInput.Stream stream=new FootInput.Stream(this::receive);
                private int last;
                private long time;
                private void receive(int code){
                    long now=SystemClock.uptimeMillis();
                    if(token!=generation||(code==last&&now-time<60))return;
                    last=code;time=now;
                    main.post(()->{if(token==generation&&receiver==this)sink.press(code);});
                }
                @Override public synchronized void onSend(byte[] bytes,int off,int n,long stamp){
                    stream.receive(bytes,off,n);
                }
                @Override public synchronized void onFlush(){stream.reset();last=0;}
            };
            output.connect(receiver);
            status("Подключено  ·  "+name);
        }catch(RuntimeException error){disconnect("Не удалось открыть выход MIDI.");}
    }
    private static void release(Closeable c){
        if(c!=null)try{c.close();}catch(IOException|RuntimeException ignored){}
    }
    void disconnect(String message){
        ++generation;opening=false;
        stopSearch();found.clear();main.removeCallbacks(expire);
        if(watcher!=null)try{manager.unregisterDeviceCallback(watcher);}catch(RuntimeException ignored){}
        watcher=null;
        if(output!=null&&receiver!=null)try{output.disconnect(receiver);}catch(RuntimeException ignored){}
        release(output);release(device);
        receiver=null;output=null;device=null;
        status(message);
    }
}
