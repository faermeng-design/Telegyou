"""Drive the Android notice listener and per-sender mute clock deterministically."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class NoticeTest(unittest.TestCase):
    def test_gestures(self):
        root = Path(__file__).resolve().parents[1] / 'java'
        toast = (root / 'TelegyouQuestToast.java').read_text()
        typing = (root / 'TelegyouTyping.java').read_text()
        logic = (toast[toast.index('private static final long HOLD_MS'):toast.index('private static final class NoticeCard')]
                 + toast[toast.index('public static void attachSwipe'):toast.index('private static View rewardImage')]
                 + typing[typing.index('private static final HashMap<String, Long> mutedUntil'):typing.index('static void dismissForReward')])
        source = '''
import java.util.*;
class Notice {
 static class SystemClock {
    static long now;
    static long elapsedRealtime(){return now;}
    static long uptimeMillis(){return now;}
 }
 static class MotionEvent {
    static final int ACTION_DOWN=0,ACTION_MOVE=2,ACTION_UP=1,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5;
    int a,x;
    MotionEvent(int action,int raw){a=action;x=raw;}
    int getActionMasked(){return a;}
    float getRawX(){return x;}
    float getRawY(){return 0;}
 }
 static class ViewConfiguration {
    static ViewConfiguration get(Object c){return new ViewConfiguration();}
    int getScaledTouchSlop(){return 8;}
 }
 static class HapticFeedbackConstants {static int LONG_PRESS;}
 static View current;
 static int dp(int n){return n;}
 static void followInput(View v){}
 static class ViewGroup {void removeView(View v){}}
 static class View {
    interface OnTouchListener {boolean onTouch(View v, MotionEvent e);}
    OnTouchListener listener;
    java.util.function.Consumer<View> click;
    void setOnClickListener(java.util.function.Consumer<View> c){click=c;}
    void setOnTouchListener(OnTouchListener l){listener=l;}
    Object getParent(){return null;}
    void setAlpha(float f){}
    void setTranslationX(float f){}
    void setTranslationY(float f){}
    void setScaleX(float f){}
    void setScaleY(float f){}
    View animate(){return this;}
    View translationX(float f){return this;}
    View translationY(float f){return this;}
    View alpha(float f){return this;}
    View setDuration(long t){return this;}
    View withEndAction(Runnable r){r.run();return this;}
    void cancel(){}
    void start(){}
 }
 static class NoticeCard extends View {
    boolean holding;
    long started, deadline;
    Runnable pending;
    void postDelayed(Runnable r,long t){pending=r;deadline=SystemClock.now+t;}
    void removeCallbacks(Runnable r){if(pending==r)pending=null;}
    void tick(long t){SystemClock.now+=t;if(pending!=null && deadline<=SystemClock.now)pending.run();}
    void event(int a,int x){listener.onTouch(this,new MotionEvent(a,x));}
    boolean isShown(){return true;}
    boolean hasWindowFocus(){return true;}
    Object getContext(){return null;}
    void performClick(){click.accept(this);}
    void performHapticFeedback(int n){}
    void setPressed(boolean p){}
    void invalidate(){}
 }
 static int opens,dismissals;
 public static void main(String[] args){
    NoticeCard c=new NoticeCard();
    attachSwipeAndClick(c,false,()->dismissals++,()->opens++);
    c.event(0,0);c.tick(999);assert c.holding;c.event(1,0);c.tick(100);
    assert !c.holding && opens==0;
    c.event(0,0);c.tick(1000);assert opens==1 && c.listener==null;
    c=new NoticeCard();
    attachSwipeAndClick(c,false,()->dismissals++,()->opens++);
    c.event(0,0);c.event(2,80);c.event(3,80);c.tick(1100);
    assert dismissals==0 && opens==1;
    c.event(0,0);c.tick(800);c.event(2,-60);c.tick(400);c.event(1,-60);
    assert dismissals==1 && opens==1;
    mute(0,11);assert !muted(1,11) && !muted(0,12);
    c.tick(59999);assert muted(0,11);c.tick(1);assert !muted(0,11);
    mute(0,11);onChatLeft();assert !muted(0,11);
 }
''' + logic.replace('android.view.', '').replace('android.os.', '') + '}'
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'Notice.java'
            path.write_text(source)
            if 'ECJ_JAR' in os.environ:
                subprocess.run(['java', '-jar', os.environ['ECJ_JAR'], '-17', '-nowarn', str(path)], check=True)
                subprocess.run(['java', '-ea', '-cp', directory, 'Notice'], check=True)
            else:
                subprocess.run(['java', '-ea', str(path)], check=True)
