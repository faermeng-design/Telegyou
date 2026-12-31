package org.telegram.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import android.view.View;
import org.json.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.AlertDialog;

public final class TelegyouUpdateAdmin extends BaseFragment {
    private LinearLayout box;
    private boolean busy, closed;
    private final String account = TelegyouAccountSession.currentAccountId();

    @Override public View createView(Context c) {
        actionBar.setTitle("Управление обновлениями");
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = AndroidUtilities.dp(16);
        box.setPadding(p,p,p,p*3);
        scroll.addView(box);
        fragmentView = scroll;
        request("list",new JSONObject());
        return scroll;
    }

    private TextView label(String value, Runnable click) {
        TextView v = new TextView(box.getContext());
        v.setText(value);
        v.setTextSize(15);
        int p = AndroidUtilities.dp(14);
        v.setPadding(p,p,p,p);
        v.setTextColor(Theme.getColor(click==null ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_featuredStickers_buttonText));
        if (click != null) {
            v.setGravity(Gravity.CENTER);
            v.setBackground(Theme.createRoundRectDrawable(p*2,Theme.getColor(Theme.key_featuredStickers_addButton)));
            v.setOnClickListener(view -> click.run());
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin = p/2;
        box.addView(v,lp);
        return v;
    }

    private void announcement() {
        if (closed || getParentActivity()==null || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        EditText draft = new EditText(getParentActivity());
        draft.setText("Обновление Telegyou 5.0.1\n");
        draft.setMinLines(3);
        draft.setSelection(draft.length());
        new AlertDialog.Builder(getParentActivity()).setTitle("Сообщение для канала").setView(draft)
            .setPositiveButton("Открыть черновик", (dialog, which) -> {
                String text=draft.getText().toString().trim();
                if(!text.isEmpty() && getParentActivity()!=null && account.equals(TelegyouAccountSession.currentAccountId()))
                    org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),
                        "https://t.me/telegyoumod?text="+android.net.Uri.encode(text));
            }).setNegativeButton("Отмена",null).show();
    }

    private void request(String action, JSONObject fields) {
        if (busy || closed || !account.equals(TelegyouAccountSession.currentAccountId())) return;
        busy = true;
        box.removeAllViews();
        label("Загрузка…",null);
        Context app = box.getContext().getApplicationContext();
        new Thread(() -> {
            JSONObject answer = null;
            try {
                String token = TelegyouTestQuest.accessToken(app, account);
                fields.put("action",action);
                answer = new JSONObject(TelegyouBannerFragment.read(TelegyouBannerFragment.request(
                    "/functions/v1/telegyou-updates","POST",token,"application/json",fields.toString().getBytes("UTF-8"))));
            } catch (Exception ignored) {}
            final JSONObject data = answer;
            AndroidUtilities.runOnUIThread(() -> {
                busy = false;
                if (closed || getParentActivity()==null || !account.equals(TelegyouAccountSession.currentAccountId())) return;
                box.removeAllViews();
                label("Подготовить сообщение об обновлении", this::announcement);
                if (data == null) {
                    label("Не удалось подтвердить запрос. Проверь права владельца и обнови список перед повтором.",null);
                    label("Обновить",()->request("list",new JSONObject()));
                } else if (!"list".equals(action)) {
                    request("list",new JSONObject());
                } else render(data);
            });
        },"TelegyouReleaseAdmin").start();
    }

    private void confirm(JSONObject state,String action,String preview,JSONObject body) {
        try { body.put("revision",state.getInt("revision")); } catch (JSONException e) { return; }
        String title = "publish".equals(action) ? "Опубликовать обе версии?" :
            "pause".equals(action) ? "Приостановить обновление?" : "Возобновить обновление?";
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(title);
        b.setMessage(preview);
        b.setNegativeButton("Отмена",null);
        b.setPositiveButton("Подтвердить",(d,i)->request(action,body));
        showDialog(b.create());
    }

    private void render(JSONObject data) {
        JSONObject live=data.optJSONObject("published"), pending=data.optJSONObject("pending"), stats=data.optJSONObject("stats");
        boolean active=data.optBoolean("active");
        if(live!=null) {
            label("Telegyou "+live.optString("version")+" · №"+live.optInt("build")+(active?" · доступно":" · на паузе")+"\n"+live.optString("notes"),null);
            if(stats!=null) label("Скачивания по данным GitHub\nОбычная — "+stats.optInt("standard.apk")+"\nС плагинами — "+stats.optInt("plugins.apk"),null);
        }
        if(pending!=null) label("В очереди GitHub Actions · №"+pending.optInt("build")+"\n"+pending.optString("notes"),null);
        if(active || pending!=null) label("Приостановить распространение",()->confirm(data,"pause",
            "Заявка будет отменена, предложение обновиться исчезнет после проверки. Ссылки GitHub останутся доступны.",new JSONObject()));
        else if(live!=null) label("Возобновить",()->confirm(data,"resume",live.optString("notes"),new JSONObject()));
        label("Обновить статус",()->request("list",new JSONObject()));
        if(pending!=null) return;
        JSONArray runs=data.optJSONArray("items");
        if(runs==null || runs.length()==0){label("Нет новых успешных сборок.",null);return;}
        label("Выбери проверенную сборку",null);
        Spinner spinner=new Spinner(box.getContext());
        ArrayAdapter<String> options=new ArrayAdapter<>(box.getContext(),android.R.layout.simple_spinner_dropdown_item);
        for(int i=0;i<runs.length();i++){
            JSONObject r=runs.optJSONObject(i);
            options.add("№"+r.optInt("build")+" · "+r.optString("date")+" · "+r.optString("sha"));
        }
        spinner.setAdapter(options);
        box.addView(spinner);
        EditText notes=new EditText(box.getContext());
        notes.setHint("Что нового");
        notes.setMinLines(4);
        notes.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(3000)});
        notes.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        box.addView(notes);
        CheckBox required=new CheckBox(box.getContext());
        required.setText("Обязательное обновление");
        required.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        box.addView(required);
        label("Предпросмотр и публикация",()->{
            String text=notes.getText().toString().trim();
            if(text.isEmpty()){notes.setError("Заполни список изменений");return;}
            JSONObject run=runs.optJSONObject(spinner.getSelectedItemPosition());
            if(run==null)return;
            try {
                JSONObject body=new JSONObject().put("run",run.getLong("run")).put("notes",text).put("mandatory",required.isChecked());
                confirm(data,"publish",TelegyouUpdater.preview(run.optInt("build"),text,required.isChecked())+
                    "\n\nОбычная и с плагинами · "+run.optString("sha")+"\nПосле подтверждения выпуск попадёт в очередь GitHub Actions.",body);
            }catch(JSONException ignored){}
        });
    }
    @Override public void onFragmentDestroy(){closed=true;super.onFragmentDestroy();}
}
