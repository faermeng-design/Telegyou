package org.telegram.ui;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.util.Base64;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouUpdater {
    private static final String ENDPOINT=TelegyouBannerConfig.PROJECT_URL+"/functions/v1/telegyou-updates";
    private static final String KEY="MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAm64+5FFuUMh/LBfiO6Dbl8mVsKs/5NpNPvRDM0RxFRToZLMo/Qr1/hbhKGTNJEmPZ36ERZmlVuLtb+ySfhRNlFMkGFg4PL3NFhoPYJia6YhVY/j3xTz5mavPxDwZ+yZigYg15/INfYlGI8DZREUj4XpY9Xl1YKJxGM7/hNJrF0XIJ2LjT4oNSDR+9uVWw1NyGvtVIWxpOsnRKHvPqYCLYS3Uwa8Lr92rUxj0B4C8/2HmSkIcDnaNedbCexvXV1AIHn0ONLj7vcqMfZqr4w508TLuW7TwkBZirMuexuO06AmFajE+I6by66uehTfEqCwn5bhcPb0qFj7GtJde9nNvVQIDAQAB";
    private static final AtomicBoolean checking=new AtomicBoolean(), downloading=new AtomicBoolean();
    private static final long INTERVAL=6*60*60*1000L;

    private static SharedPreferences prefs(){
        return ApplicationLoader.applicationContext.getSharedPreferences("telegyou_updates",0);
    }
    private static boolean alive(Activity a){
        return a!=null && !a.isFinishing() && !a.isDestroyed();
    }
    private static void say(Activity a,String message){
        if(alive(a)) Toast.makeText(a,message,Toast.LENGTH_LONG).show();
    }
    static String preview(int build,String notes,boolean required){
        return (required?"Обязательное обновление":"Доступно обновление")+" · №"+build+"\n\n"+notes;
    }
    private static JSONObject local(Context c) throws Exception {
        try(InputStream in=c.getAssets().open("telegyou/release.json")){
            byte[] bytes=new byte[4096];
            int count=0, n;
            while(count<bytes.length && (n=in.read(bytes,count,bytes.length-count))>0)count+=n;
            return new JSONObject(new String(bytes,0,count,"UTF-8"));
        }
    }
    private static void check(boolean ok) throws IOException {
        if(!ok)throw new IOException("Update verification failed");
    }
    private static JSONObject fetch(boolean direct) throws Exception {
        if(direct) {
            try { return verified("https://telegyou-updates.faermeng.workers.dev/update.json"); }
            catch (Exception ignored) { /* Retry against the authoritative endpoint. */ }
        }
        return verified(ENDPOINT);
    }

    private static synchronized JSONObject verified(String endpoint) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(endpoint).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        JSONObject signed;
        try {
            check(c.getResponseCode()==200);
            final int limit=64*1024;
            check(c.getContentLength()<=limit);
            try(InputStream stream=c.getInputStream()){
                ByteArrayOutputStream body=new ByteArrayOutputStream();
                byte[] buf=new byte[4096];
                for(int n;(n=stream.read(buf))!=-1;){
                    check(body.size()+n<=limit);
                    body.write(buf,0,n);
                }
                signed=new JSONObject(body.toString("UTF-8"));
            }
        } finally {c.disconnect();}
        String payload=signed.getString("payload");
        java.security.Signature verifier=java.security.Signature.getInstance("SHA256withRSA");
        verifier.initVerify(KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(KEY,Base64.DEFAULT))));
        verifier.update(payload.getBytes("UTF-8"));
        check(verifier.verify(Base64.decode(signed.getString("signature"),Base64.DEFAULT)));
        JSONObject envelope=new JSONObject(payload);
        long revision=envelope.getLong("revision");
        check(revision>=prefs().getLong("revision",0) && envelope.getLong("expires")>System.currentTimeMillis());
        prefs().edit().putLong("revision",revision).apply();
        return envelope.optJSONObject("release");
    }
    static void checkNow(Activity a,boolean manual){
        if(!alive(a))return;
        long now=System.currentTimeMillis();
        if(!manual)return;
        if(!checking.compareAndSet(false,true)){if(manual)say(a,"Проверка уже идёт");return;}
        if(manual)say(a,"Проверяем обновления…");
        new Thread(()->{
            try {
                JSONObject installed=local(a);
                if(!downloading.get() && installed.getInt("build")>=prefs().getInt("downloaded",Integer.MAX_VALUE)){
                    new File(updateDir(a),"update.apk").delete();
                    prefs().edit().remove("downloaded").apply();
                }
                JSONObject update=fetch(manual);
                int build=update==null?0:update.getInt("build");
                prefs().edit().putLong("next",now+INTERVAL).apply();
                boolean newer=build>installed.getInt("build");
                String variant=installed.getString("variant");
                AndroidUtilities.runOnUIThread(()->{
                    if(!alive(a)||org.telegram.messenger.SharedConfig.isWaitingForPasscodeEnter)return;
                    if(!newer){if(manual)say(a,"Новых обновлений нет");return;}
                    boolean required=update.optBoolean("mandatory");
                    if(!manual && !required && prefs().getInt("skip",-1)==build)return;
                    AlertDialog.Builder b=new AlertDialog.Builder(a);
                    b.setTitle("Telegyou "+update.optString("version"));
                    JSONObject asset=update.optJSONObject(variant);
                    if(asset==null)return;
                    b.setMessage(preview(build,update.optString("notes"),required)+"\n\n"+
                            ("plugins".equals(variant)?"С плагинами":"Обычная версия")+" · "+(asset.optLong("size")/1048576)+" МБ");
                    b.setPositiveButton("Обновить",(d,i)->download(a,update,variant));
                    if(!required){
                        b.setNegativeButton("Позже",null);
                        b.setNeutralButton("Пропустить",(d,i)->prefs().edit().putInt("skip",build).apply());
                    } else b.setNegativeButton("Закрыть приложение",(d,i)->a.finishAffinity());
                    AlertDialog dialog=b.create();
                    dialog.setCancelable(!required);
                    dialog.setCanceledOnTouchOutside(!required);
                    if(a.getWindow()==null || !a.getWindow().getDecorView().isAttachedToWindow())return;
                    try { dialog.show(); }
                    catch(android.view.WindowManager.BadTokenException ignored) { return; }
                });
            }catch(Exception e){
                if(!manual)prefs().edit().putLong("next",System.currentTimeMillis()+15*60_000L).apply();
                if(manual)AndroidUtilities.runOnUIThread(()->{
                    if(alive(a))new AlertDialog.Builder(a).setTitle("Обновления Telegyou")
                        .setMessage("Сервер обновлений недоступен. Проверить публикации в канале?")
                        .setPositiveButton("Открыть канал",(d,i)->org.telegram.messenger.browser.Browser.openUrl(a,"https://t.me/telegyoumod"))
                        .setNegativeButton("Отмена",null).show();
                });
            } finally {checking.set(false);}
        },"TelegyouUpdateCheck").start();
    }
    static void settings(Activity a) {
        AlertDialog.Builder b=new AlertDialog.Builder(a);
        b.setTitle("Обновления Telegyou");
        b.setItems(new CharSequence[]{"Проверить сейчас",
                (prefs().getBoolean("wifi",true)?"✓  ":"")+"Скачивать только по Wi-Fi"},(d,i)->{
            if(i==0)checkNow(a,true);
            else {
                String k="wifi";
                prefs().edit().putBoolean(k,!prefs().getBoolean(k,true)).apply();
                AndroidUtilities.runOnUIThread(()->{if(alive(a))settings(a);});
            }
        });
        b.show();
    }
    private static boolean networkAllowed(Context c){
        if(!prefs().getBoolean("wifi",true))return true;
        ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo info=cm.getActiveNetworkInfo();
        return info!=null && info.isConnected() && info.getType()==ConnectivityManager.TYPE_WIFI;
    }
    private static File updateDir(Context c){return new File(c.getFilesDir(),"cache/updates");}
    // Check each redirect before opening it. Only GitHub release storage
    // should receive a signed asset request.
    private static HttpURLConnection releaseFile(String address) throws IOException {
        URL next=new URL(address);
        for(int hop=0;hop<=4;hop++){
            String host=next.getHost().toLowerCase(java.util.Locale.ROOT);
            check("https".equals(next.getProtocol()) && next.getUserInfo()==null &&
                    (next.getPort()==-1 || next.getPort()==443) &&
                    ("github.com".equals(host) || "release-assets.githubusercontent.com".equals(host)
                    || "objects.githubusercontent.com".equals(host)
                    || "github-releases.githubusercontent.com".equals(host)));
            HttpURLConnection connection=(HttpURLConnection)next.openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            boolean success=false;
            try {
                int code=connection.getResponseCode();
                if(code==200){success=true;return connection;}
                check(code==301 || code==302 || code==303 || code==307 || code==308);
                String location=connection.getHeaderField("Location");
                check(location!=null);
                next=new URL(next,location);
            } finally {
                if(!success)connection.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }
    private static void download(Activity a,JSONObject update,String variant){
        if(!alive(a) || a.getWindow()==null || !a.getWindow().getDecorView().isAttachedToWindow())return;
        if(!networkAllowed(a)){say(a,"Подключись к Wi-Fi или измени настройки обновлений.");return;}
        if(!downloading.compareAndSet(false,true)){say(a,"Обновление уже скачивается");return;}
        AtomicBoolean cancel=new AtomicBoolean();
        android.app.ProgressDialog progress=new android.app.ProgressDialog(a);
        progress.setTitle("Загрузка Telegyou");
        progress.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);
        progress.setCanceledOnTouchOutside(false);
        progress.setOnCancelListener(d->cancel.set(true));
        try {progress.show();}
        catch(android.view.WindowManager.BadTokenException closed){downloading.set(false);return;}
        new Thread(()->{
            File file=new File(updateDir(a),"update.apk");
            boolean ok=false;
            try{
                JSONObject asset=update.getJSONObject(variant);
                String tag=update.getString("tag");
                long size=asset.getLong("size");
                check(tag.matches("telegyou-[0-9]+-[0-9]+") && size>0 && size<=600000000 &&
                      ("standard".equals(variant)||"plugins".equals(variant)));
                file.getParentFile().mkdirs();
                String url="https://github.com/faermeng-design/Telegyou/releases/download/"+tag+"/"+variant+".apk";
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                HttpURLConnection c=releaseFile(url);
                try {
                    check(c.getResponseCode()==200 && "https".equals(c.getURL().getProtocol()));
                    try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(file)){
                        byte[] buf=new byte[65536];
                        long n=0;
                        int prev=-1;
                        for(int read;(read=in.read(buf))!=-1;){
                            n+=read;
                            check(n<=size && !cancel.get());
                            int percent=(int)(100*n/size);
                            if(prev!=percent){
                                check(networkAllowed(a));
                                prev=percent;
                                AndroidUtilities.runOnUIThread(()->{if(alive(a))progress.setProgress(percent);});
                            }
                            hash.update(buf,0,read);
                            out.write(buf,0,read);
                        }
                        check(n==size);
                    }
                }finally{c.disconnect();}
                StringBuilder digest=new StringBuilder();
                for(byte v:hash.digest())digest.append(String.format(java.util.Locale.US,"%02x",v&255));
                check(digest.toString().equals(asset.getString("sha256")));
                PackageManager pm=a.getPackageManager();
                PackageInfo apk=pm.getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNATURES);
                PackageInfo self=pm.getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);
                check(apk!=null && a.getPackageName().equals(apk.packageName) && apk.versionCode>self.versionCode &&
                      self.signatures!=null && self.signatures.length>0 && Arrays.equals(self.signatures,apk.signatures));
                JSONObject latest=fetch(true);
                check(latest!=null && tag.equals(latest.getString("tag")) && !cancel.get()
                        && latest.getInt("build")==update.getInt("build")
                        && digest.toString().equals(latest.getJSONObject(variant).getString("sha256")));
                ok=true;
            }catch(Exception ignored){}
            final boolean verified=ok;
            AndroidUtilities.runOnUIThread(()->{
                downloading.set(false);
                if(alive(a))progress.dismiss();
                if(!verified || cancel.get() || !alive(a)){
                    file.delete();
                    if(!cancel.get())say(a,"Загрузка или проверка APK не удалась. Установка отменена.");
                    return;
                }
                try{
                    Uri uri=androidx.core.content.FileProvider.getUriForFile(a,a.getPackageName()+".provider",file);
                    Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    prefs().edit().putInt("downloaded",update.optInt("build")).apply();
                    a.startActivity(intent);
                }catch(Exception e){say(a,"Не удалось открыть установщик Android.");}
            });
        },"TelegyouUpdateDownload").start();
    }
}
