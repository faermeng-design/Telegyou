    public java.util.function.Consumer<Boolean> roundAction;
    private android.widget.TextView rateButton,zoomButton,clock,cameraLabel,pausedLabel;
    private View sendRound;
    private android.view.GestureDetector tapDetector;
    private long timerTick=-1;
    private boolean flashTint;
    private android.graphics.drawable.GradientDrawable dot;
    private android.widget.PopupWindow ratePopup;

    private android.widget.TextView roundLabel(String text,int size){
        android.widget.TextView v=new android.widget.TextView(getContext());
        v.setText(text);
        v.setGravity(Gravity.CENTER);
        v.setTextColor(0xffe6e0e9);
        v.setTypeface(AndroidUtilities.bold());
        v.setTextSize(size);
        v.setSingleLine();
        return v;
    }
    private void dockAdd(LinearLayout row,View v,int w,int h,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(w),dp(h));
        lp.leftMargin=lp.rightMargin=dp(margin);
        v.setOnTouchListener((button,event)->{
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                float scale=action==MotionEvent.ACTION_DOWN?.94f:1f;
                button.animate().scaleX(scale).scaleY(scale).setDuration(150).start();
            }
            return false;
        });
        v.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16),0xff24212e,0xff3b354a));
        row.addView(v,lp);
    }
    private void installDock(Context context,LinearLayout tools){
        setBackgroundColor(0xd6100e14);
        zoomButton=roundLabel("1.0×",14);
        rateButton=roundLabel("FPS",13);
        dockAdd(tools,zoomButton,64,48,5);
        dockAdd(tools,rateButton,82,48,5);
        ((LinearLayout.LayoutParams)rateButton.getLayoutParams()).topMargin=dp(6);
        tools.getLayoutParams().height=dp(54);
        tools.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        zoomButton.setOnClickListener(v->{
            if(session==null||capabilities==null)return;
            float max=capabilities.getMaximumZoomRatio();
            float now=1+zoomProgress*(max-1);
            float next=now<1.49f?1.5f:now<1.99f?2:1;
            if(next>max)next=1;
            zoomProgress=max<=1?0:(next-1)/(max-1);
            session.setZoom(zoomProgress);
            zoomButton.setText(next+"×");
        });
        class FineZoom implements View.OnLongClickListener, View.OnTouchListener {
            boolean dragging;
            float lastX;
            public boolean onLongClick(View v) {
                if(session==null || capabilities==null || capabilities.getMaximumZoomRatio()<=1)return false;
                dragging=true;
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        lastX=e.getRawX();
                        dragging=false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float delta=e.getRawX()-lastX;
                        lastX=e.getRawX();
                        if(dragging && session!=null && capabilities!=null){
                            float range=capabilities.getMaximumZoomRatio()-1f;
                            if(range<=0)break;
                            float next=Math.max(0f,Math.min(1f,zoomProgress+delta/(dp(160)*range)));
                            if(session.setZoom(next)){
                                zoomProgress=next;
                                zoomButton.setText(String.format(java.util.Locale.ROOT,"%.2f×",1f+range*next));
                            }
                        }
                        break;
                    case MotionEvent.ACTION_CANCEL:
                    case MotionEvent.ACTION_UP:
                        if(dragging)v.getParent().requestDisallowInterceptTouchEvent(false);
                        dragging=false;
                }
                return false;
            }
        }
        FineZoom fineZoom=new FineZoom();
        zoomButton.setOnLongClickListener(fineZoom);
        zoomButton.setOnTouchListener(fineZoom);
        rateButton.setOnClickListener(v->rateMenu(true,0));
        LinearLayout actions=new LinearLayout(context);
        actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bottom=new LinearLayout.LayoutParams(-1,dp(56));
        bottom.topMargin=dp(6);
        buttonsLayout.addView(actions,bottom);
        android.widget.TextView cancel=roundLabel("×",28);
        cancel.setContentDescription(org.telegram.messenger.TelegyouLang.t("Отмена"));
        dockAdd(actions,cancel,56,56,6);
        clock=roundLabel("0:00,0",17);
        dockAdd(actions,clock,132,56,6);
        dot=new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(0xffff5449);dot.setBounds(0,0,dp(10),dp(10));
        clock.setCompoundDrawables(dot,null,null,null);
        clock.setPadding(dp(20),0,dp(12),0);
        clock.setOnClickListener(v->togglePause());
        sendRound=new View(context){
            final android.graphics.Paint paint=new android.graphics.Paint(1);
            final android.graphics.Path icon=androidx.core.graphics.PathParser.createPathFromPathData("M3.4 20.4l17.45-7.48a1 1 0 0 0 0-1.84L3.4 3.6a.993.993 0 0 0-1.39.91L2 9.12c0 .5.37.93.87.99L17 12 2.87 13.88c-.5.07-.87.5-.87 1l.01 4.61c0 .71.73 1.2 1.39.91z");
            protected void onDraw(android.graphics.Canvas c){
                paint.setColor(0xff381e72);c.save();c.translate(getWidth()/2f-dp(12),getHeight()/2f-dp(12));
                c.scale(dp(24)/24f,dp(24)/24f);c.drawPath(icon,paint);c.restore();
            }
        };
        sendRound.setContentDescription(org.telegram.messenger.TelegyouLang.t("Отправить"));
        dockAdd(actions,sendRound,56,56,6);
        sendRound.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16),0xffd0bcff,0xffbfa6f7));
        cancel.setOnClickListener(v->{if(session!=null&&roundAction!=null)roundAction.accept(false);});
        sendRound.setOnClickListener(v->{if(session!=null&&roundAction!=null)roundAction.accept(true);});
        cameraLabel=roundLabel("Front",11);
        pausedLabel=roundLabel(org.telegram.messenger.TelegyouLang.t("Пауза · нажмите для продолжения"),11);
        for(android.widget.TextView label:new android.widget.TextView[]{cameraLabel,pausedLabel}){
            label.setBackground(Theme.createRoundRectDrawable(dp(12),0xe624212e));
            label.setPadding(dp(10),0,dp(10),0);
            label.setTextColor(0xffd0bcff);
            previewContainer.addView(label,LayoutHelper.createFrame(-2,24,Gravity.CENTER_HORIZONTAL|(label==cameraLabel?Gravity.TOP:Gravity.BOTTOM),0,22,0,22));
        }
        tapDetector=new android.view.GestureDetector(context,new android.view.GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onSingleTapUp(MotionEvent e){if(!pinchZoomActive)togglePause();return true;}
            public void onLongPress(MotionEvent e){togglePreviewMuted();}
        });
        rateButton.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){if(ratePopup!=null)ratePopup.dismiss();}
        });
    }
    private void updateClock(long ms){
        long tick=Math.max(0,ms/100);
        if(timerTick==tick)return;
        timerTick=tick;
        long seconds=tick/10%60;
        clock.setText((tick/600)+":"+(seconds<10?"0":"")+seconds+","+(tick%10));
        dot.setAlpha(isRecordingState()?255-(int)Math.abs(5-tick%11)*32:100);
    }
    private void unavailable(int fps){
        android.widget.Toast.makeText(getContext(),fps+" FPS · "+org.telegram.messenger.TelegyouLang.t("Недоступно"),0).show();
    }
    private void rateMenu(boolean show,int fps){
        RoundVideoSession current=session;
        if(current==null)return;
        current.liveRates(fps,rates->{
            if(current!=session||!isAttachedToWindow()||!isShown())return;
            rateButton.setText(rates[0]>0?rates[0]+" FPS":"FPS");
            if(fps!=0&&rates[0]!=fps)unavailable(fps);
            if(!show)return;
            if(ratePopup!=null)ratePopup.dismiss();
            LinearLayout list=new LinearLayout(getContext());
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(dp(6),dp(6),dp(6),dp(6));
            list.setBackground(Theme.createRoundRectDrawable(dp(20),0xff24212e));
            android.widget.PopupWindow popup=new android.widget.PopupWindow(list,dp(196),-2,true);
            ratePopup=popup;
            popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            popup.setOutsideTouchable(true);
            popup.setOnDismissListener(()->{if(ratePopup==popup)ratePopup=null;});
            int i=1;
            for(int choice:new int[]{30,60}){
                boolean available=rates[i++]!=0;
                boolean selected=choice==rates[0];
                android.widget.TextView option=roundLabel(choice+" FPS"+(selected?"     ✓":""),14);
                option.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14),selected?0xff382f4e:0,0xff3b354a));
                if(!available)option.setTextColor(0xffaaa2b8);
                option.setOnClickListener(v->{
                    if(!available){option.setText(choice+" FPS · "+org.telegram.messenger.TelegyouLang.t("Недоступно"));unavailable(choice);return;}
                    popup.dismiss();
                    if(current==session)rateMenu(false,choice);
                });
                list.addView(option,new LinearLayout.LayoutParams(-1,dp(44)));
            }
            if (!rateButton.isAttachedToWindow()) { ratePopup=null; return; }
            list.measure(View.MeasureSpec.makeMeasureSpec(dp(196),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            popup.showAsDropDown(rateButton,rateButton.getWidth()-dp(196),
                    -rateButton.getHeight()-list.getMeasuredHeight()-dp(6));
        });
    }
