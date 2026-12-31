"""Run the generated reset failure handler with deterministic Telegram queues."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest


class DialogRecoveryTest(unittest.TestCase):
    def test_reset_failure(self):
        script = (Path(__file__).resolve().parents[1] / "111-dialog-recovery.sh").read_text()
        handler = script.split('    private void failDialogReset(', 1)[1].split('"""', 1)[0]
        src = '''class Reset {
    int resetGeneration, resetFailures, reloads, syncs;
    long owner=123;
    boolean resetingDialogs=true, gettingDifference=true, updating=true;
    Object resetDialogsAll=new Object(), resetDialogsPinned=new Object();
    Reset getConnectionsManager(){return this;}
    Reset getNotificationCenter(){return this;}
    Reset getUserConfig(){return this;}
    void getDifference(){syncs++;}
    void postNotificationName(int id){reloads++;}
    long getClientUserId(){return owner;}
    void setIsUpdating(boolean v){updating=v;}
    static class NotificationCenter {static int dialogsNeedReload;}
    static class Utilities {
        static Utilities stageQueue=new Utilities();
        void postRunnable(Runnable r){r.run();}
    }
    static class AndroidUtilities {
        static Runnable delayed;
        static int delay;
        static void runOnUIThread(Runnable r){r.run();}
        static void runOnUIThread(Runnable r,int ms){delay=ms; delayed=r;}
    }
    private void failDialogReset(''' + handler + '''
    public static void main(String[] args){
        Reset r = new Reset();
        r.failDialogReset(0,123,true);
        assert !r.resetingDialogs && !r.gettingDifference && !r.updating;
        assert r.resetDialogsAll==null && r.resetDialogsPinned==null;
        assert AndroidUtilities.delay==3000;
        r.failDialogReset(0,123,true);
        assert r.reloads==1;
        AndroidUtilities.delayed.run();
        assert r.syncs==1;
        r.failDialogReset(1,123,true);
        assert AndroidUtilities.delay==12000;
        r.owner=456;
        AndroidUtilities.delayed.run();
        assert r.syncs==1;
        AndroidUtilities.delayed=null;
        r.failDialogReset(2,456,true);
        assert AndroidUtilities.delayed==null;
        new Reset().failDialogReset(0,123,false);
        assert AndroidUtilities.delayed==null;
    }
}'''
        with tempfile.TemporaryDirectory() as d:
            source = Path(d) / 'Reset.java'
            source.write_text(src)
            compiler = ['java','-jar',os.environ['ECJ_JAR'],'-17','-nowarn'] if 'ECJ_JAR' in os.environ else ['javac']
            subprocess.run(compiler + [str(source)], check=True)
            subprocess.run(['java','-ea','-cp',d,'Reset'], check=True)
