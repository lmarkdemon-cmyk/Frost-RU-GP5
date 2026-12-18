package ru.frost.remote;
import android.app.*;
import android.view.*;
import android.widget.*;

import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="ru-rRU-w360dp-h740dp")
public class EditorScreenTest {
 static View find(View v,String text){
    if(v instanceof TextView&&((TextView)v).getText().toString().contains(text))return v;
    if(v instanceof ViewGroup){
        ViewGroup g=(ViewGroup)v;
        for(int i=0;i<g.getChildCount();i++){View result=find(g.getChildAt(i),text);if(result!=null)return result;}
    }
    return null;
 }
 static void openMore(MainActivity a,String text){
    find(a.nav,"Ещё").performClick();
    assertTrue(a.menu.isShowing());
    View entry=find(a.menu.getWindow().getDecorView(),text);
    assertNotNull(entry);entry.performClick();
 }
 @Test public void visibleSlotsAndDial(){
    try(ActivityController<MainActivity> life=Robolectric.buildActivity(MainActivity.class).setup()){
        MainActivity a=life.get();a.demo();
        int w=a.dp(360),h=a.dp(700);
        a.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        a.root.layout(0,0,w,h);
        View card=(View)find(a.body,"BLEND").getParent();
        assertTrue(card.getHeight()>=a.dp(48));
        find(a.body,"Цепочка").performClick();assertTrue(a.foldedChain);
        find(a.body,"Цепочка").performClick();assertFalse(a.foldedChain);
        find(a.nav,"Тюнер").performClick();assertTrue(a.tunerPage);
        a.leaveTuner(false);assertFalse(a.tunerPage);
    }
 }
 @Test public void layout() throws Exception {
    try(ActivityController<MainActivity> life=Robolectric.buildActivity(MainActivity.class).setup()){
      MainActivity a=life.get();
      assertNotNull("assets",a.effects);
      View button=find(a.body,"Chocolate Plus");assertNotNull(button);button.performClick();
      ChocolatePanel p=a.chocolate; assertTrue(p.window.isShowing());
      assertFalse(p.write.isEnabled());
      p.set(0,Chocolate.cc(88,127));
      p.set(2,Chocolate.toggle(86));p.set(12,Chocolate.cc(89,33));
      assertNotNull(find(p.content,"Тюнер"));
      p.window.dismiss();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();assertNull(a.chocolate);
      find(a.body,"Chocolate Plus").performClick();
      p=a.chocolate;assertEquals(Chocolate.cc(89,33),p.draft[12]);
      assertEquals(Chocolate.toggle(86),p.draft[2]);
      p.scene(0,false,0);
      AlertDialog scene=ShadowAlertDialog.getLatestAlertDialog();assertTrue(scene.isShowing());
      assertEquals(6,scene.getListView().getCount());scene.dismiss();
      p.base=new ChocWire.Snapshot("FootCtrlPlus_012",0,3,new byte[Chocolate.GROUP]);
      p.render();assertTrue(p.write.isEnabled());
      p.write.performClick();
      AlertDialog verify=ShadowAlertDialog.getLatestAlertDialog();
      assertTrue(verify.isShowing());
      assertTrue(Shadows.shadowOf(verify).getMessage().toString().contains("A, B, C"));
      assertTrue(Shadows.shadowOf(verify).getMessage().toString().contains("Тюнер"));
      verify.dismiss();
      p.reset();
      ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      assertFalse(p.write.isEnabled());
      p.profiles();assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());ShadowAlertDialog.getLatestAlertDialog().dismiss();
      p.window.dismiss();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();a.demo();openMore(a,"Chocolate Plus");
      a.chocolate.window.dismiss();assertTrue(a.demo);
    }
 }

 @Test public void chainSceneAndBrowser(){
    try(ActivityController<MainActivity> life=Robolectric.buildActivity(MainActivity.class).setup()){
      MainActivity a=life.get();a.demo();
      find(a.body,"Порядок и CTL").performClick();
      Deck d=(Deck)a.extra;assertNotNull(find(d.content,"Перетащи"));
      d.ctl=1;d.move(0,1);d.applyChain(true);
      assertEquals(1,a.demoCtl);assertFalse(a.enabled[0]);assertEquals(0,a.order[1]);
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      find(a.nav,"Сцены").performClick();
      d=(Deck)a.extra;assertNotNull(find(d.content,"Журнал MIDI"));
      assertEquals(1,d.state.ctl);
      d.applyScene(2);assertFalse(a.enabled[1]);assertTrue(a.enabled[0]);
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      find(a.nav,"Пресеты").performClick();d=(Deck)a.extra;
      assertEquals(59,d.list[59].id);assertNotNull(find(d.content,"60   "));
      d.close();
    }
 }
 @Test public void archives() throws Exception {
    String sample=System.getProperty("fx87.sample");
    byte[] glb=new byte[4032];R8.put(glb,0,0x14746);R8.put(glb,60,R8.crc(glb,0,60));
    R8.Block seed=new R8.Block(27);seed.exists=true;System.arraycopy(glb,0,seed.data,0,4032);
    byte[] bytes=sample==null?Vault.archive(new R8.Block[]{seed}):java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(sample));
    java.util.Map<Integer,byte[]> orig=Vault.decode(bytes);
    R8.Block[] all=new R8.Block[28];
    for(int i=0;i<all.length;i++){
        R8.Block b=all[i]=new R8.Block(i);
        if(!orig.containsKey(i))continue;
        b.exists=true;
        System.arraycopy(orig.get(i),0,b.data,0,b.data.length);
        assertEquals(13,b.begin(41,b.data).length);
    }
    java.util.Map<Integer,byte[]> out=Vault.decode(Vault.archive(all));
    assertEquals(orig.keySet(),out.keySet());for(int i:orig.keySet())assertArrayEquals(orig.get(i),out.get(i));
    java.util.Map<Integer,byte[]> undo=Vault.decode(Vault.archive(all,java.util.Arrays.asList(11,25)));
    assertTrue(undo.containsKey(11)&&undo.containsKey(25));
    R8.SetSongs s=new R8.SetSongs();
    R8.Song song=new R8.Song("Test");song.add("Intro",0);song.add("Solo",59);
    s.songs.add(song);s.order.add(song);s.order.add(song);
    byte[] result=s.build(out.get(27));R8.validate(27,result);
    R8.SetSongs copy=R8.SetSongs.read(result);
    assertEquals(copy.order.get(0),copy.order.get(1));
    assertEquals(59,copy.order.get(0).presets.get(1).intValue());
    result[88]^=16;
    try{R8.validate(27,result);fail();}catch(IllegalArgumentException expected){}
 }

 static class HostLink extends Link {
    final MainActivity app;
    final Process p;
    final java.io.PrintWriter tx;
    final java.io.BufferedReader rx;
    boolean waiting;
    HostLink(MainActivity a,String bridge)throws Exception{
       super(a,a);app=a;
       p=new ProcessBuilder("python","-u",bridge,System.getProperty("fx87.sample",""))
          .redirectError(ProcessBuilder.Redirect.INHERIT).start();
       tx=new java.io.PrintWriter(p.getOutputStream(),true);
       rx=new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
    }
    @Override void close(){tx.close();p.destroy();}
    @Override boolean idle(){return !waiting;}
    @Override void ask(int... q){
       assertTrue(idle());waiting=true;
       StringBuilder request=new StringBuilder();
       for(int b:q)request.append(Integer.toHexString(256+(b&255)).substring(1));
       tx.println(request);
       try{
          String r=rx.readLine();assertNotNull("host fixture failed",r);
          int[] raw=new int[r.length()/2];
          for(int i=0;i<raw.length;i++)raw[i]=Integer.parseInt(r.substring(i*2,i*2+2),16);
          Wire wire=new Wire();byte[] v=null;
          for(byte[] segment:Wire.packets(321,raw))v=wire.accept(segment);
          assertNotNull(v);assertEquals(q[1],v[1]);
          byte[] msg=v;
          app.main.post(()->{waiting=false;app.reply(msg);});
       }catch(java.io.IOException e){throw new AssertionError(e);}
    }
 }
 static void advance(int ms){Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
 @Test public void controllerFixture() throws Exception {
    String bridge=System.getProperty("fx87.bridge");Assume.assumeNotNull(bridge);
    try(ActivityController<MainActivity> life=Robolectric.buildActivity(MainActivity.class).setup()){
        MainActivity a=life.get();
        a.link=new HostLink(a,bridge);a.opened();advance(30);assertFalse(a.busy);assertEquals(4,a.presets.preset);
        find(a.nav,"Пресеты").performClick();advance(50);
        Deck d=(Deck)a.extra;
        assertNotNull(d.info.getText().toString(),d.list[59]);assertTrue(d.list[4].used);d.close();advance(10);
        find(a.body,"Порядок и CTL").performClick();advance(50);
        d=(Deck)a.extra;
        assertNotNull(d.state);int first=a.order[0],bit=1<<first;
        d.move(0,1);d.ctl=bit;find(d.footer,"Применить порядок").performClick();
        advance(650);assertNull(d.info.getText().toString(),a.extra);assertEquals(first,a.order[1]);
        find(a.nav,"Сцены").performClick();advance(20);
        d=(Deck)a.extra;assertEquals(bit,d.state.ctl);
        find(d.content,"Общий байпас").performClick();advance(20);
        assertTrue(d.state.bypass);find(d.content,"Вернуть звук").performClick();advance(20);
        assertFalse(d.state.bypass);
        d.applyScene(2);advance(600);assertTrue(a.enabled[first]);assertFalse(a.enabled[a.order[0]]);
        find(a.nav,"Пресеты").performClick();advance(30);d=(Deck)a.extra;
        d.save(d.list[4],false);
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();advance(750);
        assertNull(d.info.getText().toString(),a.extra);
        openMore(a,"Память и копии");advance(20);Vault v=(Vault)a.extra;
        v.browse(1);advance(100);assertNotNull(v.info.getText().toString(),find(v.content,"63   "));
        v.browse(2);advance(100);assertNotNull(v.info.getText().toString(),find(v.content,"42   "));
        R8.Block[][] snap=new R8.Block[1][];
        v.scan(all->snap[0]=all);advance(200);
        assertNotNull(v.info.getText().toString(),snap[0]);assertTrue(Vault.decode(Vault.archive(snap[0])).containsKey(0));
        R8.Block amp=snap[0][6],cab=snap[0][13];
        assertTrue(amp.exists&&cab.exists);
        assertTrue(RemoteWire.modelUsable(java.util.Arrays.copyOfRange(amp.data,400,800)));
        byte[] wav=Vault.wav(java.util.Arrays.copyOf(cab.data,1048));
        assertEquals(2092,wav.length);
        assertEquals(.1f,Float.intBitsToFloat(R8.word(wav,44)),1e-6f);
        int irSlot=-1;
        for(int i=0;i<9;i++)if(a.type[i]==3)irSlot=i;
        if(irSlot>=0){
           v.applyCab(irSlot,1,R8.word(cab.data,1044));advance(15);
           ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();advance(1000);
           assertNull(v.info.getText().toString(),a.extra);
           openMore(a,"Память и копии");advance(35);
           Vault picker=(Vault)a.extra;
           assertEquals(1,picker.state.cab[irSlot]);picker.applyCab(irSlot,0,0);advance(15);
           ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();advance(1000);
           assertNull(picker.info.getText().toString(),a.extra);
           v=new Vault(a);v.home();advance(35);assertEquals(0,v.state.cab[irSlot]);
        }
        R8.Block g=snap[0][27];
        if(g.exists){
            R8.SetSongs z=new R8.SetSongs();R8.Song s=new R8.Song("demo");s.add("intro",4);z.songs.add(s);z.order.add(s);
            boolean[] verified={false};v.writeBlock(g,z.build(g.data),()->verified[0]=true);advance(200);
            assertTrue(v.info.getText().toString(),verified[0]);
            v.setlist();advance(100);assertEquals("demo",v.songs.order.get(0).name);
            v.scan(all->fail("cancel ignored"));v.cancelRead.performClick();advance(50);
            assertNull(v.cancelRead);assertFalse(v.pending);
        }
        v.close();
    }
 }
}