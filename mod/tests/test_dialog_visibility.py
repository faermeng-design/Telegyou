"""Run the generated retry and proxy filtering logic with deterministic state."""
import ast
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


def patches():
    script = (ROOT / '120-dialog-visibility.sh').read_text().split("python3 - <<'PY'\n", 1)[1].rsplit('\nPY', 1)[0]
    return [tuple(ast.literal_eval(a) for a in n.args) for n in ast.walk(ast.parse(script))
            if isinstance(n, ast.Call) and isinstance(n.func, ast.Name) and n.func.id == 'patch']


def run_java(source):
    with tempfile.TemporaryDirectory() as d:
        p = Path(d) / 'Check.java'
        p.write_text(source)
        subprocess.run(['javac', str(p)], check=True, capture_output=True)
        subprocess.run(['java', '-ea', '-cp', d, 'Check'], check=True, capture_output=True)


class DialogVisibilityTest(unittest.TestCase):
    def test_reconnection_retry_is_bounded_and_preserves_folders(self):
        replacement = next(new for file, old, new in patches() if 'recoverTelegyouDialogPages() {' in new)
        method = replacement[:replacement.index('    public void loadDialogs(')]
        run_java('''class Check {
            static long time=100000;
            static class android {static class os {static class SystemClock {
                static long elapsedRealtime(){return time;}
            }}}
            static class ApplicationLoader {static boolean mainInterfacePaused;}
            static class ConnectionsManager {static int ConnectionStateConnected=3;}
            static class Flags {
                int[] v=new int[2];
                int get(int f){return v[f];}
                void delete(int f){v[f]=0;}
            }
            static class BoolFlags {boolean[] v=new boolean[2]; boolean get(int f){return v[f];}}
            boolean resetingDialogs, active=true;
            int state=3, calls;
            Flags pageFailures=new Flags();
            BoolFlags loadingDialogs=new BoolFlags(), serverDialogsEndReached=new BoolFlags();
            Check getUserConfig(){return this;}
            Check getConnectionsManager(){return this;}
            boolean isClientActivated(){return active;}
            int getConnectionState(){return state;}
            void loadDialogs(int folder,int offset,int count,boolean cache){
                assert offset==0 && count==100 && !cache;
                calls++; loadingDialogs.v[folder]=true;
            }
        '''+method+'''
            public static void main(String[] a){
                Check c=new Check();
                c.recoverTelegyouDialogPages(); assert c.calls==0;
                c.pageFailures.v[0]=3; c.pageFailures.v[1]=3;
                c.state=1; c.recoverTelegyouDialogPages(); assert c.calls==0;
                c.state=3; ApplicationLoader.mainInterfacePaused=true;
                c.recoverTelegyouDialogPages(); assert c.calls==0;
                ApplicationLoader.mainInterfacePaused=false; c.resetingDialogs=true;
                c.recoverTelegyouDialogPages(); assert c.calls==0;
                c.resetingDialogs=false; c.serverDialogsEndReached.v[1]=true;
                c.recoverTelegyouDialogPages(); assert c.calls==1;
                assert c.pageFailures.get(0)==0 && c.pageFailures.get(1)==3;
                c.loadingDialogs.v[0]=false; c.pageFailures.v[0]=3;
                c.recoverTelegyouDialogPages(); assert c.calls==1;
                time+=30000; c.serverDialogsEndReached.v[1]=false;
                c.recoverTelegyouDialogPages(); assert c.calls==3;
                c.active=false; time+=30000; c.loadingDialogs.v[0]=false; c.pageFailures.v[0]=3;
                c.recoverTelegyouDialogPages(); assert c.calls==3;
            }
        }''')

    def test_proxy_sponsor_does_not_fetch_or_insert_peer(self):
        replacement = next(new for file, old, new in patches() if 'if (res.proxy)' in new)
        start = replacement.index('                if (res.proxy)')
        block = replacement[start:replacement.index('\n\n                long did;')]
        # Same membership rule as removePromoDialog, exercised with joined and unjoined peers.
        run_java('''class Check {
            static int PROMO_TYPE_PROXY=0;
            int promoDialogType=0, nextPromoInfoCheckTime,checkingPromoInfoRequestId=123;
            long promoDialogId=42;
            String proxyDialogAddress="old";
            boolean checkingPromoInfo=true,joined,visible=true;
            int suggestions, peerRequests;
            static class Res {boolean proxy=true;int expires=42; Object pending_suggestions,dismissed_suggestions,custom_pending_suggestion;}
            static class AndroidUtilities {static void runOnUIThread(Runnable r){r.run();}}
            Check getConnectionsManager(){return this;}
            int getCurrentTime(){return 100;}
            Check getGlobalMainSettings(){return this;}
            Check edit(){return this;}
            Check remove(String key){return this;}
            Check putInt(String key,int value){return this;}
            void apply(){}
            void applyServerSuggestions(Object p,Object d,Object c){suggestions++;}
            void removePromoDialog(){if (!joined) visible=false;}
            void response(Res res){
        '''+block+'''
                peerRequests++;
            }
            public static void main(String[] args){
                Check c=new Check();c.response(new Res());
                assert c.peerRequests==0 && c.suggestions==1 && !c.visible;
                assert c.promoDialogId==0 && c.proxyDialogAddress==null;
                assert !c.checkingPromoInfo && c.checkingPromoInfoRequestId==0;
                assert c.nextPromoInfoCheckTime>=3700;
                Check member=new Check();member.joined=true;member.response(new Res());
                assert member.visible && member.peerRequests==0;
                Check psa=new Check();psa.promoDialogType=1;psa.response(new Res());
                assert psa.visible && psa.promoDialogId==42;
                Res regular=new Res();regular.proxy=false;
                Check normal=new Check();normal.response(regular);
                assert normal.peerRequests==1 && normal.suggestions==0;
            }
        }''')
