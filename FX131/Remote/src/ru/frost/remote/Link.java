package ru.frost.remote;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.*;
import java.util.*;

@SuppressWarnings("deprecation")
class Link {
    interface Events {void status(String s);void opened();void closed(String s);void reply(byte[] b);void missed(int cmd);void controlSent();}
    private final Context ctx;
    private final Events ui;
    private final Handler h=new Handler(Looper.getMainLooper());
    private BluetoothLeScanner scan;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic midi;
    private final Wire wire=new Wire();
    private final ArrayDeque<byte[]> writes=new ArrayDeque<>();
    private int expected=-1,slot=-1;
    private boolean active,ready;
    private static final UUID SVC=UUID.fromString("03b80e5a-ede8-4b33-a751-6ce34ec4c700"),
        CHAR=UUID.fromString("7772e5db-3868-4112-a1a9-f2669d106bf3"),
        CCC=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    Link(Context context,Events events){ctx=context;ui=events;}
    private void onTimeout(){
        if(expected==1||expected==3||expected==4||(expected>=20&&expected<=26)||expected==28||(expected>=48&&expected<=62)||expected==32||expected==34){
            int cmd=expected;expected=-1;wire.reset();writes.clear();ui.missed(cmd);return;
        }
        fail(ready?"Нет ответа от GP-5. Подключись ещё раз.":scan!=null?
        "Frost не найдена. Проверь Bluetooth на педали и закрой другие MIDI-приложения.":"Не удалось подключиться. Поднеси телефон ближе и повтори.");
    }
    private final Runnable timeout=this::onTimeout;
    private void timer(long ms){h.removeCallbacks(timeout);h.postDelayed(timeout,ms);}
    private void fail(String s){if(active){close();ui.closed(s);}}
    void close(){
        active=ready=false;expected=-1;wire.reset();writes.clear();h.removeCallbacksAndMessages(null);
        try{if(scan!=null)scan.stopScan(scanner);}catch(RuntimeException ignored){}
        scan=null;
        BluetoothGatt old=gatt;gatt=null;midi=null;
        if(old!=null){try{old.disconnect();}catch(RuntimeException ignored){}try{old.close();}catch(RuntimeException ignored){}}
    }
    void start(){
        active=true;
        try{
            BluetoothManager mgr=(BluetoothManager)ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter=mgr==null?null:mgr.getAdapter();
            if(adapter==null||!adapter.isEnabled()){fail("Включи Bluetooth на телефоне.");return;}
            scan=adapter.getBluetoothLeScanner();
            if(scan==null){fail("Сканирование Bluetooth недоступно.");return;}
            ui.status("Ищу Frost поблизости…");timer(14000);
            scan.startScan(Collections.singletonList(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(SVC)).build()),
                new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scanner);
        }catch(RuntimeException e){fail("Нет доступа к Bluetooth. Проверь разрешения приложения.");}
    }
    private final ScanCallback scanner=new ScanCallback(){
        @Override public void onScanFailed(int code){h.post(()->fail("Ошибка поиска "+code+". Подожди несколько секунд и повтори."));}
        @Override public void onScanResult(int type,ScanResult r){
            h.post(()->{
                if(!active||scan==null||r.getScanRecord()==null)return;
                try{
                    String name=r.getScanRecord().getDeviceName();
                    if(name==null)name=r.getDevice().getName();
                    if(!"Frost".equalsIgnoreCase(name))return;
                    scan.stopScan(this);scan=null;
                    ui.status("Frost найдена. Подключаюсь…");timer(15000);
                    gatt=r.getDevice().connectGatt(ctx,false,callback,BluetoothDevice.TRANSPORT_LE);
                    if(gatt==null)fail("Не удалось открыть канал Bluetooth.");
                }catch(RuntimeException e){fail("Не удалось подключиться по Bluetooth.");}
            });
        }
    };
    private void event(BluetoothGatt g,Runnable r){h.post(()->{if(!active||gatt!=g)return;try{r.run();}catch(RuntimeException e){fail("Связь прервалась. Подключись ещё раз.");}});}
    private final BluetoothGattCallback callback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){event(g,()->{
            if(status!=0||state==BluetoothProfile.STATE_DISCONNECTED){fail("Педаль отключена. Код "+status);return;}
            if(state==BluetoothProfile.STATE_CONNECTED){
                ui.status("Открываю MIDI…");timer(12000);
                if(!g.discoverServices())fail("Не удалось найти MIDI.");
            }
        });}
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){event(g,()->{
            BluetoothGattService s=g.getService(SVC);
            if(status!=0||s==null||(midi=s.getCharacteristic(CHAR))==null){fail("Служба BLE MIDI не найдена.");return;}
            BluetoothGattDescriptor c=midi.getDescriptor(CCC);
            if(c==null||!g.setCharacteristicNotification(midi,true)){fail("Уведомления MIDI недоступны.");return;}
            c.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if(!g.writeDescriptor(c))fail("Не удалось включить ответы MIDI.");
        });}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){event(g,()->{
            if(status!=0||!CCC.equals(d.getUuid())){fail("Отказ при открытии MIDI.");return;}
            h.removeCallbacks(timeout);ready=true;
            h.postDelayed(()->{if(active&&ready)ui.opened();},300);
        });}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic ch,int status){event(g,()->{
            if(status!=0){fail("Не удалось передать MIDI. Код "+status);return;}
            if(expected==256){
                h.removeCallbacks(timeout);expected=-1;ui.controlSent();return;
            }
            if(!writes.isEmpty())h.postDelayed(Link.this::sendNext,36);
        });}
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic ch){
            byte[] value=ch.getValue();if(value==null)return;receive(g,value.clone());
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] value){receive(g,value.clone());}
    };
    private void receive(BluetoothGatt g,byte[] packet){event(g,()->{
        byte[] b=wire.accept(packet);
        if(b==null||b.length<3||Wire.u(b[1])!=expected)return;
        if(expected==20&&b.length>=4&&Wire.u(b[3])!=slot)return;
        if(expected==28&&!Telemetry.Levels.matches(slot,b))return;
        h.removeCallbacks(timeout);expected=-1;writes.clear();ui.reply(b);
    });}
    boolean idle(){return ready&&expected<0;}
    void tuner(boolean on,boolean fx131){
        if(!idle())return;
        expected=256;wire.reset();writes.clear();
        writes.add(Telemetry.cc((int)SystemClock.elapsedRealtime(),on,fx131));
        timer(2000);sendNext();
    }
    void ask(int... data){
        if(!idle())return;
        expected=data[1];slot=data.length>2?data[2]:-1;
        writes.clear();wire.reset();writes.addAll(Wire.packets((int)SystemClock.elapsedRealtime(),data));
        timer(expected==28&&(slot==Telemetry.Levels.MODE||slot==Telemetry.Levels.BLOCKS)?500:
            expected==1||expected==3||expected==4||expected==28?1250:4200);sendNext();
    }
    private void sendNext(){
        if(!active||!ready||writes.isEmpty())return;
        try{
            midi.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
            midi.setValue(writes.removeFirst());
            if(!gatt.writeCharacteristic(midi))fail("Канал Bluetooth занят. Повтори подключение.");
        }catch(RuntimeException ex){fail("Не удалось записать MIDI.");}
    }
}
