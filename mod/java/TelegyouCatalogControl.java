package org.telegram.ui;
import android.app.Activity;
import android.content.Context;
import android.widget.Toast;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class TelegyouCatalogControl {
    private static final String ENDPOINT="https://xoxkwidmrxtyhqnnvzxf.supabase.co/functions/v1/telegyou-catalog-control";
    public static volatile boolean blocked;
    private static volatile long checkedAt;
    private static volatile boolean checked;
    private static JSONObject request(String token,JSONObject body) throws Exception {
        return request(token,body,ENDPOINT);
    }
    private static JSONObject request(String token,JSONObject body,String endpoint) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
        c.setConnectTimeout(5000); c.setReadTimeout(7000);
        c.setUseCaches(false); c.setInstanceFollowRedirects(false);
        try {
            if(body!=null) {
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("Authorization","Bearer "+token);
                c.setRequestProperty("Content-Type","application/json");
                try(java.io.OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            }
            if(c.getResponseCode()!=200)throw new java.io.IOException("Catalog control HTTP "+c.getResponseCode());
            try(java.io.InputStream in=c.getInputStream()) {
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                byte[] b=new byte[1024];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>4096)throw new java.io.IOException();out.write(b,0,n);}
                JSONObject result=new JSONObject(out.toString("UTF-8"));
                if(!(result.opt("enabled") instanceof Boolean))throw new java.io.IOException();
                return result;
            }
        }finally {c.disconnect();}
    }
    /** Check before catalog reads, cache display and plugin downloads. Failure stops external access. */
    public static synchronized boolean allowed() {
        long now=android.os.SystemClock.elapsedRealtime();
        if(checked && now-checkedAt>=0 && now-checkedAt < (blocked ? 10000L : 30000L))return !blocked;
        try {
            blocked=!request(null,null,"https://telegyou-catalog.faermeng.workers.dev/").getBoolean("enabled");
        } catch(Exception unavailable) { blocked=true; }
        checkedAt=android.os.SystemClock.elapsedRealtime();
        checked=true;
        return !blocked;
    }
    public static void open(Activity activity) {
        if(activity==null||activity.isFinishing())return;
        new Thread(()->{
            JSONObject state=null;
            try{state=request(null,null);}catch(Exception ignored){}
            final JSONObject current=state;
            AndroidUtilities.runOnUIThread(()->{
                if(activity.isFinishing()||activity.isDestroyed())return;
                if(current==null){Toast.makeText(activity,"Состояние каталога недоступно",1).show();return;}
                boolean enabled=current.optBoolean("enabled");
                new AlertDialog.Builder(activity).setTitle("Доступ к каталогу Kangel")
                    .setMessage((enabled?"Каталог включён.":"Каталог отключён.")+"\n\nОтключение блокирует список, кеш и новые загрузки с обоих зеркал. Открытые окна проверяют состояние каждую минуту. Уже установленные плагины продолжают работать.")
                    .setPositiveButton(enabled?"Отключить у всех":"Включить у всех",(d,i)->change(activity,current,!enabled))
                    .setNegativeButton("Закрыть",null).show();
            });
        },"catalog-control-read").start();
    }
    private static void change(Activity activity,JSONObject current,boolean enabled) {
        final String account=TelegyouAccountSession.currentAccountId();
        final Context app=activity.getApplicationContext();
        new Thread(()->{
            boolean success=false;
            try{
                if(!account.equals(TelegyouAccountSession.currentAccountId()))return;
                String token=TelegyouTestQuest.accessToken(app,account);
                JSONObject result=request(token,new JSONObject().put("enabled",enabled).put("revision",current.getInt("revision")));
                synchronized(TelegyouCatalogControl.class){blocked=!result.getBoolean("enabled");checked=false;}success=true;
            }catch(Exception ignored){}
            final boolean ok=success;
            AndroidUtilities.runOnUIThread(()->{
                if(activity.isFinishing()||activity.isDestroyed())return;
                Toast.makeText(activity,ok?"Состояние каталога изменено":"Не удалось изменить. Проверьте права владельца и откройте меню заново.",1).show();
                if(ok)open(activity);
            });
        },"catalog-control-write").start();
    }
}
