package ru.frost.remote;

import android.annotation.SuppressLint;
import android.net.Uri;
import android.webkit.*;
import android.util.Base64;
import android.view.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class LocalConverter {
    interface Events {void progress(int value);void done(byte[] record,String error);}
    final MainActivity a;final Events events;
    WebView web;volatile boolean stopped;volatile String job,source;
    LocalConverter(MainActivity a,Events events){this.a=a;this.events=events;}
    static byte[] read(InputStream in,int max)throws IOException{
        if(in==null)throw new IOException("Не удалось открыть файл.");
        try(InputStream f=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];int n;
            while((n=f.read(buf))>=0){if(out.size()+n>max)throw new IOException("Слишком большой файл. Лимит 8 МБ.");out.write(buf,0,n);}
            if(out.size()==0)throw new IOException("Пустой файл.");
            return out.toByteArray();
        }
    }
    void start(Uri uri,String ext,String name,boolean full){
        new Thread(()->{
            try{
                byte[] file=read(a.getContentResolver().openInputStream(uri),8*1024*1024);
                if(stopped)return;
                job=new JSONObject().put("full",full).put("ext",ext).put("name",name).put("file",Base64.encodeToString(file,Base64.NO_WRAP)).toString();
                source=new String(read(a.getAssets().open("converter.js"),1024*1024),StandardCharsets.UTF_8);
                a.main.post(()->{if(!stopped)launch();});
            }catch(Exception e){fail(e.getMessage());}
        },"read-local-model").start();
    }
    void fail(String msg){a.main.post(()->{if(!stopped)events.done(null,msg==null?"Ошибка чтения файла":msg);});}
    public final class Bridge {
        @JavascriptInterface public String input(){return job;}
        @JavascriptInterface public String script(){return source;}
        @JavascriptInterface public void report(String s){
            if(stopped)return;
            try{
                JSONObject j=new JSONObject(s);
                if(j.has("error")){fail(j.getString("error"));return;}
                if(j.has("progress")){int p=j.getInt("progress");a.main.post(()->{if(!stopped)events.progress(p);});return;}
                byte[] r=Base64.decode(j.getString("record"),Base64.DEFAULT);
                a.main.post(()->{if(!stopped)events.done(r,null);});
            }catch(Exception e){fail("Некорректный ответ конвертера.");}
        }
    }
    @SuppressLint({"SetJavaScriptEnabled","AddJavascriptInterface"})
    void launch(){
        try{
            web=new WebView(a);WebSettings s=web.getSettings();
            s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkLoads(true);
            s.setJavaScriptEnabled(true);s.setDomStorageEnabled(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
            web.addJavascriptInterface(new Bridge(),"Local");web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView w,String url){return true;}
                @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){fail("Конвертер остановлен. Попробуй готовый FCM.");return true;}
            });
            a.root.addView(web,a.lp(1,1));
            String html="<!doctype html><meta charset=utf-8><meta http-equiv=Content-Security-Policy content=\"default-src 'none'; script-src 'unsafe-inline' blob:; worker-src blob:; connect-src 'none'\"><script>"
                +"function send(x){Local.report(JSON.stringify(x))}try{"
                +"var url=URL.createObjectURL(new Blob([Local.script()],{type:'text/javascript'}));var w=new Worker(url);"
                +"w.onmessage=function(e){send(e.data)};w.onerror=function(e){send({error:e.message||'Обнови Android System WebView'})};"
                +"w.postMessage(JSON.parse(Local.input()));}catch(e){send({error:String(e)})}</script>";
            web.loadDataWithBaseURL("https://frost.invalid/",html,"text/html","utf-8",null);
        }catch(Throwable e){fail("Не удалось запустить Android System WebView.");}
    }
    void stop(){
        stopped=true;job=source=null;
        if(web!=null){
            a.root.removeView(web);web.removeJavascriptInterface("Local");web.destroy();web=null;
        }
    }
}
