#!/bin/bash
# Telegyou: стиль чата Material 3 Expressive — пузыри 22dp, тональный фон, шапка, поле ввода.
set -e
python3 - <<'PY'
import os
B = "TMessagesProj/src/main/java/org/telegram/"

def patch(path, old, new, what, count=1):
    s = open(path, encoding="utf-8").read()
    if what == 'M3 top chat panel' and 'Theme.compactNightLift(' in s:
        before = '''return ColorUtils.setAlphaComponent(Theme.getColor(isDark ?
                            Theme.key_actionBarDefault : Theme.key_chat_topPanelBackground, r), 255);'''
        after = '''return Theme.compactNightLift(ColorUtils.setAlphaComponent(Theme.getColor(isDark ?
                            Theme.key_actionBarDefault : Theme.key_chat_topPanelBackground, r), 255), r);'''
        old, new = old.replace(before, after), new.replace(before, after)
        old = old.replace('return Theme.multAlpha(colorBg, alpha);', 'return Theme.compactNightLift(Theme.multAlpha(colorBg, alpha), r);')
        new = new.replace('return Theme.multAlpha(colorBg, alpha);', 'return Theme.compactNightLift(Theme.multAlpha(colorBg, alpha), r);')
    if new in s:
        print("chat: уже сделано:", what)
        return
    if old not in s:
        raise SystemExit("Telegyou chat: не найдено место: " + what)
    s = s.replace(old, new, count)
    open(path, "w", encoding="utf-8").write(s)
    print("chat: сделано:", what)

# ---- 1. MessageDrawable: цвета пузырей M3, тени и радиус 22dp ----
p = B + "ui/ActionBar/MessageDrawable.java"

# Resolve bubble and text from the same per-chat provider, including animated themes.
# Theme.getColor already applies global Telegyou colors for the default chat.
patch(B + "ui/Cells/ChatMessageCell.java",
      """    public int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }""",
      """    public int getThemedColor(int key) {
        int color = Theme.getColor(key, resourcesProvider);
        if (key == Theme.key_chat_messageTextIn || key == Theme.key_chat_messageLinkIn ||
                key == Theme.key_chat_messageTextOut || key == Theme.key_chat_messageLinkOut) {
            boolean out = key == Theme.key_chat_messageTextOut || key == Theme.key_chat_messageLinkOut;
            int bubble = Theme.getColor(out ? Theme.key_chat_outBubble : Theme.key_chat_inBubble, resourcesProvider);
            return org.telegram.messenger.TelegyouColors.readable(color, bubble);
        }
        return color;
    }""", "контраст текста и фона в чатах")

patch(p,
      "        int shadowColor = getColor(isOut ? Theme.key_chat_outBubbleShadow : Theme.key_chat_inBubbleShadow);",
      "        int shadowColor = isOut ? org.telegram.messenger.TelegyouExpressive.outBubbleShadow() : org.telegram.messenger.TelegyouExpressive.inBubbleShadow();",
      "getBackgroundDrawable тень пузырька")

# 1c) getShadowDrawable color
patch(p,
      "        int color = getColor(isOut ? Theme.key_chat_outBubbleShadow : Theme.key_chat_inBubbleShadow);",
      "        int color = isOut ? org.telegram.messenger.TelegyouExpressive.outBubbleShadow() : org.telegram.messenger.TelegyouExpressive.inBubbleShadow();",
      "getShadowDrawable тень пузырька")

# 1d) M3 asymmetrical corner geometry (22dp outer, 6dp grouped inner)
s_md = open(p, encoding="utf-8").read()
if "TelegyouExpressive.bubbleRadiusDp()" not in s_md:
    s_md = s_md.replace("dp(Math.min(6, SharedConfig.bubbleRadius))", "dp(Math.min(6, org.telegram.messenger.TelegyouExpressive.bubbleRadiusDp()))")
    s_md = s_md.replace("dp(SharedConfig.bubbleRadius)", "dp(org.telegram.messenger.TelegyouExpressive.bubbleRadiusDp())")
    open(p, "w", encoding="utf-8").write(s_md)
    print("chat: сделано: M3 радиус пузырей 22dp")

# ---- 2. BlurredBackgroundProviderImpl: M3 панель ввода и M3 Top App Bar ----
bp = B + "ui/Components/blur3/drawable/color/impl/BlurredBackgroundProviderImpl.java"
patch(bp, '''    public static BlurredBackgroundProvider bottomPanelChatActivity(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
                .setBackgroundColor((r, isDark) -> {
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_chat_messagePanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_messagePanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(0xFFFFFFFF, 0x28FFFFFF)
                .setStrokeColorBottom(0xFFFFFFFF, 0x14FFFFFF)
                .setShadowColor(0x20000000, 0)
                //.setShadowLayer(dpf2(10 / 3f), 0, dpf2(2 / 3f))
                .setStrokeWidth(dpf2(0.5f), dpf2(0.5f))
                .build();
    }''',
'''    public static BlurredBackgroundProvider bottomPanelChatActivity(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
                .setBackgroundColor((r, isDark) -> {
                    if (org.telegram.messenger.TelegyouExpressive.design()) {
                        return org.telegram.messenger.TelegyouExpressive.inputPanelBg(isDark);
                    }
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_chat_messagePanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_messagePanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(true) : 0x28FFFFFF)
                .setStrokeColorBottom(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.inputPanelStroke(true) : 0x14FFFFFF)
                .setShadowColor(org.telegram.messenger.TelegyouExpressive.design() ? 0 : 0x20000000, 0)
                .setStrokeWidth(dpf2(0.5f), dpf2(0.5f))
                .build();
    }''',
      "M3 input composer panel")

patch(bp, '''                .setBackgroundColor((r, isDark) -> {
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(isDark ?
                            Theme.key_actionBarDefault : Theme.key_chat_topPanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_topPanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(0xFFFFFFFF, 0x20FFFFFF)
                .setStrokeColorBottom(0xFFFFFFFF, 0x14FFFFFF)
                .setShadowColor(0x20000000, 0)''',
'''                .setBackgroundColor((r, isDark) -> {
                    if (org.telegram.messenger.TelegyouExpressive.design()) {
                        return org.telegram.messenger.TelegyouExpressive.topPanelBg(isDark);
                    }
                    if (!checkBlurEnabled(resourcesProvider)) {
                        return ColorUtils.setAlphaComponent(Theme.getColor(isDark ?
                            Theme.key_actionBarDefault : Theme.key_chat_topPanelBackground, r), 255);
                    }

                    final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;
                    final int colorBg = Theme.getColor(Theme.key_chat_topPanelBackground, r);
                    return Theme.multAlpha(colorBg, alpha);
                })
                .setStrokeColorTop(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(true) : 0x20FFFFFF)
                .setStrokeColorBottom(
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(false) : 0xFFFFFFFF,
                        org.telegram.messenger.TelegyouExpressive.design() ? org.telegram.messenger.TelegyouExpressive.topPanelStroke(true) : 0x14FFFFFF)
                .setShadowColor(org.telegram.messenger.TelegyouExpressive.design() ? 0 : 0x20000000, 0)''',
      "M3 top chat panel")

# ---- 3. ChatActivity: фон чата, шапка M3 ----
p2 = B + "ui/ChatActivity.java"
s2 = open(p2, encoding="utf-8").read()

anchor = "        fragmentView = contentView = new ChatActivityFragmentView(context, parentLayout);\n"
if "telegyou:chat-bg" not in s2:
    if s2.count(anchor) != 1:
        print("WARNING chat: место фона чата не найдено")
    else:
        inject = anchor + "        org.telegram.messenger.TelegyouExpressive.styleChatBackground(contentView); // telegyou:chat-bg\n"
        s2 = s2.replace(anchor, inject, 1)
        open(p2, "w", encoding="utf-8").write(s2)
        print("chat: фон чата стилизован")
else:
    print("chat: фон чата уже стилизован")

a4 = "        actionBar.setBackground(null);\n"
if "telegyou:chat-header" not in s2:
    if s2.count(a4) != 1:
        print("WARNING chat: место шапки чата не найдено")
    else:
        inject = a4 + "        org.telegram.messenger.TelegyouExpressive.styleChatHeader(actionBar); // telegyou:chat-header\n"
        s2 = s2.replace(a4, inject, 1)
        open(p2, "w", encoding="utf-8").write(s2)
        print("chat: шапка чата стилизована")
else:
    print("chat: шапка чата уже стилизована")

print("Telegyou chat: Material 3 стиль чата подключён")
PY
echo "chat: готово"
