from pathlib import Path
import glob
import os
import subprocess
import tempfile
import unittest

MOD=Path(__file__).parents[1]

class PairingCancellation(unittest.TestCase):
    def test_cancelled_and_stale_replies_never_install_credentials(self):
        jars=glob.glob('/tmp/t410/cache/caches/modules-2/files-2.1/org.json/json/*/*/*.jar')+glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/org.json/json/*/*/*.jar'))
        if not jars:self.skipTest('org.json runtime is not present')
        source=(MOD/'java/TelegyouTestQuest.java').read_text()
        methods=source[source.index('    static void cancelLogin'):source.index('    private static HttpURLConnection request')]
        harness='''package org.telegram.ui;
        import android.content.Context;import org.json.JSONObject;import org.telegram.messenger.ApplicationLoader;
        public class Run {
        interface Callback {void done(JSONObject result,Throwable error);}
        static class TelegyouAccountSession {
            static String account="123";
            static android.content.SharedPreferences sessionPrefs(Context c,String a){return c.getSharedPreferences(a,0);}
            static String currentAccountId(){return account;}
        }
        static class TelegyouSessionStore {
            static int writes;
            static android.content.SharedPreferences.Editor write(android.content.SharedPreferences p,String a,String token,String source){writes++;return p.edit().putString("access",token);}
        }
        static class TelegyouDataConsent {static int paired;static void markPairedForAccount(Context c,String a){paired++;}}
        static class TelegyouEdgeClient {static void invalidateAndRefreshBadges(){}}
        static int requests,success,errors;
        static Object request(String path,String method,String token,String body){requests++;return new Object();}
        static String read(Object ignored){return "{\\"uid\\":\\"123\\",\\"linked\\":true,\\"access_token\\":\\"tg1_"+"a".repeat(64)+"\\"}";}
        '''+methods+'''
        static void awaitUi() throws Exception {
            Runnable r=org.telegram.messenger.AndroidUtilities.ui.poll(5,java.util.concurrent.TimeUnit.SECONDS);
            if(r==null)throw new AssertionError("No completion");r.run();
        }
        static Callback done=(r,e)->{if(e==null)success++;else errors++;};
        public static void main(String[] args)throws Exception{
            Context c=ApplicationLoader.applicationContext;
            android.content.SharedPreferences p=TelegyouAccountSession.sessionPrefs(c,"123");
            String code="ab".repeat(10);
            p.edit().putString("challenge","cancelled").apply();
            redeem("123",code,done);
            cancelLogin(c,"123","cancelled");
            awaitUi();assert TelegyouSessionStore.writes==0 && TelegyouDataConsent.paired==0 && errors==1;
            p.edit().putString("challenge","old").apply();
            redeem("123",code,done);
            p.edit().putString("challenge","new").apply();
            cancelLogin(c,"123","old");assert p.getString("challenge","").equals("new");
            awaitUi();assert TelegyouSessionStore.writes==0 && errors==2;
            redeem("123",code,done);awaitUi();
            assert TelegyouSessionStore.writes==1 && TelegyouDataConsent.paired==1 && success==1;
            assert p.getString("challenge","").isEmpty();
            p.edit().putString("challenge","another").apply();
            redeem("123",code,done);TelegyouAccountSession.account="456";awaitUi();
            assert TelegyouSessionStore.writes==1 && errors==3;
            TelegyouAccountSession.account="123";int sent=requests;
            redeem("123","invalid",done);awaitUi();assert requests==sent && errors==4;
        }}'''
        sources={
            'org/telegram/ui/Run.java':harness,
            'android/content/Context.java':'''package android.content;public class Context {
                java.util.Map<String,SharedPreferences> all=new java.util.HashMap<>();
                public SharedPreferences getSharedPreferences(String a,int mode){return all.computeIfAbsent(a,k->new SharedPreferences());}}''',
            'android/content/SharedPreferences.java':'''package android.content;public class SharedPreferences {
                java.util.Map<String,String> values=new java.util.HashMap<>();
                public String getString(String k,String d){return values.getOrDefault(k,d);}
                public Editor edit(){return new Editor();}
                public class Editor {java.util.Map<String,String> changes=new java.util.HashMap<>();
                public Editor putString(String k,String v){changes.put(k,v);return this;}
                public Editor putLong(String k,long v){return putString(k,Long.toString(v));}
                public Editor remove(String k){changes.put(k,null);return this;}
                public void apply(){for(var e:changes.entrySet()){if(e.getValue()==null)values.remove(e.getKey());else values.put(e.getKey(),e.getValue());}}}}''',
            'org/telegram/messenger/ApplicationLoader.java':'package org.telegram.messenger;public class ApplicationLoader {public static android.content.Context applicationContext=new android.content.Context();}',
            'org/telegram/messenger/AndroidUtilities.java':'package org.telegram.messenger;public class AndroidUtilities {public static java.util.concurrent.BlockingQueue<Runnable> ui=new java.util.concurrent.LinkedBlockingQueue<>();public static void runOnUIThread(Runnable r){ui.add(r);}}'
        }
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            for name,text in sources.items():
                p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text)
            subprocess.run(['javac','-cp',jars[0]]+[str(root/name)for name in sources],check=True)
            subprocess.run(['java','-ea','-cp',str(root)+os.pathsep+jars[0],'org.telegram.ui.Run'],check=True)
