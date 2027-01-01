"""Exercise the actual network recovery controller with a deterministic event loop."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class RecoveryTest(unittest.TestCase):
    def test_handover_and_retry(self):
        root = Path(__file__).resolve().parents[1]
        src = (root / 'java/TelegyouNetworkRecovery.java').read_text()
        src = src[src.index('/**'):]
        harness = '''
class Handler {
    static java.util.Map<Runnable,Long> callbacks = new java.util.LinkedHashMap<>();
    Handler(Looper main) {}
    void removeCallbacks(Runnable r) { callbacks.remove(r); }
    void postDelayed(Runnable r, long delay) { callbacks.put(r,delay); }
    static void step(long expected) {
        assert callbacks.size()==1 : callbacks.size();
        Runnable task = callbacks.keySet().iterator().next();
        assert callbacks.remove(task)==expected;
        SystemClock.now += expected;
        task.run();
    }
}
class Looper { static Looper getMainLooper(){return null;} }
class SystemClock {static long now=100000; static long elapsedRealtime(){return now;}}
class UserConfig {
    static final int MAX_ACCOUNT_COUNT=3;
    static UserConfig[] all={new UserConfig(11),new UserConfig(22),new UserConfig(0)};
    long id;
    UserConfig(long n){id=n;}
    static UserConfig getInstance(int i){return all[i];}
    boolean isClientActivated(){return id!=0;}
    long getClientUserId(){return id;}
}
class ConnectionsManager {
    static final int ConnectionStateConnected=3,ConnectionStateUpdating=5;
    static ConnectionsManager[] all={new ConnectionsManager(),new ConnectionsManager(),new ConnectionsManager()};
    static ConnectionsManager getInstance(int i){return all[i];}
    int state=3,checks,push,resumes;
    int getConnectionState(){return state;}
    void checkConnection(){checks++;}
    void resumeNetworkMaybe(){resumes++;}
    void setPushConnectionEnabled(boolean on){push++;}
}
class ApplicationLoader {
    static boolean online=true, mainInterfacePaused=true;
    static void refreshNetworkSnapshot(){}
    static boolean isNetworkOnline(){return online;}
}
class NotificationsService {static boolean isEnabled(){return true;}}
class MessagesController {
    static boolean enabled=true;
    static MessagesController[] all={new MessagesController(),new MessagesController()};
    static MessagesController getInstance(int i){return all[i];}
    static MessagesController getGlobalNotificationsSettings(){return all[0];}
    boolean getBoolean(String key,boolean fallback){return enabled;}
    int sync;
    void getDifference(){sync++;}
}
class Utilities {
    static Utilities stageQueue=new Utilities();
    java.util.List<Runnable> queue=new java.util.ArrayList<>();
    void postRunnable(Runnable r){queue.add(r);}
    static void flush(){stageQueue.queue.forEach(Runnable::run);stageQueue.queue.clear();}
}
class FileLog {static void e(Throwable t){throw new AssertionError(t);}}
class Run {
    public static void main(String[] args) {
        ConnectionsManager a=ConnectionsManager.all[0], b=ConnectionsManager.all[1];
        TelegyouNetworkRecovery.serviceStarted();
        UserConfig.all[1].id=33;
        Utilities.flush();
        assert MessagesController.all[0].sync==1 && MessagesController.all[1].sync==0;
        assert a.push==1 && b.push==1 && ConnectionsManager.all[2].checks==0;
        SystemClock.now+=45000;
        TelegyouNetworkRecovery.heartbeat();
        assert a.checks==1 && a.push==1;
        Utilities.flush();
        assert MessagesController.all[1].sync==1;
        ApplicationLoader.online=false;
        TelegyouNetworkRecovery.networkChanged();
        TelegyouNetworkRecovery.networkChanged();
        Handler.step(1200);
        assert a.resumes==1 && Handler.callbacks.isEmpty();
        ApplicationLoader.online=true;
        MessagesController.enabled=false;
        a.state=1;
        b.state=5;
        TelegyouNetworkRecovery.networkChanged();
        Handler.step(1200);
        assert a.resumes==2 && a.push==1;
        Handler.step(5000); Handler.step(15000); Handler.step(45000);
        assert Handler.callbacks.isEmpty() && a.resumes==5;
        Utilities.flush();
        assert MessagesController.all[1].sync==1;
        a.state=3;
        SystemClock.now+=900000;
        TelegyouNetworkRecovery.heartbeat();
        Utilities.flush();
        assert MessagesController.all[0].sync==4;
        TelegyouNetworkRecovery.serviceStopped();
        int before=a.checks;
        TelegyouNetworkRecovery.networkChanged();
        Handler.step(1200);
        assert before==a.checks;
        ApplicationLoader.mainInterfacePaused=false;
        a.state=2;
        TelegyouNetworkRecovery.foreground();
        Handler.step(500);
        assert a.checks>before;
        a.state=3;
        Handler.step(5000);
        assert Handler.callbacks.isEmpty();
        // A transport can stall while the active Android network never changes.
        a.state=4;
        TelegyouNetworkRecovery.transportChanged(4);
        TelegyouNetworkRecovery.transportChanged(4);
        Handler.step(5000);
        Handler.step(5000); Handler.step(15000); Handler.step(45000);
        // State flapping must not reset the retry budget every five seconds.
        TelegyouNetworkRecovery.transportChanged(4);
        ApplicationLoader.online=false;
        Handler.step(60000);
        ApplicationLoader.mainInterfacePaused=true;
        Handler.step(60000);
        assert Handler.callbacks.isEmpty();
        // A disconnected transport must recover while the foreground service keeps the app alive.
        ApplicationLoader.online=true;
        a.state=3; b.state=3;
        TelegyouNetworkRecovery.serviceStarted();
        Handler.callbacks.clear();
        int backgroundChecks=a.checks;
        a.state=4;
        TelegyouNetworkRecovery.transportChanged(4);
        Handler.step(5000);
        assert a.checks>backgroundChecks;
        TelegyouNetworkRecovery.serviceStopped();
        Handler.callbacks.clear();
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / 'TelegyouNetworkRecovery.java'
            path.write_text(src + harness)
            compiler = ['java','-jar',os.environ['ECJ_JAR'],'-17','-nowarn'] if 'ECJ_JAR' in os.environ else ['javac']
            subprocess.run(compiler + [str(path)], check=True)
            subprocess.run(['java','-ea','-cp',d,'Run'], check=True)
