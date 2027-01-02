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
        methods=source[source.index('    static String beginLogin'):source.index('    private static HttpURLConnection request')]
        harness='''package org.telegram.ui;
        import android.content.Context;import org.json.JSONObject;import org.telegram.messenger.ApplicationLoader;import java.io.*;import java.net.*;
        public class Run {
        interface Callback {void done(JSONObject result,Throwable error);}
        static class TelegyouAccountSession {
            static String account="123";
            static android.content.SharedPreferences sessionPrefs(Context c,String a){return c.getSharedPreferences(a,0);}
            static String currentAccountId(){return account;}
        }
        static class TelegyouSessionStore {

            static android.content.SharedPreferences.Editor write(android.content.SharedPreferences p,String a,String token,String source){assert !Thread.currentThread().getName().equals("main");return p.edit().putString("access",token);}
        }
        static class TelegyouDataConsent {static int paired;static void markPairedForAccount(Context c,String a){paired++;}}
        static class TelegyouConnectionTrace {static void record(Context c,String step,String result){}}
        static class TelegyouEdgeClient {static void invalidateAndRefreshBadges(){}}
        static long now = 1800000000000L;
        static long loginTimeMillis(){return now;}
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
            String url=beginLogin(c,"123");
            String cancelled=p.getString("challenge","");
            assert url.endsWith(cancelled) && validChallenge(cancelled);
            redeem("123",cancelled,code,done);
            cancelLogin(c,"123",cancelled);
            awaitUi();assert android.content.SharedPreferences.writes==0 && TelegyouDataConsent.paired==0 && errors==1;
            beginLogin(c,"123");
            String old=p.getString("challenge","");
            redeem("123",old,code,done);
            now+=599000;
            assert validChallenge(old);
            beginLogin(c,"123");
            String fresh=p.getString("challenge","");
            assert !old.equals(fresh);
            cancelLogin(c,"123",old);assert p.getString("challenge","").equals(fresh);
            awaitUi();assert android.content.SharedPreferences.writes==0 && errors==2;
            now+=1000;
            assert !validChallenge(old) && validChallenge(fresh);
            redeem("123",fresh,code,done);awaitUi();
            assert android.content.SharedPreferences.writes==1 && TelegyouDataConsent.paired==1 && success==1;
            assert p.getString("challenge","").isEmpty();
            beginLogin(c,"123");
            String another=p.getString("challenge","");
            redeem("123",another,code,done);TelegyouAccountSession.account="456";awaitUi();
            assert android.content.SharedPreferences.writes==1 && errors==3;
            TelegyouAccountSession.account="123";int sent=requests;
            redeem("123",another,"invalid",done);awaitUi();assert requests==sent && errors==4;
            redeem("123",fresh,code,done);assert requests==sent && errors==5;
            TelegyouAccountSession.account="456";
            redeem("123",another,code,done);assert requests==sent && errors==6;
            TelegyouAccountSession.account="123";
            now+=600000;
            redeem("123",another,code,done);assert requests==sent && errors==7;
        }}'''
        sources={
            'org/telegram/ui/Run.java':harness,
            'android/content/Context.java':'''package android.content;public class Context {
                java.util.Map<String,SharedPreferences> all=new java.util.HashMap<>();
                public SharedPreferences getSharedPreferences(String a,int mode){return all.computeIfAbsent(a,k->new SharedPreferences());}}''',
            'android/content/SharedPreferences.java':'''package android.content;public class SharedPreferences {public static int writes;
                java.util.Map<String,String> values=new java.util.HashMap<>();
                public String getString(String k,String d){return values.getOrDefault(k,d);}
                public Editor edit(){return new Editor();}
                public class Editor {java.util.Map<String,String> changes=new java.util.HashMap<>();
                public Editor putString(String k,String v){changes.put(k,v);return this;}
                public Editor putLong(String k,long v){return putString(k,Long.toString(v));}
                public Editor remove(String k){changes.put(k,null);return this;}
                public void apply(){if(changes.containsKey("access"))writes++;for(var e:changes.entrySet()){if(e.getValue()==null)values.remove(e.getKey());else values.put(e.getKey(),e.getValue());}}}}''',
            'org/telegram/messenger/ApplicationLoader.java':'package org.telegram.messenger;public class ApplicationLoader {public static android.content.Context applicationContext=new android.content.Context();}',
            'org/telegram/messenger/AndroidUtilities.java':'package org.telegram.messenger;public class AndroidUtilities {public static java.util.concurrent.BlockingQueue<Runnable> ui=new java.util.concurrent.LinkedBlockingQueue<>();public static void runOnUIThread(Runnable r){ui.add(r);}}'
        }
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            for name,text in sources.items():
                p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text)
            subprocess.run(['javac','-cp',jars[0]]+[str(root/name)for name in sources],check=True)
            subprocess.run(['java','-ea','-cp',str(root)+os.pathsep+jars[0],'org.telegram.ui.Run'],check=True)

    def test_pasted_code(self):
        from test_login_snow_410 import run_java
        panel=(MOD/'java/TelegyouConnectPanel.java').read_text()
        method=panel[panel.index('    static String extractCode'):panel.index('    private void send()')]
        run_java('class Test {\n'+method+"""
        public static void main(String[] args){
            String code="abcdef1234567890abcd";
            for(String input : new String[]{code, code.toUpperCase(), "Код от бота "+code+"!",
                    "ABCDEF 12345 67890 ABCD", "ABCDEF​1234567890ABCD", "abcde-f1234-56789-0abcd"}) {
                assert code.equals(extractCode(input));
            }
            for(String input : new String[]{"",code+" "+code,code+"2",code.substring(1),"123456"}) {
                assert extractCode(input).isEmpty();
            }
        }}""")
