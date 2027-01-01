import json
from pathlib import Path
import runpy
import shutil
import subprocess
import tempfile
import unittest
from test_login_snow_410 import run_java

ROOT = Path(__file__).resolve().parents[2]


class Connection501(unittest.TestCase):
    def test_firebase_client_only(self):
        configure = runpy.run_path(str(ROOT / 'Tools/configure_fcm.py'))['configure']
        info = dict(android_client_info=dict(package_name="com.telegyou.app.beta"),
                    mobilesdk_app_id="1:123:android:test")
        data = dict(project_info=dict(project_id="test", project_number="123"),
                    client=[dict(client_info=info, api_key=[dict(current_key="demo")])])
        with tempfile.TemporaryDirectory() as tmp:
            dest = Path(tmp) / 'TMessagesProj_App/src/afatDebug/google-services.json'
            for invalid in [dict(type="service_account"), dict(data, private_key="demo"), dict(data, client=[])]:
                with self.assertRaises(ValueError):
                    configure(json.dumps(invalid), Path(tmp))
                self.assertFalse(dest.exists())
            configure(json.dumps(data), Path(tmp))
            self.assertEqual(json.loads(dest.read_text()), data)

    def test_inventory_retry(self):
        s = (ROOT / 'mod/java/TelegyouInventoryFragment.java').read_text()
        run_java('''class Test {
            boolean reconnect, loading, saving, badgesLoaded, alive=true;
            int generation, reads, loads;
            boolean active(int g){return alive;}
            Test pins=this, status=this;
            Object getParentActivity(){return this;}
            void retryRead(){reads++;}
            void load(){if(!loading)loads++;loading=true;}
            String text;
            void setText(String v){text=v;}
            void append(String v){text+=v;}
            void setClickable(boolean b){}
            void setOnClickListener(java.util.function.Consumer<Object> listener){}
            static class TelegyouBannerFragment {static class ServiceError extends Exception {
                int status; ServiceError(int code){status=code;}
            }}
            static class TelegyouSessionStore {static class PairingRequired extends Exception {}}
            static class org {static class json {static class JSONException extends Exception {}}}
            static class TelegyouDataConsent {static int starts;static void openFromSettings(Object a){starts++;}}
        ''' + s[s.index('    private void retry()'):s.index('    private void load()')] + '''
            public static void main(String[] args){
                Test t=new Test();
                t.showFailure(new java.net.SocketTimeoutException());
                t.retry(); t.retry();
                assert t.loads==1 && t.reads>0;
                t.showFailure(new TelegyouBannerFragment.ServiceError(429));
                assert t.text.contains("429") && !t.reconnect;
                t.showFailure(new TelegyouBannerFragment.ServiceError(401));
                t.retry();
                assert TelegyouDataConsent.starts==1 && t.loads==1;
                t.alive=false; t.retry();
                assert TelegyouDataConsent.starts==1;
            }
        }''')

    @unittest.skipUnless(shutil.which("g++"), "requires C++ compiler")
    def test_delayed_dns_response_after_reconnect(self):
        s = (ROOT / 'TMessagesProj/jni/tgnet/ConnectionSocket.cpp').read_text()
        methods = s[s.index('void ConnectionSocket::cancelLookup'):s.index('void ConnectionSocket::onHostNameResolved')]
        src = '''
#include <cassert>
#include <map>
#include <functional>
#include <string>
#include <cstdint>
constexpr int MAX_ACCOUNT_COUNT=5;
struct ConnectionSocket;
struct ConnectionsManager {
    std::map<int64_t, ConnectionSocket*> pendingLookups;
    std::function<void()> task;
    void scheduleTask(std::function<void()> t){task=t;}
    static ConnectionsManager& getInstance(int i){static ConnectionsManager m[5];return m[i];}
};
struct ConnectionSocket {
    int instanceNum=2, calls=0;
    int64_t lookupId=7;
    std::string waitingForHostResolve="example.test";
    void cancelLookup();
    static void resolveLookup(int64_t, std::string, std::string);
    void onHostNameResolved(std::string,std::string,bool){calls++;}
};
''' + methods + '''
int main(){
    auto &m=ConnectionsManager::getInstance(2);
    ConnectionSocket socket;
    m.pendingLookups[7]=&socket;
    socket.resolveLookup(7,"example.test","127.0.0.1");
    socket.cancelLookup();
    socket.lookupId=12;
    socket.waitingForHostResolve="example.test";
    m.pendingLookups[12]=&socket;
    m.task();
    assert(socket.calls==0);
    socket.resolveLookup(12,"example.test","127.0.0.1");
    m.task(); m.task();
    assert(socket.calls==1 && m.pendingLookups.empty());
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "dns"
            subprocess.run(["g++","-std=c++17","-x","c++","-","-o",exe],input=src,text=True,check=True)
            subprocess.run([exe],check=True)
