"""Exercise the real UI queue with a deterministic fake Android UI thread."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest


class InventoryNotifications(unittest.TestCase):
    def test_grants(self):
        source = (Path(__file__).resolve().parents[1] / 'java/TelegyouQuests.java').read_text()
        queue = source[source.index('    private static final java.util.Set<Long> pendingGrants'):
                       source.index('    private static void syncServer()')]
        code = '''
import java.util.*;
class Grants {
    static Set<String> shownNotificationIds = new HashSet<>();
    static String account = "A";
    static List<Long> ack = new ArrayList<>();
    static Queue<Runnable> tasks = new ArrayDeque<>();
    static boolean busy, visible = true;
    static int shows;
    static class JSONObject {
        long id;
        String optString(String key, String... fallback) {return "award";}
        JSONObject put(String k, JSONArray ids) {id = ids.id; return this;}
    }
    static class JSONArray {
        long id;
        JSONArray put(long i) {id=i; return this;}
    }
    static class AndroidUtilities {
        static void runOnUIThread(Runnable r, long delay) {tasks.add(r);}
    }
    static class TelegyouAccountSession {
        static String currentAccountId() {return account;}
    }
    static class TelegyouQuestToast {
        static boolean isShowing() {return busy;}
        static boolean showGrant(String... data) {
            if (!visible) return false;
            busy = true;
            shows++;
            return true;
        }
    }
    static class TelegyouTestQuest {
        interface Callback {void done(Object r, Object e);}
        static void call(String action, JSONObject body, Callback cb) {
            assert action.equals("quest_ack");
            ack.add(body.id);
        }
    }
    public static void main(String[] args) {
        JSONObject badge = new JSONObject();
        queueGrant(1,badge); queueGrant(1,badge); queueGrant(2,badge);
        assert tasks.size()==2;
        tasks.remove().run(); tasks.remove().run();
        assert shows==1 && ack.equals(List.of(1L));
        busy=false; tasks.remove().run();
        assert shows==2 && ack.equals(List.of(1L,2L));
        queueGrant(2,badge); tasks.remove().run();
        assert shows==2;
        busy=false; visible=false;
        queueGrant(3,badge); tasks.remove().run();
        assert !ack.contains(3L);
        visible=true;
        queueGrant(3,badge); account="B"; tasks.remove().run();
        assert shows==2 && !ack.contains(3L);
        account="A"; queueGrant(3,badge); tasks.remove().run();
        assert shows==3 && ack.contains(3L);
    }
''' + queue.replace('org.telegram.ui.', '') + '}'
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / 'Grants.java'
            path.write_text(code)
            if 'ECJ_JAR' in os.environ:
                subprocess.run(['java','-jar',os.environ['ECJ_JAR'],'-17','-nowarn',str(path)],check=True)
                subprocess.run(['java','-ea','-cp',d,'Grants'],check=True)
            else:
                subprocess.run(['java','-ea',str(path)],check=True)
