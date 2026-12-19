package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Stars.StarsController;

import java.util.ArrayList;

/** Choose a locally rendered gift-style profile decoration. */
public class TelegyouVisualGiftsFragment extends TelegyouPage {
    private LinearLayout rows;

    @Override
    protected String pageTitle() {
        return "Визуальные подарки";
    }

    @Override
    protected void build(Context context, LinearLayout list) {
        TextView note = TelegyouUi.note(context,
                "Пока украшение хранится только на этом устройстве и видно только тебе. Оно не отправляет Telegram-подарки, Premium не нужен; синхронизации между пользователями мода пока нет.");
        TelegyouKit.add(list, note, 8);
        TextView remove = row(context, "Убрать украшение профиля");
        remove.setOnClickListener(v -> {
            TelegyouVisualGifts.clear();
            rebuild();
        });
        TelegyouKit.add(list, remove, 8);
        rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        TelegyouKit.add(list, rows, 4);
        populate(context);
        StarsController.getInstance(UserConfig.selectedAccount).loadStarGifts();
        TextView refresh = row(context, "Обновить список подарков");
        refresh.setOnClickListener(v -> {
            StarsController.getInstance(UserConfig.selectedAccount).loadStarGifts();
            populate(context);
        });
        TelegyouKit.add(list, refresh, 8);
    }

    private TextView row(Context c, String text) {
        TextView view = new TextView(c);
        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(15);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        view.setBackground(TelegyouUi.card(c).getBackground());
        return view;
    }

    private void populate(Context c) {
        if (rows == null) return;
        rows.removeAllViews();
        ArrayList<TL_stars.StarGift> gifts = StarsController.getInstance(UserConfig.selectedAccount).sortedGifts;
        int count = Math.min(gifts.size(), 100);
        for (int i = 0; i < count; i++) {
            final TL_stars.StarGift gift = gifts.get(i);
            final String title = gift.title == null || gift.title.length() == 0 ? "Подарок " + gift.id : gift.title;
            TextView item = row(c, title + (gift.slug != null ? "  · NFT" : ""));
            item.setOnClickListener(v -> configure(c, title));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = AndroidUtilities.dp(6);
            rows.addView(item, lp);
        }
        long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        StarsController.GiftsList ownedGifts = StarsController.getInstance(UserConfig.selectedAccount).getProfileGiftsList(selfId);
        for (TL_stars.SavedStarGift saved : ownedGifts.gifts) {
            if (saved != null && saved.gift instanceof TL_stars.TL_starGiftUnique) {
                final TL_stars.TL_starGiftUnique nft = (TL_stars.TL_starGiftUnique) saved.gift;
                final String title = (nft.title == null || nft.title.length() == 0 ? "NFT" : nft.title) + " · NFT " + nft.slug;
                TextView item = row(c, title);
                item.setOnClickListener(v -> configure(c, title));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = AndroidUtilities.dp(6);
                rows.addView(item, lp);
            }
        }
        if (count == 0 && ownedGifts.gifts.isEmpty()) {
            TextView empty = row(c, "Каталог загружается. Нажми «Обновить список подарков» через несколько секунд.");
            rows.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private void configure(Context c, String title) {
        EditText description = new EditText(c);
        description.setSingleLine(true);
        description.setTextSize(16);
        description.setHint("Описание возле подарка");
        description.setText(TelegyouVisualGifts.title().equals(title) ? TelegyouVisualGifts.description() : "");
        AlertDialog.Builder builder = new AlertDialog.Builder(c);
        builder.setTitle(title);
        builder.setMessage("Укажи подпись, которая будет показана рядом с украшением в твоём профиле.");
        builder.setView(description);
        builder.setNegativeButton(TelegyouLang.t("Отмена"), null);
        builder.setPositiveButton(TelegyouLang.t("Далее"), (dialog, which) -> choosePlacement(c, title, description.getText().toString()));
        builder.show();
    }

    private void choosePlacement(Context c, String title, String description) {
        final String[] options = {"Возле ника", "Вокруг аватарки"};
        AlertDialog.Builder builder = new AlertDialog.Builder(c);
        builder.setTitle("Где показать подарок?");
        builder.setItems(options, (dialog, which) -> {
            TelegyouVisualGifts.save(title, description, which == 0 ? "name" : "avatar");
            rebuild();
        });
        builder.setNegativeButton(TelegyouLang.t("Отмена"), null);
        builder.show();
    }
}
