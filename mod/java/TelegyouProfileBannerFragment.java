package org.telegram.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.TelegyouBannerNet;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouProfileBanner;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.io.InputStream;

/** Personal profile banner controls, separated from the public community banner gallery. */
public final class TelegyouProfileBannerFragment extends BaseFragment {
    private static final int PICK_IMAGE = 7315;
    private static final float ASPECT = 2.35f;
    private ImageView preview;
    private TextView status;
    private boolean destroyed;

    @Override
    public View createView(android.content.Context context) {
        actionBar.setTitle("Баннер профиля");
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        TextView intro = text(context, "Личный баннер профиля", 20, Theme.key_windowBackgroundWhiteBlackText);
        root.addView(intro, lp(0));
        TextView hint = text(context, "Выбери и обрежь изображение. Оно появится в шапке твоего профиля.", 14, Theme.key_windowBackgroundWhiteGrayText);
        root.addView(hint, lp(6));

        preview = new ImageView(context);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(24), Theme.getColor(Theme.key_windowBackgroundWhiteGrayText)));
        LinearLayout.LayoutParams imageParams = lp(16);
        imageParams.height = AndroidUtilities.dp(170);
        root.addView(preview, imageParams);
        Bitmap local = TelegyouProfileBanner.get();
        if (local != null) preview.setImageBitmap(local);

        root.addView(button(context, "Выбрать и обрезать изображение", this::pickImage), lp(14));
        root.addView(button(context, "Опубликовать в профиле", this::publish), lp(8));
        root.addView(button(context, "Снять баннер", this::remove), lp(8));
        root.addView(button(context, "Редактор профиля", () -> TelegyouProfileEditor.open(this)), lp(8));
        status = text(context, TelegyouBannerNet.published(currentAccount) ? "Баннер опубликован." : "Выбранное изображение пока видно только на этом устройстве.", Theme.key_windowBackgroundWhiteGrayText);
        root.addView(status, lp(12));
        fragmentView = scroll;
        return scroll;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = AndroidUtilities.dp(top);
        return p;
    }

    private TextView text(android.content.Context c, String value, int colorKey) {
        return text(c, value, 14, colorKey);
    }

    private TextView text(android.content.Context c, String value, int size, int colorKey) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(Theme.getColor(colorKey));
        return t;
    }

    private TextView button(android.content.Context c, String label, Runnable action) {
        TextView b = text(c, label, 15, Theme.key_featuredStickers_buttonText);
        b.setGravity(Gravity.CENTER);
        b.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(13), AndroidUtilities.dp(16), AndroidUtilities.dp(13));
        b.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(22), Theme.getColor(Theme.key_featuredStickers_addButton)));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_IMAGE);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != PICK_IMAGE || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (status != null) status.setText("Загружаю изображение для кадрирования…");
        new Thread(() -> {
            Bitmap bitmap = null;
            try {
                android.content.Context context = ApplicationLoader.applicationContext;
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, bounds);
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 20000 || bounds.outHeight > 20000)
                    throw new IllegalArgumentException("Неподдерживаемый размер изображения");
                int sample = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2;
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = sample;
                try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                    bitmap = BitmapFactory.decodeStream(in, null, options);
                }
                if (bitmap == null) throw new IllegalArgumentException("Не удалось прочитать изображение");
            } catch (Throwable e) {
                FileLog.e(e);
            }
            Bitmap result = bitmap;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) return;
                if (result == null) {
                    if (status != null) status.setText("Не удалось открыть изображение.");
                } else {
                    openCrop(result);
                }
            });
        }, "telegyou-banner-crop-load").start();
    }

    private void openCrop(Bitmap source) {
        Activity c = getParentActivity();
        if (c == null || c.isFinishing() || c.isDestroyed()) return;
        LinearLayout panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(4));

        ImageView cropPreview = new ImageView(c);
        cropPreview.setScaleType(ImageView.ScaleType.MATRIX);
        cropPreview.setImageBitmap(source);
        cropPreview.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(24), TelegyouExpressive.surfaceContainerHigh()));
        cropPreview.setClipToOutline(true);
        LinearLayout.LayoutParams image = new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(220));
        panel.addView(cropPreview, image);

        TextView hint = text(c, "Проведи по изображению, чтобы выбрать кадр", 13, Theme.key_windowBackgroundWhiteGrayText);
        LinearLayout.LayoutParams hintParams = lp(10);
        panel.addView(hint, hintParams);

        SeekBar zoom = seek(c, panel, "Масштаб");
        zoom.setProgress(0);
        SeekBar horizontal = new SeekBar(c);
        horizontal.setMax(100);
        horizontal.setProgress(50);
        SeekBar vertical = new SeekBar(c);
        vertical.setMax(100);
        vertical.setProgress(50);
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        Runnable update = () -> {
            if (cropPreview.getWidth() == 0 || cropPreview.getHeight() == 0) return;
            android.graphics.Rect crop = cropBounds(source, 1f + zoom.getProgress() / 100f * 1.4f,
                    horizontal.getProgress() / 100f, vertical.getProgress() / 100f);
            float scale = Math.min(cropPreview.getWidth() / (float) crop.width(),
                    cropPreview.getHeight() / (float) crop.height());
            float dx = (cropPreview.getWidth() - crop.width() * scale) / 2f;
            float dy = (cropPreview.getHeight() - crop.height() * scale) / 2f;
            matrix.setScale(scale, scale);
            matrix.postTranslate(dx - crop.left * scale, dy - crop.top * scale);
            cropPreview.setImageMatrix(matrix);
            cropPreview.setClipBounds(new android.graphics.Rect(Math.round(dx), Math.round(dy),
                    Math.round(cropPreview.getWidth() - dx), Math.round(cropPreview.getHeight() - dy)));
        };
        cropPreview.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> update.run());
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) { update.run(); }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        };
        zoom.setOnSeekBarChangeListener(listener);

        final float[] lastTouch = new float[2];
        cropPreview.setOnTouchListener((view, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                lastTouch[0] = event.getX();
                lastTouch[1] = event.getY();
                return true;
            }
            if (event.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                float width = Math.max(1f, view.getWidth());
                float height = Math.max(1f, view.getHeight());
                int dx = Math.round((lastTouch[0] - event.getX()) / width * 100f);
                int dy = Math.round((lastTouch[1] - event.getY()) / height * 100f);
                horizontal.setProgress(Math.max(0, Math.min(100, horizontal.getProgress() + dx)));
                vertical.setProgress(Math.max(0, Math.min(100, vertical.getProgress() + dy)));
                lastTouch[0] = event.getX();
                lastTouch[1] = event.getY();
                update.run();
                return true;
            }
            return event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL;
        });

        TextView reset = text(c, "Сбросить кадрирование", 14, Theme.key_featuredStickers_buttonText);
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        reset.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(20), TelegyouExpressive.secondaryContainer()));
        LinearLayout.LayoutParams resetParams = lp(8);
        panel.addView(reset, resetParams);
        reset.setOnClickListener(v -> {
            zoom.setProgress(0);
            horizontal.setProgress(50);
            vertical.setProgress(50);
            update.run();
        });

        update.run();
        showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(c)
                .setTitle("Кадрирование баннера")
                .setMessage("Перетащи изображение, чтобы выбрать область. Ползунок меняет масштаб.")
                .setView(panel)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Готово", (d, w) -> {
                    android.graphics.Rect crop = cropBounds(source, 1f + zoom.getProgress() / 100f * 1.4f,
                            horizontal.getProgress() / 100f, vertical.getProgress() / 100f);
                    Bitmap saved = Bitmap.createBitmap(source, crop.left, crop.top, crop.width(), crop.height());
                    boolean ok = saved != null && TelegyouProfileBanner.save(saved);
                    if (ok) {
                        if (preview != null) preview.setImageBitmap(TelegyouProfileBanner.get());
                        if (status != null) status.setText("Кадр сохранён. Нажми «Опубликовать в профиле», чтобы показать его другим.");
                    } else if (status != null) {
                        status.setText("Не удалось сохранить изображение.");
                    }
                }).create());
    }

    private SeekBar seek(android.content.Context c, LinearLayout panel, String label) {
        TextView title = text(c, label, 12, Theme.key_windowBackgroundWhiteGrayText);
        title.setPadding(0, AndroidUtilities.dp(7), 0, 0);
        panel.addView(title, lp(0));
        SeekBar bar = new SeekBar(c);
        bar.setMax(100);
        panel.addView(bar, lp(0));
        return bar;
    }

    private android.graphics.Rect cropBounds(Bitmap source, float zoom, float hx, float vy) {
        float baseWidth = Math.min(source.getWidth(), source.getHeight() * ASPECT);
        float baseHeight = baseWidth / ASPECT;
        float width = Math.max(1f, baseWidth / zoom);
        float height = Math.max(1f, baseHeight / zoom);
        width = Math.min(width, source.getWidth());
        height = Math.min(height, source.getHeight());
        int x = Math.max(0, Math.min(source.getWidth() - (int) width, Math.round((source.getWidth() - width) * hx)));
        int y = Math.max(0, Math.min(source.getHeight() - (int) height, Math.round((source.getHeight() - height) * vy)));
        return new android.graphics.Rect(x, y, x + (int) width, y + (int) height);
    }

    private void publish() {
        if (TelegyouProfileBanner.get() == null) {
            if (status != null) status.setText("Сначала выбери изображение.");
            return;
        }
        if (status != null) status.setText("Публикую баннер…");
        TelegyouBannerNet.publish(currentAccount, error -> {
            if (status != null && !destroyed) status.setText(error == null ? "Баннер опубликован в твоём профиле." : "Не удалось опубликовать: " + error);
        });
    }

    private void remove() {
        if (status != null) status.setText("Снимаю баннер…");
        TelegyouBannerNet.unpublish(currentAccount, error -> {
            if (destroyed || status == null) return;
            if (error == null) {
                TelegyouProfileBanner.remove();
                preview.setImageDrawable(null);
                status.setText("Баннер снят.");
            } else {
                status.setText("Не удалось снять баннер: " + error);
            }
        });
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
    }
}
