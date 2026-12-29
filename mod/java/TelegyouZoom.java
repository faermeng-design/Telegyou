package org.telegram.ui;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Shared short tap presets and continuous drag ruler. */
public final class TelegyouZoom extends LinearLayout {
    public interface Listener { void changed(float ratio); }
    private final Listener listener;
    private float ratio=1, min=.5f,max=5;
    private final TextView chip;
    private final LinearLayout presets;
    private final Ruler ruler;
    private float origin,start;
    private boolean dragging;
    private final Runnable collapse=()->mode(0);
    private TextView label(String s){
        TextView t=new TextView(getContext());t.setText(s);t.setTextSize(14);t.setGravity(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setTextColor(0xffffffff);return t;
    }
    private void paintChip(TextView v,boolean active){
        v.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(dp(22),active?TelegyouPalette.primary():0xc9211f26));
        v.setTextColor(active?TelegyouPalette.onPrimary():Color.WHITE);
    }
    public TelegyouZoom(Context c,Listener l){
        super(c);listener=l;setGravity(17);setOrientation(VERTICAL);
        chip=label("1.0×");paintChip(chip,false);addView(chip,new LayoutParams(dp(62),dp(44)));
        presets=new LinearLayout(c);presets.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(dp(24),0xda211f26));
        for(float f:new float[]{.5f,1,2,3}){
            TextView b=label((f==.5f?"0.5":String.valueOf((int)f))+"×");b.setTag(f);
            b.setOnClickListener(v->{change(f);later();});presets.addView(b,new LayoutParams(dp(50),dp(44)));
        }
        addView(presets);ruler=new Ruler(c);addView(ruler,new LayoutParams(dp(220),dp(42)));
        chip.setOnClickListener(v->{mode(1);later();});
        OnTouchListener drag=(v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:removeCallbacks(collapse);origin=e.getRawX();start=ratio;dragging=false;getParent().requestDisallowInterceptTouchEvent(true);break;
                case MotionEvent.ACTION_MOVE:
                    float delta=e.getRawX()-origin;
                    if(Math.abs(delta)>dp(5)){
                        dragging=true;mode(2);change(start+delta/dp(110));
                    }break;
                case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP:
                    if(dragging){mode(1);later();v.setPressed(false);return true;}
                    later();break;
            }return dragging;
        };
        chip.setOnTouchListener(drag);
        for(int i=0;i<4;i++)presets.getChildAt(i).setOnTouchListener(drag);
        mode(0);sync(1);
    }
    private void later(){removeCallbacks(collapse);postDelayed(collapse,2300);}
    private void mode(int state){
        chip.setVisibility(state==1?GONE:VISIBLE);presets.setVisibility(state==1?VISIBLE:GONE);
        ruler.setVisibility(state==2?VISIBLE:GONE);
        if(state==1){presets.setScaleX(.65f);presets.animate().scaleX(1).setDuration(180).start();}
    }
    public void range(float lo,float hi){min=lo;max=Math.max(lo,hi);sync(ratio);}
    private void change(float f){sync(f);listener.changed(ratio);}
    public void sync(float f){
        ratio=Math.max(min,Math.min(max,Math.round(f*10)/10f));
        chip.setText(String.format(java.util.Locale.US,"%.1f×",ratio));
        for(int i=0;i<4;i++){TextView v=(TextView)presets.getChildAt(i);float x=(Float)v.getTag();
            v.setEnabled(x>=min&&x<=max);v.setAlpha(v.isEnabled()?1:.35f);paintChip(v,Math.abs(x-ratio)<.05f);}
        ruler.invalidate();
    }
    protected void onDetachedFromWindow(){removeCallbacks(collapse);super.onDetachedFromWindow();}
    private final class Ruler extends View {
        final Paint p=new Paint(1);
        Ruler(Context c){super(c);setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(dp(20),0xda211f26));}
        protected void onDraw(Canvas c){
            p.setStrokeWidth(dp(2));
            for(int i=Math.round(min*10);i<=Math.round(max*10);i++){
                float x=getWidth()/2f+(i-ratio*10)*dp(8);
                p.setColor(Math.abs(x-getWidth()/2f)<1?TelegyouPalette.primary():0xbbffffff);
                c.drawLine(x,dp(i%5==0?7:15),x,dp(31),p);
            }
        }
    }
}
