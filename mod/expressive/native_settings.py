"""Apply after the upstream settings routes and expressive row hooks."""
from pathlib import Path
import re

base = Path("TMessagesProj/src/main")
ui = base / "java/org/telegram/ui"
enabled = 'org.telegram.messenger.TelegyouExpressive.design()'

def once(source, before, after):
    if source.count(before) != 1:
        raise ValueError(before)
    return source.replace(before, after)

def settings(s):
    if 'telegyouQuickGrid' in s:
        return s
    # The tab host supplies its own backdrop. When opened from ProfileActivity
    # this fragment owns the entire surface, including gaps between cards.
    anchor = """            protected void dispatchDraw(Canvas canvas) {
                // the place of the avatar"""
    s = once(s, anchor, """            protected void dispatchDraw(Canvas canvas) {
                if (!hasMainTabs) {
                    canvas.drawColor(getThemedColor(Theme.key_windowBackgroundGray) | 0xff000000);
                }
                // the place of the avatar""")
    # Keep original items and click handlers for standard mode, search and long presses.
    choices = []
    for ident in (7777, 1, 2, 3, 5):
        pat = r'^        items.add\((SettingCell.Factory.of\(' + str(ident) + r',.*)\);$'
        match, = re.finditer(pat, s, re.M)
        choices.append(match[1])
        s = once(s, match[0], '        if (!'+enabled+') '+match[0].strip())
    anchor = '        items.add(UItem.asCustomShadow(topView, 200 - 12));'
    s = once(s, anchor, anchor+'''
        if (DESIGN) {
            if (telegyouQuickGrid == null) {
                telegyouQuickGrid = makeQuickGrid(new UItem[]{
                    CHOICES
                });
            }
            items.add(UItem.asCustomShadow(telegyouQuickGrid, LayoutHelper.WRAP_CONTENT));
        }'''.replace('DESIGN',enabled).replace('CHOICES',',\n                    '.join(choices)))
    s = once(s, '        listView.setSectionsDrawBackground(true);',
        '        listView.setSectionsDrawBackground(!'+enabled+');')
    anchor = '        listView = new UniversalRecyclerView(this, this::fillItems, this::onClick, this::onLongClick);'
    s = once(s,anchor,'        telegyouQuickGrid = null;\n'+anchor)
    anchor = '        searchItem.updateColor();'
    s = once(s,anchor,anchor+"""
        if (telegyouQuickGrid != null && DESIGN) {
            for (int i = 0; i < tileColors.size(); i++) tileColors.get(i).run();
            if (avatarContainer.getBackground() instanceof android.graphics.drawable.GradientDrawable) {
                android.graphics.drawable.GradientDrawable ring = (android.graphics.drawable.GradientDrawable) avatarContainer.getBackground();
                ring.setColor(getThemedColor(Theme.key_chat_outBubble));
                ring.setStroke(dp(2), getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
            }
        }""".replace("DESIGN",enabled))
    anchor = '    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {'
    s = once(s, anchor, '''
    private LinearLayout telegyouQuickGrid;
    private final java.util.ArrayList<Runnable> tileColors = new java.util.ArrayList<>();

    private LinearLayout makeQuickGrid(UItem[] actions) {
        Context ctx = getContext();
        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(4), dp(4), dp(4), dp(6));
        tileColors.clear();
        LinearLayout row = null;
        for (int i = 0; i < actions.length; i++) {
            final UItem action = actions[i];
            boolean hero = i == 0;
            if (hero || i % 2 == 1) {
                row = new LinearLayout(ctx);
                row.setBaselineAligned(false);
                grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(hero ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            tile.setGravity(hero ? Gravity.CENTER_VERTICAL : Gravity.START);
            tile.setPadding(dp(14), dp(14), dp(14), dp(14));
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setCornerRadius(dp(hero ? 28 : 24));
            tile.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(getThemedColor(Theme.key_listSelector)), shape, null));
            LinearLayout.LayoutParams pos = new LinearLayout.LayoutParams(0, -1, 1f);
            pos.setMargins(dp(3),dp(3),dp(3),dp(3));
            row.addView(tile, pos);
            ImageView icon = new ImageView(ctx);
            icon.setImageResource(action.iconResId);
            icon.setPadding(dp(9),dp(9),dp(9),dp(9));
            tile.addView(icon, new LinearLayout.LayoutParams(dp(hero ? 48 : 40), dp(hero ? 48 : 40)));
            LinearLayout labels = new LinearLayout(ctx);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setPaddingRelative(hero ? dp(12) : 0, hero ? 0 : dp(10), 0, 0);
            tile.addView(labels, hero ? new LinearLayout.LayoutParams(0,-2,1f) : new LinearLayout.LayoutParams(-1,-2));
            TextView name = new TextView(ctx);
            name.setText(action.text);
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, hero ? 20 : 15);
            labels.addView(name);
            TextView hint = new TextView(ctx);
            hint.setText(action.subtext);
            hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            hint.setMaxLines(3);
            hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(hint);
            final boolean round = i % 2 == 0;
            Runnable recolor = () -> {
                int surface = getThemedColor(Theme.key_windowBackgroundWhite);
                int accent = getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
                int tint = getThemedColor(Theme.key_chat_outBubble);
                int ink = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
                int fill = androidx.core.graphics.ColorUtils.blendARGB(surface, tint, hero ? .58f : .14f);
                icon.setBackground(Theme.createRoundRectDrawable(dp(round ? 24 : 14),
                hero ? accent : androidx.core.graphics.ColorUtils.blendARGB(fill, accent, .19f)));
                hint.setTextColor(androidx.core.graphics.ColorUtils.blendARGB(ink, fill, .26f));
                shape.setColor(fill);
                icon.setColorFilter(hero ? surface : ink);
                name.setTextColor(ink);
            };
            tileColors.add(recolor);
            recolor.run();
            tile.setFocusable(true);
            tile.setOnClickListener(v -> onClick(action, v, 1, v.getWidth()/2f, v.getHeight()/2f));
            tile.setOnLongClickListener(v -> onLongClick(action, v, 1, v.getWidth()/2f, v.getHeight()/2f));
        }
        return grid;
    }

'''+anchor)
    anchor = '        avatarContainer.addView(avatarView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));'
    s = once(s,anchor,'''        if (DESIGN) {
            android.graphics.drawable.GradientDrawable halo = new android.graphics.drawable.GradientDrawable();
            halo.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            halo.setColor(getThemedColor(Theme.key_chat_outBubble));
            halo.setStroke(dp(2), getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
            avatarContainer.setBackground(halo);
            avatarContainer.addView(avatarView, LayoutHelper.createFrame(82,82,Gravity.CENTER));
        } else {
    ORIGINAL
        }'''.replace('DESIGN',enabled).replace('ORIGINAL',anchor))
    s = once(s, '        ((SettingCell) view).set(', '        ((SettingCell) view).joined = divider;\n                ((SettingCell) view).set(')
    anchor = '        private boolean twoLines;'
    s = once(s,anchor,'''        private boolean joined;
        private final android.graphics.drawable.GradientDrawable sectionShape = new android.graphics.drawable.GradientDrawable();
        private int sectionColor;
        private int sectionCorners = -1;

        private void drawSection(android.graphics.Canvas canvas) {
            if (!DESIGN || mini) return;
            int color = androidx.core.graphics.ColorUtils.blendARGB(
                    Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider),
                    Theme.getColor(Theme.key_chat_outBubble, resourcesProvider), isPressed() ? .46f : .14f);
            if (sectionColor != color) sectionShape.setColor(sectionColor = color);
            int corners = joined ? 1 : 0;
            if (getParent() instanceof androidx.recyclerview.widget.RecyclerView) {
                androidx.recyclerview.widget.RecyclerView list = (androidx.recyclerview.widget.RecyclerView)getParent();
                int index = list.getChildAdapterPosition(this);
                android.view.View prior = index <= 0 ? null : list.getLayoutManager().findViewByPosition(index-1);
                if (prior instanceof SettingCell) corners |= 2;
            }
            if (sectionCorners != corners) {
                sectionCorners = corners;
                float a = dp((corners & 2) == 0 ? 24 : 9), b = dp(joined ? 9 : 24);
                sectionShape.setCornerRadii(new float[]{a,a,a,a,b,b,b,b});
            }
            sectionShape.setBounds(dp(6),dp(2),getWidth()-dp(6),getHeight()-dp(2));
            sectionShape.draw(canvas);
        }

'''.replace('DESIGN',enabled)+anchor)
    s = once(s,'org.telegram.messenger.TelegyouExpressive.drawSettingRow(canvas, this);','drawSection(canvas);')
    s = once(s, '            iconBackground.setColor(iconColorTop, iconColorBottom);', """            if (DESIGN && !mini && hasBackground) {
                int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider);
                iconColorTop = androidx.core.graphics.ColorUtils.blendARGB(iconColorTop, accent, .45f);
                iconColorBottom = androidx.core.graphics.ColorUtils.blendARGB(iconColorBottom, accent, .55f);
            }
            iconBackground.setColor(iconColorTop, iconColorBottom);""".replace('DESIGN',enabled))
    return once(s,'dp(mini ? 44 : twoLines ? 60 : 50)', 'dp(mini ? 44 : '+enabled+' ? (twoLines ? 70 : 58) : twoLines ? 60 : 50)')

def panel(s):
    if 'telegyouFloating()' in s:
        return s
    # Telegram normally paints one glass sheet behind the entire stack. Cut out
    # only the animated bounds of our player, keeping pinned messages etc. intact.
    s = once(s, """        if (backgroundDrawable != null) {
            backgroundDrawable.draw(canvas);
        }""", """        boolean floating = callFragmentContextView != null && callFragmentContextView.telegyouFloating();
        if (backgroundDrawable != null) {
            int save = canvas.save();
            if (floating) {
                for (int i = 0; i < getEntriesCount(); i++) {
                    final ListAnimator.Entry<AnimatedLinearLayout.Holder> e = getEntry(i);
                    View child = e.item.view;
                    if (e.getVisibility() > 0 && (child == callFragmentContextView || child == callFragmentContextView.getParent())) {
                        float top = getPaddingTop() + e.getRectF().top;
                        canvas.clipRect(0f, top, (float)getWidth(), top + e.getRectF().height(), android.graphics.Region.Op.DIFFERENCE);
                        break;
                    }
                }
            }
            backgroundDrawable.draw(canvas);
            canvas.restoreToCount(save);
        }""")
    s = once(s, '        if (callFragmentContextView != null) {\n            final int style',
             '        if (!floating && callFragmentContextView != null) {\n            final int style')
    return once(s, '            final int wasAlpha = Theme.dividerPaint.getAlpha();',
                '''            if (floating && (view == callFragmentContextView || view == callFragmentContextView.getParent())) continue;
            final int wasAlpha = Theme.dividerPaint.getAlpha();''')


def bars(s):
    if 'telegyouFloating' in s:
        return s
    anchor = '    public int getStyleHeight() {'
    s = once(s,anchor,'''    private final android.graphics.Path barClip = new android.graphics.Path();
    private final android.graphics.Paint barPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private int clipWidth, clipHeight;

    boolean telegyouFloating() {
        return DESIGN && (currentStyle == STYLE_AUDIO_PLAYER || isCallStyle() || currentStyle == STYLE_INACTIVE_GROUP_CALL);
    }

    private int barAccent() {
        int accent = getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        int bubble = Theme.getColor(Theme.key_chat_outBubble, fragment != null && fragment.getResourceProvider() != null ? fragment.getResourceProvider() : resourcesProvider);
        return androidx.core.graphics.ColorUtils.blendARGB(accent, bubble, .33f);
    }

    private void beginFloatingBar(Canvas canvas) {
        int w = getMeasuredWidth(), h = getMeasuredHeight();
        if (clipWidth != w || clipHeight != h) {
            clipWidth = w;
            clipHeight = h;
            barClip.rewind();
            barClip.addRoundRect(dp(8), dp(3), w - dp(8), h - dp(3), dp(24), dp(24), android.graphics.Path.Direction.CW);
        }
        canvas.clipPath(barClip);
        int surface = getThemedColor(Theme.key_windowBackgroundWhite);
        int tint = currentStyle == STYLE_AUDIO_PLAYER ? barAccent() : androidx.core.graphics.ColorUtils.blendARGB(0xff79bb98, barAccent(), .35f);
        barPaint.setColor(androidx.core.graphics.ColorUtils.blendARGB(surface, tint, .18f));
        canvas.drawPaint(barPaint);
    }

    private final android.text.TextPaint mediaInk = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.RectF albumRect = new android.graphics.RectF();
    private final android.graphics.Path albumMask = new android.graphics.Path();
    private MessageObject labelMessage;
    private int labelWidth, labelSecond = -1, labelDuration;
    private String mediaName, mediaArtist, mediaClock;
    private float shownSpeed;
    private String speedText;
    private float playRoundness;
    private long playFrame;

    private static String barTime(int seconds) {
        return (seconds / 60) + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private int mediaEnd() {
        View end = playbackSpeedButton != null && playbackSpeedButton.getVisibility() == VISIBLE &&
                playbackSpeedButton.getAlpha() > 0f ? playbackSpeedButton : closeButton;
        int edge = end.getLeft() - dp(6);
        if (silentButton != null && silentButton.getVisibility() == VISIBLE && silentButton.getAlpha() > 0f)
            edge = Math.min(edge, silentButton.getLeft() - dp(6));
        return edge;
    }

    private void drawMediaLabels(Canvas c, MessageObject m) {
        boolean voice = m.isVoice() || m.isRoundVideo();
        float left = playButton.getRight() + dp(9);
        float right = mediaEnd();
        int ink = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        if (!voice && right - left >= dp(144)) {
            org.telegram.messenger.audioinfo.AudioInfo info = MediaController.getInstance().getAudioInfo();
            android.graphics.Bitmap cover = info == null ? null : info.getSmallCover();
            if (cover != null && !cover.isRecycled()) {
                albumRect.set(left, dp(11), left+dp(38), dp(49));
                albumMask.rewind();
                albumMask.addRoundRect(albumRect, dp(11), dp(11), android.graphics.Path.Direction.CW);
                int save = c.save();
                c.clipPath(albumMask);
                barPaint.setAlpha(255);
                barPaint.setFilterBitmap(true);
                c.drawBitmap(cover,null,albumRect,barPaint);
                c.restoreToCount(save);
                left += dp(46);
            }
        }
        int width = (int)(right-left);
        if (width <= 0) return;
        int duration = (int)m.getDuration();
        int second = Math.max(0,m.audioProgressSec);
        boolean changed = labelMessage != m || labelWidth != width || labelDuration != duration;
        if (changed || labelSecond != second) {
            labelSecond = second;
            mediaClock = barTime(second) + " / " + barTime(duration);
        }
        boolean clock = voice && width >= dp(145) && duration < 3600;
        if (changed) {
            labelMessage = m;
            labelWidth = width;
            labelDuration = duration;
            mediaInk.setTypeface(AndroidUtilities.bold());
            mediaInk.setTextSize(dp(14));
            mediaName = android.text.TextUtils.ellipsize(voice ? m.getMusicAuthor() : m.getMusicTitle(), mediaInk,
                    Math.max(1,width-(clock ? dp(86) : 0)), android.text.TextUtils.TruncateAt.END).toString();
            mediaInk.setTypeface(null);
            mediaInk.setTextSize(dp(12));
            mediaArtist = android.text.TextUtils.ellipsize(m.getMusicAuthor(),mediaInk,width,android.text.TextUtils.TruncateAt.END).toString();
        }
        mediaInk.setColor(ink);
        mediaInk.setTypeface(AndroidUtilities.bold());
        mediaInk.setTextSize(dp(14));
        c.drawText(mediaName,left,dp(26),mediaInk);
        mediaInk.setTypeface(null);
        mediaInk.setAlpha(185);
        if (clock) {
            mediaInk.setTextSize(dp(10));
            c.drawText(mediaClock,right-mediaInk.measureText(mediaClock),dp(25),mediaInk);
        } else if (!voice) {
            mediaInk.setTextSize(dp(12));
            c.drawText(mediaArtist,left,dp(43),mediaInk);
        }
    }

    @Override
    protected boolean drawChild(Canvas c, View child, long time) {
        if (currentStyle == STYLE_AUDIO_PLAYER && telegyouFloating()) {
            MessageObject m = MediaController.getInstance().getPlayingMessageObject();
            if (m != null && child == titleTextView) {
                drawMediaLabels(c,m);
                return true;
            }
            if (child == playbackSpeedButton && child.getAlpha() > 0) {
                float speed = MediaController.getInstance().getPlaybackSpeed(isMusic);
                if (speedText == null || speed != shownSpeed) {
                    shownSpeed = speed;
                    speedText = (speed == (int)speed ? Integer.toString((int)speed) : Float.toString(speed)) + "\u00d7";
                }
                float x = child.getX()+child.getWidth()/2f, y = child.getY()+child.getHeight()/2f;
                mediaInk.setTextSize(dp(11));
                mediaInk.setTypeface(AndroidUtilities.bold());
                float half = Math.max(dp(17), mediaInk.measureText(speedText)/2 + dp(4));
                barPaint.setColor(barAccent());
                barPaint.setAlpha(child.isPressed() ? 140 : 68);
                c.drawRoundRect(x-half,y-dp(13),x+half,y+dp(13),dp(13),dp(13),barPaint);
                mediaInk.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                c.drawText(speedText,x-mediaInk.measureText(speedText)/2,y-(mediaInk.ascent()+mediaInk.descent())/2,mediaInk);
                return true;
            }
        }
        return super.drawChild(c,child,time);
    }

    private void drawAudioTrack(Canvas canvas, MessageObject message) {
        float left = dp(30), right = getWidth() - dp(30), bottom = getHeight() - dp(7);
        if (right <= left) return;
        float progress = Math.max(0f, Math.min(1f, message.audioProgress));
        int color = barAccent();
        if (message.isVoice() || message.isRoundVideo()) {
            left = playButton.getRight() + dp(9);
            right = mediaEnd();
            bottom = dp(47);
            if (right <= left) return;
        }
        if (message.isVoice() && message.getDocument() != null) {
            java.util.List<org.telegram.tgnet.TLRPC.DocumentAttribute> attrs = message.getDocument().attributes;
            for (int i = 0; i < attrs.size(); i++) {
                byte[] data = attrs.get(i).waveform;
                if (data == null || data.length == 0) continue;
                int samples = data.length * 8 / 5;
                int count = Math.min(samples, (int)((right - left) / dp(5)));
                if (count < 1) break;
                float step = (right - left) / count;
                for (int j = 0; j < count; j++) {
                    int bit = (int)((long)j * samples / count) * 5;
                    int index = bit / 8;
                    int bits = (data[index] & 255) | (index + 1 < data.length ? (data[index + 1] & 255) << 8 : 0);
                    float height = dp(2) + dp(14) * ((bits >>> (bit % 8)) & 31) / 31f;
                    barPaint.setColor(color);
                    if (j >= progress * count) barPaint.setAlpha(72);
                    float x = left + j * step;
                    canvas.drawRoundRect(x, bottom - dp(8) - height/2, x + dp(3), bottom - dp(8) + height/2, dp(2), dp(2), barPaint);
                }
                return;
            }
        }
        barPaint.setColor(color);
        barPaint.setAlpha(55);
        canvas.drawRoundRect(left,bottom-dp(4),right,bottom,dp(2),dp(2),barPaint);
        barPaint.setColor(color);
        canvas.drawRoundRect(left,bottom-dp(4),left+(right-left)*progress,bottom,dp(2),dp(2),barPaint);
    }

'''.replace('DESIGN',enabled)+anchor+'''
        if (telegyouFloating()) return currentStyle == STYLE_AUDIO_PLAYER ? 64 : currentStyle == STYLE_INACTIVE_GROUP_CALL ? 68 : 56;''')
    s = once(s, '            frameLayout.setTag(Theme.key_inappPlayerBackground);\n\n            subtitleTextView.setVisibility(GONE);', '''            frameLayout.setTag(telegyouFloating() ? null : Integer.valueOf(Theme.key_inappPlayerBackground));

            subtitleTextView.setVisibility(GONE);''')
    s = once(s,'        currentStyle = style;','''        currentStyle = style;
        int inset = telegyouFloating() ? dp(14) : 0;
        int vertical = telegyouFloating() ? dp(style == STYLE_AUDIO_PLAYER ? 14 : 10) : 0;
        setPadding(inset, vertical, inset, vertical);
        setClipToPadding(!telegyouFloating());''')
    s = s.replace('avatars.setLayoutParams(LayoutHelper.createFrame(108, getStyleHeight(),','avatars.setLayoutParams(LayoutHelper.createFrame(108, getStyleHeight() - (telegyouFloating() ? (style == STYLE_AUDIO_PLAYER ? 28 : 20) : 0),')
    s = once(s,'frameLayout.setLayoutParams(LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, getStyleHeight(),','frameLayout.setLayoutParams(LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, getStyleHeight() - (telegyouFloating() ? (style == STYLE_AUDIO_PLAYER ? 28 : 20) : 0),')
    anchor = '        if ((currentStyle == STYLE_ACTIVE_GROUP_CALL || currentStyle == STYLE_CONNECTING_GROUP_CALL)) {'
    pos = s.index(anchor, s.index('protected void dispatchDraw(@NonNull Canvas canvas)'))
    s = s[:pos]+'''        boolean floating = telegyouFloating();
        int barSave = floating ? canvas.save() : 0;
        if (floating) beginFloatingBar(canvas);
'''+s[pos:]
    anchor = '        super.dispatchDraw(canvas);\n\n        if (currentStyle == STYLE_AUDIO_PLAYER) {'
    s = once(s,anchor,'''        if (floating && isCallStyle() && muteButton.getVisibility() == VISIBLE) {
            barPaint.setColor(getThemedColor(Theme.key_returnToCallText));
            barPaint.setAlpha(muteButton.isPressed() ? 106 : 52);
            canvas.drawCircle(muteButton.getX()+muteButton.getWidth()/2f, muteButton.getY()+muteButton.getHeight()/2f, dp(17), barPaint);
            if (currentStyle == STYLE_ACTIVE_GROUP_CALL && avatars.getVisibility() != VISIBLE) {
                float pulse = (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) ?
                        0f : (android.os.SystemClock.uptimeMillis() % 1600L) / 1600f;
                barPaint.setAlpha((int)(94 * (1 - pulse)));
                canvas.drawCircle(dp(33),getHeight()/2f,dp(5)+dp(6)*pulse,barPaint);
                barPaint.setAlpha(255);
                canvas.drawCircle(dp(33),getHeight()/2f,dp(4),barPaint);
            }
        }
        if (floating && currentStyle == STYLE_AUDIO_PLAYER && playButton.getVisibility() == VISIBLE) {
            barPaint.setColor(barAccent());
            barPaint.setAlpha(playButton.isPressed() ? 150 : 80);
            long now = android.os.SystemClock.uptimeMillis();
            float target = MediaController.getInstance().isMessagePaused() ? 18f : 12f;
            if (playFrame == 0 || now-playFrame > 500 || (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) playRoundness = target;
            float delta = target-playRoundness;
            playRoundness += delta * Math.min(1f, (now-playFrame)/65f);
            playFrame = now;
            if (Math.abs(delta) > .1f) postInvalidateOnAnimation();
            float radius = dpf2(playRoundness);
            canvas.drawRoundRect(playButton.getLeft(),playButton.getTop(),playButton.getRight(),playButton.getBottom(),radius,radius,barPaint);
        }
        super.dispatchDraw(canvas);

        if (currentStyle == STYLE_AUDIO_PLAYER) {''')
    s = once(s,'            if (playingMessageObject != null) {\n                final float left', '''            if (playingMessageObject != null && floating) {
                drawAudioTrack(canvas, playingMessageObject);
            } else if (playingMessageObject != null) {
                final float left''')
    return once(s,'        wasDraw = true;\n    }\n\n    boolean drawOverlay;', '''        if (floating) canvas.restoreToCount(barSave);
        wasDraw = true;
    }

    boolean drawOverlay;''')

def icons(res):
    # The full-color tile has opaque lavender pixels behind the plane. Themed
    # launchers use only alpha, so isolate the dark glyph inside the tile.
    from PIL import Image
    with Image.open("icon.png") as source:
        w,h = source.size
        luma = source.convert("L").crop((w//10,h//10,w-w//10,h-h//10))
    mask = luma.point(lambda v: max(0, min(255, (134-v)*3)))
    box = mask.getbbox()
    if not box:
        raise ValueError("Empty Telegyou launcher mask")
    mask = mask.crop(box)
    mask.thumbnail((240,240), Image.Resampling.LANCZOS)
    layer = Image.new("L", (432,432))
    layer.paste(mask, ((432-mask.width)//2, (432-mask.height)//2))
    mono = Image.new("RGBA",layer.size,"white")
    mono.putalpha(layer)
    directory = res / "mipmap-xxxhdpi"
    directory.mkdir(exist_ok=True)
    mono.save(directory / "telegyou_mono.png")
    target = res / 'mipmap-anydpi-v33'
    target.mkdir(exist_ok=True)
    for name in ['ic_launcher.xml','ic_launcher_round.xml']:
        src = (res / 'mipmap-anydpi-v26' / name).read_text()
        src = re.sub(r'<monochrome\b[^>]*/>', '', src)
        (target / name).write_text(once(src,'</adaptive-icon>',
            '    <monochrome android:drawable="@mipmap/telegyou_mono"/>\n</adaptive-icon>\n'))

if __name__ == '__main__':
    for file, transform in [('SettingsActivity.java', settings), ('Components/FragmentContextView.java',bars),
                            ('Components/ChatActivityTopPanelLayout.java',panel),
                            ('Components/DialogsActivityTopPanelLayout.java',panel)]:
        path = ui / file
        path.write_text(transform(path.read_text()))
    icons(base / 'res')
