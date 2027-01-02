from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]


class AutoCrashReport(unittest.TestCase):
    def test_foreground_copy_once_and_old_crashes_ignored(self):
        sources = {
            'android/content/Context.java': '''package android.content;
public class Context {
 public static final int MODE_PRIVATE=0; public static final String ACTIVITY_SERVICE="activity",CLIPBOARD_SERVICE="clipboard";
 public static SharedPreferences prefs=new SharedPreferences();
 public static android.app.ActivityManager manager=new android.app.ActivityManager();
 public static ClipboardManager clipboard=new ClipboardManager();
 public SharedPreferences getSharedPreferences(String n,int m){return prefs;}
 public Object getSystemService(String n){return n.equals(ACTIVITY_SERVICE)?manager:clipboard;}
 public String getPackageName(){return "com.telegyou.app.beta";}
 public android.content.pm.PackageManager getPackageManager(){return new android.content.pm.PackageManager();}
 public java.io.File getNoBackupFilesDir(){return new java.io.File(".");}
}''',
            'android/content/SharedPreferences.java': '''package android.content; import java.util.*;
public class SharedPreferences {Map<String,Long> data=new HashMap<>();
 public boolean contains(String k){return data.containsKey(k);} public long getLong(String k,long v){return data.getOrDefault(k,v);}
 public Editor edit(){return new Editor();} public class Editor {public Editor putLong(String k,long v){data.put(k,v);return this;}public boolean commit(){return true;}public void apply(){}}
}''',
            'android/content/pm/PackageManager.java': '''package android.content.pm;public class PackageManager {
 public PackageInfo getPackageInfo(String name,int flags){return new PackageInfo();}}''',
            'android/content/pm/PackageInfo.java': '''package android.content.pm;public class PackageInfo {public long lastUpdateTime=System.currentTimeMillis();}''',
            'android/content/DialogInterface.java': '''package android.content; public interface DialogInterface {interface OnClickListener {void onClick(DialogInterface d,int i);}}''',
            'android/content/ClipData.java': '''package android.content; public class ClipData {public String text;public static ClipData newPlainText(String label,CharSequence text){ClipData c=new ClipData();c.text=text.toString();return c;}}''',
            'android/content/ClipboardManager.java': '''package android.content; public class ClipboardManager {public int copies;public String text; public void setPrimaryClip(ClipData c){copies++;text=c.text;}}''',
            'android/app/Application.java': '''package android.app;public class Application extends android.content.Context {}''',
            'android/app/Activity.java': '''package android.app; public class Activity extends android.content.Context {public boolean isFinishing(){return false;}public boolean isDestroyed(){return false;}}''',
            'android/app/ActivityManager.java': '''package android.app; import java.util.*; public class ActivityManager {
 public List<ApplicationExitInfo> exits=new ArrayList<>();public List<ApplicationExitInfo> getHistoricalProcessExitReasons(String n,int p,int m){return exits;}
 public static class RunningAppProcessInfo {public static final int IMPORTANCE_FOREGROUND=100;}}''',
            'android/app/ApplicationExitInfo.java': '''package android.app;public class ApplicationExitInfo {
 public static final int REASON_CRASH=4,REASON_CRASH_NATIVE=5,REASON_ANR=6,REASON_LOW_MEMORY=3,REASON_SIGNALED=2;
 public long time; public int reason,status,importance=100;public ApplicationExitInfo(long t,int r,int s){time=t;reason=r;status=s;}
 public long getTimestamp(){return time;} public int getReason(){return reason;}public int getStatus(){return status;}public int getImportance(){return importance;}public long getPss(){return 1234;}public String getProcessName(){return "com.telegyou.app.beta";}}''',
            'android/os/Build.java': '''package android.os;public class Build {public static class VERSION {public static int SDK_INT=35;}}''',
            'android/view/WindowManager.java': '''package android.view;public class WindowManager {public static class BadTokenException extends RuntimeException {}}''',
            'org/telegram/messenger/AndroidUtilities.java': '''package org.telegram.messenger;public class AndroidUtilities {public static void runOnUIThread(Runnable r){r.run();}public static void runOnUIThread(Runnable r,long d){r.run();}}''',
            'org/telegram/messenger/Utilities.java': '''package org.telegram.messenger;public class Utilities {public static Q globalQueue=new Q();public static class Q {public void postRunnable(Runnable r){r.run();}}}''',
            'org/telegram/messenger/SharedConfig.java': '''package org.telegram.messenger;public class SharedConfig {public static boolean isWaitingForPasscodeEnter;}''',
            'org/telegram/ui/ActionBar/AlertDialog.java': '''package org.telegram.ui.ActionBar;import android.content.DialogInterface;
public class AlertDialog {public static int shown;public static class Builder {
 public Builder(android.app.Activity a){} public Builder setTitle(String s){return this;}public Builder setMessage(String s){return this;}
 public Builder setPositiveButton(String s,DialogInterface.OnClickListener l){return this;}public Builder setNeutralButton(String s,DialogInterface.OnClickListener l){return this;}
 public AlertDialog show(){shown++;return new AlertDialog();}}}''',
            'org/telegram/ui/LaunchActivity.java': '''package org.telegram.ui;public class LaunchActivity extends android.app.Activity {public static boolean isResumed=true;}''',
            'org/telegram/ui/TelegyouRelease.java': '''package org.telegram.ui;public class TelegyouRelease {static final int BUILD=7890;}''',
            'org/telegram/ui/TelegyouCrash.java': '''package org.telegram.ui; public class TelegyouCrash {static String deviceHeader(){return "Telegyou 7890";}static String nativeBacktrace(android.app.ApplicationExitInfo i){return "\\n#00 libexample.so";}}''',
            'org/telegram/ui/TelegyouConnectionTrace.java': '''package org.telegram.ui;public class TelegyouConnectionTrace {static String network(android.content.Context c){return "wifi_validated";}static String report(android.content.Context c){return "pairing http_403_html_response";}}''',
            'org/telegram/ui/Run.java': '''package org.telegram.ui;import android.app.*;import android.content.*;
public class Run {public static void main(String[] args) throws Exception {
 Application app=new Application(); LaunchActivity activity=new LaunchActivity();
 Context.manager.exits.add(new ApplicationExitInfo(System.currentTimeMillis()-60000,5,11));
 TelegyouCrashAuto.activate(app);TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==0;
 long start=Context.prefs.getLong("enabled_since",0);
 Context.manager.exits.clear(); Context.manager.exits.add(new ApplicationExitInfo(start+1,5,11));
 TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==1;
 assert Context.clipboard.text.contains("#00 libexample.so");assert Context.clipboard.text.contains("http_403_html_response");
 TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==1;
 Context.manager.exits.add(new ApplicationExitInfo(start+2,2,9)); LaunchActivity.isResumed=false;
 TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==1;
 LaunchActivity.isResumed=true;TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==2;
 assert Context.clipboard.text.contains("код: 9");assert org.telegram.ui.ActionBar.AlertDialog.shown==2;
 java.nio.file.Files.writeString(java.nio.file.Path.of("last-java-failure.txt"), "Telegyou 7890 Android 35\\njava.lang.IllegalStateException\\nSomeClass.run:123");
 new java.io.File("last-java-failure.txt").setLastModified(start+3);
 TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==3;
 assert Context.clipboard.text.contains("SomeClass.run:123");
 TelegyouCrashAuto.afterResume(activity);assert Context.clipboard.copies==3;
 assert !TelegyouCrashAuto.eligible(start-1,start,0,start+2);
 assert !TelegyouCrashAuto.eligible(start+1,start,start+1,start+2);
 assert !TelegyouCrashAuto.eligible(start+70000,start,0,start+2);
}}''',
        }
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for name, source in sources.items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(source)
            sources_list = [str(root / name) for name in sources]
            sources_list.append(str(ROOT / 'mod/java/TelegyouCrashAuto.java'))
            subprocess.run(['javac', '-encoding', 'UTF-8', '-d', str(root)] + sources_list, check=True)
            subprocess.run(['java', '-ea', '-cp', str(root), 'org.telegram.ui.Run'], cwd=root, check=True)

    def test_network_report_contains_only_coarse_status(self):
        sources = {
            'android/content/Context.java': """package android.content;public class Context {
 public static final int MODE_PRIVATE=0;public static final String CONNECTIVITY_SERVICE="connectivity";
 public android.net.ConnectivityManager manager=new android.net.ConnectivityManager();
 public Object getSystemService(String key){return manager;} public SharedPreferences getSharedPreferences(String k,int mode){return new SharedPreferences();}}""",
            'android/content/SharedPreferences.java': """package android.content; public class SharedPreferences {
 public String getString(String k,String d){return d;} public Editor edit(){return new Editor();}
 public static class Editor {public Editor putString(String k,String v){return this;}public void apply(){}}}""",
            'android/net/Network.java': "package android.net;public class Network {}",
            'android/net/ConnectivityManager.java': """package android.net;public class ConnectivityManager {
 public Network active=new Network();public NetworkCapabilities caps=new NetworkCapabilities();
 public Network getActiveNetwork(){return active;}public NetworkCapabilities getNetworkCapabilities(Network n){return caps;}}""",
            'android/net/NetworkCapabilities.java': """package android.net;public class NetworkCapabilities {
 public static final int TRANSPORT_WIFI=1,TRANSPORT_CELLULAR=2,TRANSPORT_ETHERNET=3,TRANSPORT_VPN=4,NET_CAPABILITY_VALIDATED=5;
 public boolean vpn,validated; public boolean hasTransport(int t){return t==TRANSPORT_WIFI||(t==TRANSPORT_VPN&&vpn);}
 public boolean hasCapability(int c){return validated;}}""",
            'org/telegram/ui/NetworkTest.java': """package org.telegram.ui;import android.content.Context;
public class NetworkTest {public static void main(String[] a){Context c=new Context();
 assert TelegyouConnectionTrace.network(c).equals("wifi_unvalidated");
 c.manager.caps.vpn=true;c.manager.caps.validated=true;
 assert TelegyouConnectionTrace.network(c).equals("wifi_vpn_validated");
 c.manager.active=null;assert TelegyouConnectionTrace.network(c).equals("offline");
 assert TelegyouConnectionTrace.network(null).equals("unknown");}}""",
        }
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for name, source in sources.items():
                path = root / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(source)
            subprocess.run(['javac', '-encoding', 'UTF-8', '-d', str(root)] +
                           [str(root / name) for name in sources] +
                           [str(ROOT / 'mod/java/TelegyouConnectionTrace.java')], check=True)
            subprocess.run(['java', '-ea', '-cp', str(root), 'org.telegram.ui.NetworkTest'], cwd=root, check=True)


if __name__ == '__main__':
    unittest.main()
