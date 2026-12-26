package org.telegram.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import java.io.File;
import java.lang.ref.WeakReference;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegyouExpressive;
import org.telegram.messenger.TelegyouLang;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.RadialProgressView;

/**
 * Material 3 Expressive centered interactive 3D badge dialog matching Telegyou_Badge_Dialog_Soft/Optimized.html.
 * Supports dark (#231E2B/#2D2638/#D4C1EF/#2D1F44/#ECE6F4/#BEB4CC/#4B415C) and light Telegyou themes,
 * offline scenarios A-E, Material 3 Expressive morphing loader, retry & static hardware fallback,
 * orientation adaptation, and leak-free Android lifecycle teardown.
 */
public final class TelegyouBadge3DDialog extends Dialog {
    private static WeakReference<TelegyouBadge3DDialog> activeDialogRef;
    private static long lastOpenAttemptElapsed;

    private final Activity hostActivity;
    private final String badgeKey;
    private final long badgeId;
    private final String badgeTitle;
    private final String badgeDescription;
    private final JSONObject badgeJson;
    private final TelegyouBadgeModelConfig.Spec modelSpec;

    private DialogColors colors;
    private FrameLayout backdropRoot;
    private ScrollView cardScroll;
    private LinearLayout dialogCard;
    private FrameLayout viewerContainer;
    private TelegyouBadge3DRenderer renderer;
    private LinearLayout loadingOverlay;
    private View loadingSpinner;
    private LinearLayout errorOverlay;
    private ImageView fallbackBadgeIcon;
    private TextView errorMessageView;
    private TextView retryButtonView;

    private TelegyouBadgeModelRepository.RequestHandle activeRequest;
    private Application.ActivityLifecycleCallbacks lifecycleCallbacks;
    private boolean closing;
    private boolean cleanedUp;

    private static final class DialogColors {
        final boolean isDark;
        final int scrimColor;
        final int surface;
        final int surfaceContainer;
        final int primary;
        final int onPrimary;
        final int onSurface;
        final int onSurfaceVariant;
        final int outline;

        DialogColors(boolean isDark, int scrimColor, int surface, int surfaceContainer,
                     int primary, int onPrimary, int onSurface, int onSurfaceVariant, int outline) {
            this.isDark = isDark;
            this.scrimColor = scrimColor;
            this.surface = surface;
            this.surfaceContainer = surfaceContainer;
            this.primary = primary;
            this.onPrimary = onPrimary;
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.outline = outline;
        }
    }

    /**
     * Entry point for all badge tap handlers (Inventory, own Profile, other user's Profile, Settings header).
     * Handles Scenario D (offline + no cache -> localized Bulletin notice, never empty window)
     * and prevents duplicate renderer creation on rapid taps.
     */
    public static void open(
            Context context,
            BaseFragment hostFragment,
            String badgeKey,
            long badgeId,
            String candidateTitle,
            String candidateDescription,
            JSONObject badgeJson) {
        final Activity activity = findActivity(
                hostFragment != null && hostFragment.getParentActivity() != null
                        ? hostFragment.getParentActivity() : context);
        if (activity == null || activity.isFinishing() || (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
            return;
        }

        TelegyouBadge3DDialog existing = activeDialogRef == null ? null : activeDialogRef.get();
        if (existing != null && existing.isShowing() && !existing.closing) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastOpenAttemptElapsed < 320L) {
            return;
        }
        lastOpenAttemptElapsed = now;

        final String normKey = TelegyouBadgeModelConfig.normalizeBadgeKey(badgeKey, badgeId);
        final TelegyouBadgeModelConfig.Spec spec = TelegyouBadgeModelConfig.resolve(activity, normKey, badgeId, badgeJson);
        if (spec == null) {
            return;
        }

        final String resolvedTitle = TelegyouBadgeModelConfig.resolveTitle(normKey, badgeId, candidateTitle, badgeJson);
        final String resolvedDesc = TelegyouBadgeModelConfig.resolveDescription(normKey, badgeId, candidateDescription, badgeJson);

        // Scenario C & D: If offline right now, verify local cache before opening any dialog window.
        if (!TelegyouPersonalGoal.KEY.equals(spec.badgeKey)
                && !TelegyouBadgeModelRepository.isNetworkAvailable(activity)) {
            if (!TelegyouBadgeModelRepository.hasCandidateCachedFile(activity, spec.badgeKey)) {
                showOfflineNotice(activity, hostFragment);
                return;
            }
            TelegyouBadgeModelRepository.checkLocalCacheOnly(activity, spec, new TelegyouBadgeModelRepository.Callback() {
                @Override
                public void onSuccess(File glbFile, boolean fromCache) {
                    if (activity.isFinishing() || (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
                        return;
                    }
                    showDialogInternal(activity, hostFragment, normKey, badgeId, resolvedTitle, resolvedDesc, badgeJson, spec, glbFile);
                }

                @Override
                public void onError(int errorType, String debugReason) {
                    if (activity.isFinishing() || (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
                        return;
                    }
                    showOfflineNotice(activity, hostFragment);
                }
            });
            return;
        }

        showDialogInternal(activity, hostFragment, normKey, badgeId, resolvedTitle, resolvedDesc, badgeJson, spec, null);
    }

    private static void showDialogInternal(
            Activity activity,
            BaseFragment hostFragment,
            String badgeKey,
            long badgeId,
            String title,
            String description,
            JSONObject badgeJson,
            TelegyouBadgeModelConfig.Spec spec,
            File prevalidatedFile) {
        TelegyouBadge3DDialog existing = activeDialogRef == null ? null : activeDialogRef.get();
        if (existing != null && existing.isShowing() && !existing.closing) {
            return;
        }
        try {
            TelegyouBadge3DDialog dialog = new TelegyouBadge3DDialog(
                    activity, badgeKey, badgeId, title, description, badgeJson, spec);
            activeDialogRef = new WeakReference<>(dialog);
            dialog.show();
            dialog.startModelFlow(prevalidatedFile);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static void showOfflineNotice(Activity activity, BaseFragment fragment) {
        final String msg = TelegyouLang.t("Для просмотра 3D-бейджа необходимо подключение к интернету.");
        try {
            if (fragment != null && BulletinFactory.canShowBulletin(fragment)) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, msg).show();
                return;
            }
        } catch (Throwable ignored) {}
        try {
            BulletinFactory.global().createSimpleBulletin(R.raw.error, msg).show();
            return;
        } catch (Throwable ignored) {}
        showFallbackBottomNotice(activity, msg);
    }

    private static void showFallbackBottomNotice(Activity activity, String message) {
        if (activity == null) return;
        try {
            final ViewGroup root = (ViewGroup) activity.findViewById(android.R.id.content);
            if (root == null) return;
            View prev = root.findViewWithTag("telegyou_3d_notice");
            if (prev != null) {
                prev.animate().cancel();
                root.removeView(prev);
            }
            boolean isDark = isDarkTheme();
            final TextView pill = new TextView(activity);
            pill.setTag("telegyou_3d_notice");
            pill.setText(message);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            pill.setTextColor(isDark ? 0xFFECE6F4 : 0xFF1D1B20);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(12), AndroidUtilities.dp(18), AndroidUtilities.dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(isDark ? 0xF22D2638 : 0xF5F3EDF7);
            bg.setCornerRadius(AndroidUtilities.dp(20));
            bg.setStroke(Math.max(1, AndroidUtilities.dp(1)), isDark ? 0xFF4B415C : 0x3349454F);
            pill.setBackground(bg);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = AndroidUtilities.dp(92);
            lp.leftMargin = AndroidUtilities.dp(20);
            lp.rightMargin = AndroidUtilities.dp(20);
            root.addView(pill, lp);

            float dy = AndroidUtilities.dp(40);
            pill.setTranslationY(dy);
            pill.setAlpha(0f);
            pill.animate().translationY(0f).alpha(1f).setDuration(220L).start();
            pill.postDelayed(() -> pill.animate().translationY(dy).alpha(0f).setDuration(220L).withEndAction(() -> {
                if (pill.getParent() == root) {
                    root.removeView(pill);
                }
            }).start(), 2600L);
        } catch (Throwable ignored) {}
    }

    private TelegyouBadge3DDialog(
            Activity activity,
            String badgeKey,
            long badgeId,
            String badgeTitle,
            String badgeDescription,
            JSONObject badgeJson,
            TelegyouBadgeModelConfig.Spec modelSpec) {
        super(activity);
        this.hostActivity = activity;
        this.badgeKey = badgeKey;
        this.badgeId = badgeId;
        this.badgeTitle = badgeTitle;
        this.badgeDescription = badgeDescription;
        this.badgeJson = badgeJson;
        this.modelSpec = modelSpec;
        this.colors = resolveColors();

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);
        setCancelable(true);
        buildContent(activity);
        setOnDismissListener(d -> cleanupResources());
        registerActivityLifecycle();
    }

    private static boolean isDarkTheme() {
        try {
            return Theme.isCurrentThemeDark();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static DialogColors resolveColors() {
        boolean isDark = isDarkTheme();
        boolean expressive = TelegyouExpressive.design();
        if (isDark) {
            // Approved dark prototype M3 Expressive palette:
            // bg #141118, surface #231E2B, container #2D2638, primary #D4C1EF,
            // onPrimary #2D1F44, onSurface #ECE6F4, secondary #BEB4CC, outline #4B415C
            if (expressive) {
                return new DialogColors(
                        true,
                        0xB8141118,
                        0xFF231E2B,
                        0xFF2D2638,
                        0xFFD4C1EF,
                        0xFF2D1F44,
                        0xFFECE6F4,
                        0xFFBEB4CC,
                        0xFF4B415C);
            }
            int dlgBg = Theme.getColor(Theme.key_dialogBackground);
            int surf = ColorUtils.blendARGB(dlgBg, 0xFF231E2B, 0.55f);
            int cont = ColorUtils.blendARGB(surf, 0xFFFFFFFF, 0.06f);
            int pri = Theme.getColor(Theme.key_featuredStickers_addButton);
            int onPri = ColorUtils.calculateLuminance(pri) > 0.45 ? 0xFF1E192B : 0xFFFFFFFF;
            int onSurf = Theme.getColor(Theme.key_dialogTextBlack);
            int onVar = Theme.getColor(Theme.key_dialogTextGray2);
            int out = ColorUtils.setAlphaComponent(onVar, 86);
            return new DialogColors(true, 0xA8100E14, surf, cont, pri, onPri, onSurf, onVar, out);
        } else {
            // Light theme via Telegyou theme system (never forcing dark palette in light mode)
            int dlgBg = Theme.getColor(Theme.key_dialogBackground);
            int pri = expressive ? TelegyouExpressive.m3Accent(false) : Theme.getColor(Theme.key_featuredStickers_addButton);
            int onPri = expressive ? TelegyouExpressive.onM3Accent(false) : Theme.getColor(Theme.key_featuredStickers_buttonText);
            int surf = expressive ? ColorUtils.blendARGB(0xFFF8F4FC, pri, 0.04f) : dlgBg;
            int cont = expressive ? ColorUtils.blendARGB(0xFFEDE6F5, pri, 0.06f)
                    : ColorUtils.blendARGB(surf, 0xFF000000, 0.045f);
            int onSurf = expressive ? TelegyouExpressive.onSurface(false) : Theme.getColor(Theme.key_dialogTextBlack);
            int onVar = expressive ? TelegyouExpressive.onSurfaceVariant(false) : Theme.getColor(Theme.key_dialogTextGray2);
            int out = ColorUtils.blendARGB(cont, onVar, 0.26f);
            return new DialogColors(false, 0x7A141118, surf, cont, pri, onPri, onSurf, onVar, out);
        }
    }

    private void buildContent(final Context context) {
        backdropRoot = new FrameLayout(context) {
            @Override
            protected void onConfigurationChanged(Configuration newConfig) {
                super.onConfigurationChanged(newConfig);
                applyResponsiveMetrics();
            }

            @Override
            protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(visibility);
                if (renderer != null) {
                    if (visibility == View.VISIBLE) {
                        renderer.onHostResume();
                    } else {
                        renderer.onHostPause();
                    }
                }
            }
        };
        backdropRoot.setBackgroundColor(colors.scrimColor);
        backdropRoot.setClickable(true);
        backdropRoot.setOnClickListener(v -> animateDismiss());

        cardScroll = new ScrollView(context);
        cardScroll.setVerticalScrollBarEnabled(false);
        cardScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        cardScroll.setClipToPadding(false);

        dialogCard = new LinearLayout(context);
        dialogCard.setOrientation(LinearLayout.VERTICAL);
        dialogCard.setClickable(true);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(colors.surface);
        cardBg.setCornerRadius(AndroidUtilities.dp(32));
        cardBg.setStroke(Math.max(1, AndroidUtilities.dp(1)), colors.outline);
        dialogCard.setBackground(cardBg);
        if (Build.VERSION.SDK_INT >= 21) {
            dialogCard.setElevation(AndroidUtilities.dp(16));
        }

        // 1. Title
        TextView titleView = new TextView(context);
        titleView.setText(badgeTitle);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(colors.onSurface);
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine(false);
        titleView.setMaxLines(2);
        dialogCard.addView(titleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. Interactive 3D Model Container (height 260dp, radius 24dp)
        viewerContainer = new FrameLayout(context);
        GradientDrawable viewerBg = new GradientDrawable();
        viewerBg.setColor(colors.surfaceContainer);
        viewerBg.setCornerRadius(AndroidUtilities.dp(24));
        viewerContainer.setBackground(viewerBg);
        if (Build.VERSION.SDK_INT >= 21) {
            viewerContainer.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(24));
                }
            });
            viewerContainer.setClipToOutline(true);
        }

        // Loading overlay inside 3D area (Material 3 Expressive morphing indicator)
        loadingOverlay = new LinearLayout(context);
        loadingOverlay.setOrientation(LinearLayout.VERTICAL);
        loadingOverlay.setGravity(Gravity.CENTER);
        loadingOverlay.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));

        if (TelegyouExpressive.design()) {
            loadingSpinner = new ExpressiveMorphLoaderView(context, colors.primary,
                    ColorUtils.setAlphaComponent(colors.primary, colors.isDark ? 38 : 28));
            loadingOverlay.addView(loadingSpinner, new LinearLayout.LayoutParams(AndroidUtilities.dp(56), AndroidUtilities.dp(56)));
        } else {
            RadialProgressView radial = new RadialProgressView(context);
            radial.setSize(AndroidUtilities.dp(36));
            radial.setProgressColor(colors.primary);
            loadingSpinner = radial;
            loadingOverlay.addView(radial, new LinearLayout.LayoutParams(AndroidUtilities.dp(48), AndroidUtilities.dp(48)));
        }

        TextView loadingLabel = new TextView(context);
        loadingLabel.setText(TelegyouLang.t("Загрузка 3D-бейджа…"));
        loadingLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        loadingLabel.setTextColor(colors.onSurfaceVariant);
        loadingLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = AndroidUtilities.dp(10);
        loadingOverlay.addView(loadingLabel, llp);

        viewerContainer.addView(loadingOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        // Error / Static-badge fallback overlay inside 3D area
        errorOverlay = new LinearLayout(context);
        errorOverlay.setOrientation(LinearLayout.VERTICAL);
        errorOverlay.setGravity(Gravity.CENTER);
        errorOverlay.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(16), AndroidUtilities.dp(20), AndroidUtilities.dp(16));
        errorOverlay.setVisibility(View.GONE);

        fallbackBadgeIcon = new ImageView(context);
        fallbackBadgeIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fallbackBadgeIcon.setVisibility(View.GONE);
        LinearLayout.LayoutParams fip = new LinearLayout.LayoutParams(AndroidUtilities.dp(76), AndroidUtilities.dp(76));
        fip.bottomMargin = AndroidUtilities.dp(10);
        errorOverlay.addView(fallbackBadgeIcon, fip);

        errorMessageView = new TextView(context);
        errorMessageView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        errorMessageView.setTextColor(colors.onSurfaceVariant);
        errorMessageView.setGravity(Gravity.CENTER);
        errorMessageView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        errorOverlay.addView(errorMessageView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        retryButtonView = new TextView(context);
        retryButtonView.setText(TelegyouLang.t("Повторить"));
        retryButtonView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        retryButtonView.setTypeface(AndroidUtilities.bold());
        retryButtonView.setTextColor(colors.onPrimary);
        retryButtonView.setGravity(Gravity.CENTER);
        retryButtonView.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(9), AndroidUtilities.dp(20), AndroidUtilities.dp(9));
        GradientDrawable retryBg = new GradientDrawable();
        retryBg.setColor(colors.primary);
        retryBg.setCornerRadius(AndroidUtilities.dp(999));
        retryButtonView.setBackground(retryBg);
        attachPressScale(retryButtonView);
        retryButtonView.setOnClickListener(v -> startModelFlow(null));
        LinearLayout.LayoutParams rbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbp.topMargin = AndroidUtilities.dp(12);
        errorOverlay.addView(retryButtonView, rbp);

        viewerContainer.addView(errorOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(260));
        vlp.topMargin = AndroidUtilities.dp(16);
        dialogCard.addView(viewerContainer, vlp);

        // 3. Description card (radius 18dp)
        TextView noteView = new TextView(context);
        noteView.setText(badgeDescription);
        noteView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        noteView.setTextColor(colors.onSurface);
        noteView.setGravity(Gravity.CENTER);
        noteView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        if (Build.VERSION.SDK_INT >= 28) {
            noteView.setTypeface(android.graphics.Typeface.create(noteView.getTypeface(), 500, false));
        }
        noteView.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        GradientDrawable noteBg = new GradientDrawable();
        noteBg.setColor(colors.surfaceContainer);
        noteBg.setCornerRadius(AndroidUtilities.dp(18));
        noteBg.setStroke(Math.max(1, AndroidUtilities.dp(1)), colors.outline);
        noteView.setBackground(noteBg);

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = AndroidUtilities.dp(16);
        dialogCard.addView(noteView, nlp);

        // 4. Close button «Понятно» (full width capsule, height 48dp)
        TextView okButton = new TextView(context);
        okButton.setText(TelegyouLang.t("Понятно"));
        okButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        okButton.setTypeface(AndroidUtilities.bold());
        okButton.setTextColor(colors.onPrimary);
        okButton.setGravity(Gravity.CENTER);
        okButton.setMinHeight(AndroidUtilities.dp(48));
        GradientDrawable okBg = new GradientDrawable();
        okBg.setColor(colors.primary);
        okBg.setCornerRadius(AndroidUtilities.dp(999));
        okButton.setBackground(okBg);
        attachPressScale(okButton);
        okButton.setOnClickListener(v -> animateDismiss());

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(48));
        blp.topMargin = AndroidUtilities.dp(16);
        dialogCard.addView(okButton, blp);

        cardScroll.addView(dialogCard, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                AndroidUtilities.dp(390), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        backdropRoot.addView(cardScroll, slp);

        setContentView(backdropRoot, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyResponsiveMetrics();
    }

    private void applyResponsiveMetrics() {
        if (dialogCard == null || viewerContainer == null || cardScroll == null) return;
        int screenW = getContext().getResources().getDisplayMetrics().widthPixels;
        int screenH = getContext().getResources().getDisplayMetrics().heightPixels;
        if (screenW <= 0) screenW = AndroidUtilities.displaySize.x;
        if (screenH <= 0) screenH = AndroidUtilities.displaySize.y;

        boolean compactHeight = screenH < AndroidUtilities.dp(520);
        int outerMarginH = AndroidUtilities.dp(screenW < AndroidUtilities.dp(360) ? 12 : 18);
        int outerMarginV = AndroidUtilities.dp(compactHeight ? 10 : 20);
        int cardMaxWidth = Math.min(AndroidUtilities.dp(390), Math.max(AndroidUtilities.dp(250), screenW - outerMarginH * 2));

        int pad = AndroidUtilities.dp(compactHeight ? 18 : 24);
        dialogCard.setPadding(pad, pad, pad, pad);

        int targetViewerHeight = compactHeight
                ? Math.min(AndroidUtilities.dp(210), Math.max(AndroidUtilities.dp(148), screenH - AndroidUtilities.dp(220)))
                : Math.min(AndroidUtilities.dp(260), Math.max(AndroidUtilities.dp(180), screenH - AndroidUtilities.dp(280)));
        ViewGroup.LayoutParams vlp = viewerContainer.getLayoutParams();
        if (vlp != null && vlp.height != targetViewerHeight) {
            vlp.height = targetViewerHeight;
            viewerContainer.setLayoutParams(vlp);
        }

        FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) cardScroll.getLayoutParams();
        if (slp != null) {
            slp.width = cardMaxWidth;
            slp.gravity = Gravity.CENTER;
            slp.topMargin = outerMarginV;
            slp.bottomMargin = outerMarginV;
            cardScroll.setLayoutParams(slp);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0f);
            w.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
            if (Build.VERSION.SDK_INT >= 21) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    @Override
    public void show() {
        super.show();
        playOpenAnimation();
    }

    private void playOpenAnimation() {
        if (backdropRoot == null || dialogCard == null) return;
        backdropRoot.setAlpha(0f);
        backdropRoot.animate()
                .alpha(1f)
                .setDuration(260L)
                .start();

        dialogCard.setAlpha(0f);
        dialogCard.setScaleX(0.91f);
        dialogCard.setScaleY(0.91f);
        dialogCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(300L)
                .setInterpolator(Build.VERSION.SDK_INT >= 21
                        ? new PathInterpolator(0.22f, 1.12f, 0.36f, 1f)
                        : new OvershootInterpolator(0.9f))
                .withEndAction(() -> {
                    if (dialogCard != null && !closing) {
                        dialogCard.setScaleX(1f);
                        dialogCard.setScaleY(1f);
                    }
                })
                .start();
    }

    public void animateDismiss() {
        if (closing || cleanedUp) return;
        closing = true;
        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }
        if (renderer != null) {
            renderer.onHostPause();
        }
        if (backdropRoot == null || dialogCard == null || !isShowing()) {
            safeDismissImmediate();
            return;
        }
        backdropRoot.animate().cancel();
        dialogCard.animate().cancel();
        backdropRoot.animate()
                .alpha(0f)
                .setDuration(220L)
                .start();
        dialogCard.animate()
                .alpha(0f)
                .scaleX(0.93f)
                .scaleY(0.93f)
                .setDuration(220L)
                .setInterpolator(new AccelerateInterpolator(1.3f))
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        safeDismissImmediate();
                    }
                })
                .start();
    }

    @Override
    public void onBackPressed() {
        animateDismiss();
    }

    private void safeDismissImmediate() {
        try {
            if (isShowing()) {
                super.dismiss();
            }
        } catch (Throwable ignored) {
        } finally {
            cleanupResources();
        }
    }

    private void startModelFlow(File prevalidatedFile) {
        if (closing || cleanedUp) return;
        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }
        showLoadingState();

        if (prevalidatedFile != null && prevalidatedFile.isFile()) {
            attachRendererAndLoad(prevalidatedFile);
            return;
        }

        activeRequest = TelegyouBadgeModelRepository.obtainModel(
                hostActivity,
                modelSpec,
                new TelegyouBadgeModelRepository.Callback() {
                    @Override
                    public void onSuccess(File glbFile, boolean fromCache) {
                        activeRequest = null;
                        if (closing || cleanedUp || !isShowing()) return;
                        attachRendererAndLoad(glbFile);
                    }

                    @Override
                    public void onError(int errorType, String debugReason) {
                        activeRequest = null;
                        if (closing || cleanedUp || !isShowing()) return;
                        if (errorType == TelegyouBadgeModelRepository.ERROR_NO_INTERNET) {
                            showErrorState(
                                    TelegyouLang.t("Для просмотра 3D-бейджа необходимо подключение к интернету."),
                                    true,
                                    false);
                        } else {
                            showErrorState(
                                    TelegyouLang.t("Не удалось загрузить 3D-бейдж. Попробуйте позже."),
                                    true,
                                    false);
                        }
                    }
                });
    }

    private void attachRendererAndLoad(File glbFile) {
        if (closing || cleanedUp || viewerContainer == null) return;
        if (renderer == null) {
            renderer = new TelegyouBadge3DRenderer(hostActivity, colors.surfaceContainer, new TelegyouBadge3DRenderer.Listener() {
                @Override
                public void onModelReady() {
                    if (closing || cleanedUp) return;
                    if (loadingOverlay != null) {
                        loadingOverlay.animate().alpha(0f).setDuration(150L).withEndAction(() -> {
                            if (loadingOverlay != null) {
                                loadingOverlay.setVisibility(View.GONE);
                                loadingOverlay.setAlpha(1f);
                            }
                        }).start();
                    }
                    if (errorOverlay != null) {
                        errorOverlay.setVisibility(View.GONE);
                    }
                }

                @Override
                public void onRendererFailure(String reason) {
                    if (closing || cleanedUp) return;
                    if (renderer != null) {
                        renderer.release();
                        if (renderer.getParent() == viewerContainer) {
                            viewerContainer.removeView(renderer);
                        }
                        renderer = null;
                    }
                    showErrorState(
                            TelegyouLang.t("3D-просмотр недоступен на этом устройстве."),
                            false,
                            true);
                }
            });
            viewerContainer.addView(renderer, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        renderer.renderModel(glbFile);
    }

    private void showLoadingState() {
        if (errorOverlay != null) {
            errorOverlay.setVisibility(View.GONE);
        }
        if (loadingOverlay != null) {
            loadingOverlay.animate().cancel();
            loadingOverlay.setAlpha(1f);
            loadingOverlay.setVisibility(View.VISIBLE);
        }
    }

    private void showErrorState(String message, boolean allowRetry, boolean showStaticFallbackBadge) {
        if (loadingOverlay != null) {
            loadingOverlay.animate().cancel();
            loadingOverlay.setVisibility(View.GONE);
        }
        if (errorOverlay == null || errorMessageView == null || retryButtonView == null) return;

        if (showStaticFallbackBadge && fallbackBadgeIcon != null) {
            fallbackBadgeIcon.setVisibility(View.VISIBLE);
            String staticUrl = TelegyouBadgeModelConfig.resolveStaticIconUrl(badgeKey, badgeId, badgeJson);
            if (!staticUrl.isEmpty()) {
                TelegyouBadgeImage.load(hostActivity, badgeKey, staticUrl, fallbackBadgeIcon, AndroidUtilities.dp(160));
            }
        } else if (fallbackBadgeIcon != null) {
            fallbackBadgeIcon.setVisibility(View.GONE);
        }

        errorMessageView.setText(message);
        retryButtonView.setVisibility(allowRetry ? View.VISIBLE : View.GONE);
        errorOverlay.setVisibility(View.VISIBLE);
    }

    private void registerActivityLifecycle() {
        if (hostActivity == null || hostActivity.getApplication() == null) return;
        lifecycleCallbacks = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override
            public void onActivityResumed(Activity a) {
                if (a == hostActivity && renderer != null && !closing && !cleanedUp) {
                    renderer.onHostResume();
                }
            }
            @Override
            public void onActivityPaused(Activity a) {
                if (a == hostActivity && renderer != null) {
                    renderer.onHostPause();
                }
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override
            public void onActivityDestroyed(Activity a) {
                if (a == hostActivity) {
                    closing = true;
                    safeDismissImmediate();
                }
            }
        };
        try {
            hostActivity.getApplication().registerActivityLifecycleCallbacks(lifecycleCallbacks);
        } catch (Throwable ignored) {
            lifecycleCallbacks = null;
        }
    }

    private void cleanupResources() {
        if (cleanedUp) return;
        cleanedUp = true;
        closing = true;

        TelegyouBadge3DDialog current = activeDialogRef == null ? null : activeDialogRef.get();
        if (current == this) {
            activeDialogRef = null;
        }

        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }

        if (lifecycleCallbacks != null && hostActivity != null && hostActivity.getApplication() != null) {
            try {
                hostActivity.getApplication().unregisterActivityLifecycleCallbacks(lifecycleCallbacks);
            } catch (Throwable ignored) {}
            lifecycleCallbacks = null;
        }

        if (renderer != null) {
            TelegyouBadge3DRenderer r = renderer;
            renderer = null;
            r.release();
            if (viewerContainer != null && r.getParent() == viewerContainer) {
                viewerContainer.removeView(r);
            }
        }
    }

    private static void attachPressScale(final View button) {
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140L).start();
            }
            return false;
        });
    }

    private static Activity findActivity(Context context) {
        Context c = context;
        int guard = 0;
        while (c instanceof ContextWrapper && !(c instanceof Activity) && guard++ < 12) {
            c = ((ContextWrapper) c).getBaseContext();
        }
        return c instanceof Activity ? (Activity) c : null;
    }

    /**
     * Material 3 Expressive morphing loading indicator: smoothly rotates and morphs between
     * soft scalloped polygon / cookie / clover shapes while visible, stopping immediately when hidden/detached.
     */
    private static final class ExpressiveMorphLoaderView extends View {
        private static final int[] LOBES = {4, 8, 12, 6};
        private static final float[] AMPS = {0.11f, 0.085f, 0.065f, 0.095f};

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path morphPath = new Path();
        private ValueAnimator animator;
        private float phase;

        ExpressiveMorphLoaderView(Context context, int primaryColor, int containerColor) {
            super(context);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(primaryColor);
            haloPaint.setStyle(Paint.Style.FILL);
            haloPaint.setColor(containerColor);
        }

        private void updateAnimator() {
            boolean shouldRun = isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE;
            if (shouldRun) {
                if (animator == null) {
                    animator = ValueAnimator.ofFloat(0f, (float) LOBES.length);
                    animator.setDuration(3200L);
                    animator.setRepeatCount(ValueAnimator.INFINITE);
                    animator.setInterpolator(null);
                    animator.addUpdateListener(a -> {
                        phase = (Float) a.getAnimatedValue();
                        invalidate();
                    });
                }
                if (!animator.isStarted()) {
                    animator.start();
                }
            } else if (animator != null) {
                animator.cancel();
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateAnimator();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            updateAnimator();
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            updateAnimator();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float outerR = Math.min(w, h) * 0.48f;
            canvas.drawCircle(cx, cy, outerR, haloPaint);

            int idx0 = ((int) Math.floor(phase)) % LOBES.length;
            if (idx0 < 0) idx0 += LOBES.length;
            int idx1 = (idx0 + 1) % LOBES.length;
            float frac = phase - (float) Math.floor(phase);
            // Smoothstep easing for expressive shape morph
            float t = frac * frac * (3f - 2f * frac);

            int lobes0 = LOBES[idx0];
            int lobes1 = LOBES[idx1];
            float amp0 = AMPS[idx0];
            float amp1 = AMPS[idx1];
            float baseR = outerR * 0.64f;
            double rot = phase * (Math.PI * 0.65);

            morphPath.reset();
            final int samples = 96;
            for (int i = 0; i <= samples; i++) {
                double ang = (i * Math.PI * 2.0) / samples;
                double w0 = 1.0 - amp0 + amp0 * Math.cos(lobes0 * (ang - rot));
                double w1 = 1.0 - amp1 + amp1 * Math.cos(lobes1 * (ang - rot));
                float r = (float) (baseR * (w0 * (1.0 - t) + w1 * t));
                float px = cx + (float) (r * Math.cos(ang));
                float py = cy + (float) (r * Math.sin(ang));
                if (i == 0) {
                    morphPath.moveTo(px, py);
                } else {
                    morphPath.lineTo(px, py);
                }
            }
            morphPath.close();
            canvas.drawPath(morphPath, fillPaint);
        }
    }
}
