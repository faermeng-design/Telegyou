import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class HistoryRetry(unittest.TestCase):
    def test_request_isolation(self):
        src = (Path(__file__).parents[1]/'115-chat-history.sh').read_text()
        methods = src[src.index('    private int telegyouHistoryIndex'):src.index('        } else if (getParentActivity()')]
        harness = '''
import java.util.ArrayList;
class Run {
    static class AndroidUtilities {
        static Runnable pending;
        static int delay;
        static void runOnUIThread(Runnable r, int ms){ pending=r; delay=ms; }
        static void cancelRunOnUIThread(Runnable r){ if (pending==r) pending=null; }
    }
    static class ConnectionsManager { static int ConnectionStateConnected=3, ConnectionStateUpdating=5; }
    static class MessagesController { static int LOAD_FROM_UNREAD=2; }
    static class TLRPC { static class TL_error { int code; TL_error(int n){code=n;} } }
    ArrayList<Integer> waitingForLoad=new ArrayList<>(), messages=new ArrayList<>();
    int state=3, requests, dialog_id=1, chatMode, MODE_DEFAULT, mergeDialogId, initialMessagesSize, classGuid, threadMessageId, replyMaxReadId, lastLoadIndex=3;
    boolean isPaused, firstLoading=true, loadInfo, isTopic;
    Object currentEncryptedChat;
    boolean isThreadChat(){return false;}
    Run getConnectionsManager(){return this;}
    int getConnectionState(){return state;}
    Run getMessagesController(){return this;}
    void retryTelegyouHistory(Object... args){ requests++; assert args.length==10 && args[7].equals((long)threadMessageId) && args[8].equals(replyMaxReadId) && args[9].equals(telegyouHistoryAnchor) && args[5].equals(telegyouHistoryIndex); }
''' + methods + '''
        }
    }
    public static void main(String[] args){
        Run c=new Run();
        c.telegyouHistoryIndex=1; c.telegyouHistoryDialog=1;
        c.waitingForLoad.add(1); c.waitingForLoad.add(2);
        TLRPC.TL_error timeout=new TLRPC.TL_error(500);
        c.telegyouHistoryFailed(2,timeout);
        c.telegyouHistoryFailed(1,new TLRPC.TL_error(420));
        assert c.telegyouHistoryIndex==-1;
        c.telegyouHistoryIndex=1;
        assert AndroidUtilities.pending==null;
        c.telegyouHistoryFailed(1,timeout);
        assert AndroidUtilities.delay==1500;
        c.state=1;
        AndroidUtilities.pending.run();
        assert c.requests==0 && c.telegyouHistoryOffline;
        c.state=3;
        c.telegyouRetryHistory();
        assert c.requests==1 && c.waitingForLoad.contains(2) && c.waitingForLoad.contains(3);
        assert !c.waitingForLoad.contains(1);
        assert AndroidUtilities.delay==15000;
        AndroidUtilities.pending.run();
        assert AndroidUtilities.delay==4500;
        Runnable late=AndroidUtilities.pending;
        c.telegyouStopHistory();
        late.run();
        assert AndroidUtilities.pending==null && c.requests==1;
        c.telegyouHistoryIndex=3; c.isPaused=true;
        c.telegyouExpired();
        AndroidUtilities.pending.run();
        assert c.telegyouHistoryPaused && c.requests==1;
        c.isPaused=false;
        c.isTopic=true; c.threadMessageId=77; c.replyMaxReadId=120; c.telegyouHistoryAnchor=123;
        c.telegyouRetryHistory();
        assert c.requests==1; // switched topic
        c.telegyouHistoryThread=77;
        c.telegyouRetryHistory();
        assert c.requests==2;
        c.dialog_id=7;
        c.telegyouRetryHistory();
        assert c.requests==2;
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)/'Run.java'
            path.write_text(harness)
            compiler = ['java','-jar',os.environ['ECJ_JAR'],'-17','-nowarn'] if 'ECJ_JAR' in os.environ else ['javac']
            subprocess.run(compiler + [str(path)], check=True)
            subprocess.run(['java','-ea','-cp',d,'Run'], check=True)
