from pathlib import Path
import glob
import os
import subprocess
import tempfile
import unittest

class EventOutbox(unittest.TestCase):
    def test_retries_restart_account_isolation_and_ack(self):
        jars=glob.glob('/tmp/t410/cache/caches/modules-2/files-2.1/org.json/json/*/*/*.jar')+glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/org.json/json/*/*/*.jar'))
        if not jars:self.skipTest('org.json runtime not present')
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            script=(Path(__file__).parents[1]/'109-cloudflare-edge-and-backups.sh').read_text()
            methods=script.split("rec_rep = \'\'\'",1)[1].split("\'\'\'",1)[0]
            a=methods.index('    private static boolean hasIncompleteQuestForEvent')
            b=methods.index('    private static void recordServerEvent',a)
            methods=methods[:a]+'    private static boolean hasIncompleteQuestForEvent(String type){return true;}\n'+methods[b:]
            methods=methods.replace('TelegyouQuests::','Generated::')
            sources={
            'android/content/Context.java':'package android.content; public class Context { public static int MODE_PRIVATE; public SharedPreferences getSharedPreferences(String n,int m){return SharedPreferences.ALL.computeIfAbsent(n,k->new SharedPreferences());}}',
            'android/content/SharedPreferences.java':'''package android.content; public class SharedPreferences {
            static java.util.Map<String,SharedPreferences> ALL=new java.util.HashMap<>();
            String value="[]"; public static boolean fail;
            public String getString(String k,String d){return value;}
            public Editor edit(){return new Editor();} public class Editor {
            String next;public Editor putString(String k,String v){next=v;return this;}
            public boolean commit(){if(fail)return false;value=next;return true;}}}''',
            'org/telegram/messenger/ApplicationLoader.java':'package org.telegram.messenger;public class ApplicationLoader {public static android.content.Context applicationContext=new android.content.Context();}',
            'org/telegram/messenger/TelegyouEventOutbox.java':(Path(__file__).parents[1]/'java/TelegyouEventOutbox.java').read_text(),
             'org/telegram/ui/TelegyouAccountSession.java':'package org.telegram.ui;public class TelegyouAccountSession {public static String currentAccountId(){return "one";}}',
            'org/telegram/ui/TelegyouDataConsent.java':'package org.telegram.ui;public class TelegyouDataConsent {public static boolean isPaired(android.content.Context c){return true;}}',
            'org/telegram/ui/TelegyouTestQuest.java':'package org.telegram.ui;public class TelegyouTestQuest {public interface Callback{void done(org.json.JSONObject r,Throwable e);}public static void call(String s,org.json.JSONObject p,Callback c){}}',
            'org/telegram/messenger/Generated.java':'''package org.telegram.messenger;import org.json.*;class Generated {
            static class AndroidUtilities {static void runOnUIThread(Runnable r){}static void runOnUIThread(Runnable r,long delay){}}
            static class Utilities {static Queue globalQueue=new Queue();static class Queue{void postRunnable(Runnable r){}}}
            static class FileLog {static void e(Exception e){}}
            static String receiptKey(String type){return "receipt";}
            static void applyServerSnapshot(JSONObject result){} static void showServerNotification(JSONObject row){}
            ''' + methods+'}',
            'Run.java':'''import org.telegram.messenger.*;import org.json.*;public class Run {
            public static void main(String[] args)throws Exception{
            for(int i=0;i<75;i++)TelegyouEventOutbox.add("one","message_sent","receipt_"+i);
            JSONArray first=TelegyouEventOutbox.take("one");
            assert first.length()==2 && first.getJSONObject(0).getInt("count")==50 && first.getJSONObject(1).getInt("count")==25;
            TelegyouEventOutbox.add("one","message_sent","new_event");
            JSONArray retry=TelegyouEventOutbox.take("one");
            assert retry.getJSONObject(0).toString().equals(first.getJSONObject(0).toString());
            assert retry.getJSONObject(1).toString().equals(first.getJSONObject(1).toString());
            assert retry.length()==3;
            TelegyouEventOutbox.ack("one",first);
            ApplicationLoader.applicationContext=new android.content.Context();
            assert TelegyouEventOutbox.take("one").length()==1;
            assert TelegyouEventOutbox.take("two").length()==0;
            TelegyouEventOutbox.add("two","app_open","app:123");
            TelegyouEventOutbox.add("two","app_open","app:123");
            assert TelegyouEventOutbox.take("two").length()==1;
            android.content.SharedPreferences.fail=true;
            try{TelegyouEventOutbox.ack("one",TelegyouEventOutbox.take("one"));throw new AssertionError();}catch(java.io.IOException expected){}
            android.content.SharedPreferences.fail=false;
            assert TelegyouEventOutbox.take("one").length()==1;
            }}'''}
            for name,source in sources.items():
                p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(source)
            subprocess.run(['javac','-cp',jars[0]]+[str(root/s) for s in sources],check=True)
            subprocess.run(['java','-ea','-cp',str(root)+os.pathsep+jars[0],'Run'],check=True)
