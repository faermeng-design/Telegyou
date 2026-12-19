package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.TelegyouBannerNet;
import org.telegram.messenger.TelegyouBannerVideo;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.TelegyouProfileBanner;
import org.telegram.messenger.Utilities;

import java.io.File;

/** Telegyou: баннер профиля. */
public class TelegyouBannerFragment extends TelegyouPage {

    private static final int PICK = 7741;
    private static final int PICK_VIDEO = 7742;
    private boolean busy;

    @Override
    protected String pageTitle() {
        return "Баннер профиля";
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        FrameLayout stage = new FrameLayout(c);
        stage.setBackground(TelegyouUi.accentGrad(26));
        stage.setClipToOutline(true);
        Bitmap b = TelegyouProfileBanner.get();
        if (b != null) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(b);
            iv.setColorFilter(0x56000000, android.graphics.PorterDuff.Mode.SRC_ATOP);
            stage.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        boolean video = TelegyouProfileBanner.hasVideo();
        TextView label = TelegyouUi.text(c, b == null ? "Здесь будет твой баннер" : video ? "▶ Видео-баннер — так выглядит обложка" : "Так баннер выглядит в профиле", 16, Color.WHITE, true);
        label.setGravity(Gravity.CENTER);
        label.setShadowLayer(TelegyouUi.dp(4), 0, TelegyouUi.dp(1), 0x99000000);
        stage.addView(label, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TelegyouUi.dp(210));
        sp.leftMargin = TelegyouUi.dp(16);
        sp.rightMargin = TelegyouUi.dp(16);
        list.addView(stage, sp);

        TelegyouKit.add(list, TelegyouKit.button(c, busy ? "Подожди…" : b == null ? "Выбрать фото" : "Выбрать другое фото", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                TelegyouKit.confirm(TelegyouBannerFragment.this, "Баннер профиля",
                        "Фото загрузится на сервер Telegyou и будет видно всем, кто пользуется этим модом. Бот сервера получит твоё имя, юзернейм и ID.",
                        "Выбрать фото", new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                            i.setType("image/*");
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            startActivityForResult(i, PICK);
                        } catch (Throwable t) {
                            FileLog.e(t);
                        }
                    }
                });
            }
        }), 16);
        TelegyouKit.add(list, TelegyouKit.button(c, busy ? "Подожди…" : video ? "Выбрать другое видео" : "Выбрать видео", false, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                TelegyouKit.confirm(TelegyouBannerFragment.this, "Видео-баннер",
                        "Видео загрузится на сервер Telegyou и будет видно всем, кто пользуется этим модом (до " + (TelegyouBannerVideo.MAX_DURATION_MS / 1000) + " секунд). Бот сервера получит твоё имя, юзернейм и ID.",
                        "Выбрать видео", new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                            i.setType("video/*");
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            startActivityForResult(i, PICK_VIDEO);
                        } catch (Throwable t) {
                            FileLog.e(t);
                        }
                    }
                });
            }
        }), 10);
        if (b != null) {
            TelegyouKit.add(list, TelegyouKit.button(c, "Убрать баннер", true, new TelegyouUi.OnClick() {
                @Override
                public void run() {
                    if (TelegyouBannerNet.published(currentAccount)) {
                        sync(false, true);
                    } else {
                        TelegyouProfileBanner.remove();
                        rebuild();
                    }
                }
            }), 10);
        }
        if (b != null && !busy && !TelegyouBannerNet.published(currentAccount)) {
            // сервер не принял — баннер остался локальным, даём повторить отправку
            TelegyouKit.add(list, TelegyouKit.button(c, "Отправить на сервер ещё раз", false, new TelegyouUi.OnClick() {
                @Override
                public void run() {
                    sync(true, false);
                }
            }),10);
        }
        TelegyouKit.add(list, TelegyouUi.note(c, b == null
                ? "Твой баннер будет виден всем, кто пользуется Telegyou. В обычном Telegram его не видно."
                : busy
                        ? "Загружаю баннер на сервер Telegyou…"
                        : TelegyouBannerNet.published(currentAccount)
                                ? "Твой баннер виден всем, кто пользуется Telegyou. В обычном Telegram его не видно."
                                : "Баннер установлен локально — виден только тебе. Сервер его не принял, но картинка сохранена."),14);
    }

    private void sync(final boolean publish, final boolean removeLocal) {
        if (busy) {
            return;
        }
        busy = true;
        rebuild();
        Utilities.Callback<String> done = error -> {
            busy = false;
            if (error == null && removeLocal) {
                TelegyouProfileBanner.remove();
            }
            if (getParentActivity() != null) {
                Toast.makeText(getParentActivity(), TelegyouLang.t(error != null ? error : publish ? "Готово, баннер виден всем" : "Баннер убран с сервера"), Toast.LENGTH_LONG).show();
                rebuild();
            }
        };
        if (publish) {
            TelegyouBannerNet.publish(currentAccount, done);
        } else {
            TelegyouBannerNet.unpublish(currentAccount, done);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == PICK) {
            final android.net.Uri uri = data.getData();
            Utilities.globalQueue.postRunnable(() -> {
                boolean ok = false;
                try {
                    ok = TelegyouProfileBanner.save(ImageLoader.loadBitmap(null, uri, 1440, 1440, true));
                } catch (Throwable t) {
                    FileLog.e(t);
                }
                final boolean done = ok;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!done && getParentActivity() != null) {
                        Toast.makeText(getParentActivity(), TelegyouLang.t("Не получилось открыть это фото"), Toast.LENGTH_SHORT).show();
                        rebuild();
                        return;
                    }
                    if (done) {
                        // telegyou: баннер всегда публичный — публикуем сразу после выбора фото
                        sync(true, false);
                    } else {
                        rebuild();
                    }
                });
            });
        } else if (requestCode == PICK_VIDEO) {
            final android.net.Uri uri = data.getData();
            Utilities.globalQueue.postRunnable(() -> {
                String error = null;
                File tmp = new File(ApplicationLoader.applicationContext.getCacheDir(), "telegyou_banner_pick.mp4");
                try {
                    try (java.io.InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                        if (in == null || !AndroidUtilities.copyFile(in, tmp)) {
                            error = "Не получилось открыть это видео";
                        }
                    }
                    if (error == null) {
                        error = TelegyouBannerVideo.validate(tmp);
                    }
                    if (error == null && !TelegyouProfileBanner.saveVideo(tmp)) {
                        error = "Не получилось открыть это видео";
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                    error = "Не получилось открыть это видео";
                } finally {
                    tmp.delete();
                }
                final String err = error;
                AndroidUtilities.runOnUIThread(() -> {
                    if (err != null) {
                        if (getParentActivity() != null) {
                            Toast.makeText(getParentActivity(), TelegyouLang.t(err), Toast.LENGTH_LONG).show();
                        }
                        rebuild();
                        return;
                    }
                    // telegyou: баннер всегда публичный — публикуем сразу после выбора видео
                    sync(true, false);
                });
            });
        }
    }
}
