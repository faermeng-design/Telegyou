import pathlib
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]

class LocalPinsTest(unittest.TestCase):
    def test_account_isolation_and_order(self):
        with tempfile.TemporaryDirectory() as temp:
            p = pathlib.Path(temp)
            sources = {
                'android/content/SharedPreferences.java': '''package android.content;
public interface SharedPreferences { long getLong(String k,long d); Editor edit();
interface Editor { Editor putLong(String k,long v); Editor remove(String k); void apply(); } }''',
                'org/telegram/messenger/UserConfig.java': '''package org.telegram.messenger;
public class UserConfig { public static long userId=123; public static UserConfig getInstance(int a){return new UserConfig();}
public long getClientUserId(){return userId;} }''',
                'org/telegram/messenger/ApplicationLoader.java': '''package org.telegram.messenger;
import java.util.*; import android.content.SharedPreferences;
public class ApplicationLoader { public static final Context applicationContext=new Context();
public static class Context { Map<String,Prefs> prefs=new HashMap<>();
public SharedPreferences getSharedPreferences(String n,int m){return prefs.computeIfAbsent(n,k->new Prefs());} }
static class Prefs implements SharedPreferences,SharedPreferences.Editor { Map<String,Long> map=new HashMap<>();
public long getLong(String k,long d){return map.getOrDefault(k,d);} public Editor edit(){return this;}
public Editor putLong(String k,long v){map.put(k,v);return this;} public Editor remove(String k){map.remove(k);return this;} public void apply(){} } }''',
                'org/telegram/messenger/TestPins.java': '''package org.telegram.messenger;
public class TestPins { public static void main(String[] args) {
TelegyouLocalPins.set(0, 10, true); long first=TelegyouLocalPins.order(0,10);
TelegyouLocalPins.set(0, 20, true); if(first<=0 || TelegyouLocalPins.order(0,20)<=first) throw new AssertionError("order");
TelegyouLocalPins.swap(0,10,20); if(TelegyouLocalPins.order(0,10)<=TelegyouLocalPins.order(0,20)) throw new AssertionError("reorder");
if(TelegyouLocalPins.contains(1,10)) throw new AssertionError("account isolation");
UserConfig.userId=456; if(TelegyouLocalPins.contains(0,10)) throw new AssertionError("user isolation");
UserConfig.userId=123;
TelegyouLocalPins.set(0,10,false); if(TelegyouLocalPins.contains(0,10) || !TelegyouLocalPins.contains(0,20)) throw new AssertionError("unpin"); } }''',
            }
            for name, value in sources.items():
                target = p / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(value)
            java = ROOT / 'mod/java/TelegyouLocalPins.java'
            subprocess.run(['javac', '-d', str(p), *[str(p/name) for name in sources], str(java)], check=True)
            subprocess.run(['java', '-cp', str(p), 'org.telegram.messenger.TestPins'], check=True)

if __name__ == '__main__':
    unittest.main()
