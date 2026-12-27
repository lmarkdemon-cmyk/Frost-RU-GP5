package ru.frost.remote;

import android.content.Context;
import android.media.midi.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Short lived USB session. Uses Android's USB-MIDI driver, independent of the BLE pedal connection. */
final class ChocUsb implements ChocWire.Port, AutoCloseable {
    private final MidiDevice device;
    private MidiInputPort tx;
    private MidiOutputPort rx;
    private final ChocWire.Frames parser=new ChocWire.Frames();
    private final BlockingQueue<byte[]> replies=new ArrayBlockingQueue<>(8);
    private final MidiReceiver receiver=new MidiReceiver(){
        @Override public synchronized void onSend(byte[] data,int start,int count,long when){
            for(int i=start;i<start+count;i++){
                byte[] packet=parser.feed(data[i]);
                if(packet!=null)replies.offer(packet);
            }
        }
    };
    private static MidiDeviceInfo choose(MidiManager manager)throws IOException{
        Collection<MidiDeviceInfo> devices;
        if(Build.VERSION.SDK_INT>=33)devices=manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM);
        else devices=Arrays.asList(manager.getDevices());
        MidiDeviceInfo found=null;
        for(MidiDeviceInfo dev:devices){
            if(dev.getType()!=MidiDeviceInfo.TYPE_USB||dev.getInputPortCount()<1||dev.getOutputPortCount()<1)continue;
            Bundle b=dev.getProperties();
            String label=(b.getString(MidiDeviceInfo.PROPERTY_NAME,"")+" "+b.getString(MidiDeviceInfo.PROPERTY_PRODUCT,""))
                .toLowerCase(Locale.ROOT).replace(" ","");
            if(!label.contains("footctrl")&&!label.contains("chocolate"))continue;
            if(found!=null)throw new IOException("Подключи только один Chocolate Plus.");
            found=dev;
        }
        if(found==null)throw new IOException("Chocolate Plus не найден. Выбери U и подключи порт USB к телефону через OTG. Закрой другие MIDI-редакторы.");
        return found;
    }
    private static void release(Closeable c){try{if(c!=null)c.close();}catch(IOException ignored){}}
    private static final class Opening implements MidiManager.OnDeviceOpenedListener {
        final CountDownLatch done=new CountDownLatch(1);
        boolean closed;
        MidiDevice result;
        @Override public synchronized void onDeviceOpened(MidiDevice d){
            if(closed)release(d);else result=d;
            done.countDown();
        }
        synchronized MidiDevice take(){closed=true;MidiDevice d=result;result=null;return d;}
    }
    static ChocUsb open(Context ctx)throws IOException{
        MidiManager manager=(MidiManager)ctx.getSystemService(Context.MIDI_SERVICE);
        if(manager==null)throw new IOException("Системная поддержка USB MIDI недоступна.");
        Opening pending=new Opening();
        manager.openDevice(choose(manager),pending,new Handler(Looper.getMainLooper()));
        try{
            if(!pending.done.await(5,TimeUnit.SECONDS))throw new IOException("Нет ответа от USB MIDI.");
            MidiDevice d=pending.take();
            if(d==null)throw new IOException("Не удалось открыть Chocolate Plus.");
            return new ChocUsb(d);
        }catch(InterruptedException e){throw new InterruptedIOException();}
        finally{release(pending.take());}
    }
    private ChocUsb(MidiDevice d)throws IOException{
        device=d;
        try{
            rx=device.openOutputPort(0);tx=device.openInputPort(0);
            if(tx==null||rx==null)throw new IOException("Порт MIDI занят. Закрой другие приложения.");
            rx.connect(receiver);
        }catch(IOException|RuntimeException ex){close();throw ex;}
    }
    @Override public byte[] exchange(byte[] frame,int timeoutMs)throws IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        replies.clear();
        tx.send(frame,0,frame.length);
        try{return replies.poll(timeoutMs,TimeUnit.MILLISECONDS);}
        catch(InterruptedException e){throw new InterruptedIOException();}
    }
    @Override public void close(){
        if(rx!=null)rx.disconnect(receiver);
        release(tx);release(rx);release(device);
    }
}
