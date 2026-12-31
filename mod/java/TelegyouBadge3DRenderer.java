package org.telegram.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

/**
 * Hardware-accelerated, sandboxed WebView 3D GLB renderer using bundled local model-viewer 4.0.0.
 * Zero JavaScriptInterface exposure, zero external network access, lazy initialization,
 * deterministic GPU/WebGL context teardown, and WebGL crash/fallback protection.
 */
public final class TelegyouBadge3DRenderer extends FrameLayout {
    private static final String VIRTUAL_ORIGIN = "https://appassets.androidplatform.net";
    private static final String BASE_PATH = "/telegyou/badge3d/";
    private static final String PAGE_URL = VIRTUAL_ORIGIN + BASE_PATH + "badge3d.html";
    private static final String SCRIPT_PATH = BASE_PATH + "model-viewer.min.js";
    private static final String MODEL_PREFIX = BASE_PATH + "models/";
    private static final long LOAD_WATCHDOG_MS = 14_000L;

    public interface Listener {
        void onModelReady();
        void onRendererFailure(String reason);
    }

    private Listener listener;
    private WebView webView;
    private volatile File activeModelFile;
    private volatile String activeModelVirtualPath = "";
    private int surfaceBgColor = 0xFF2D2638;
    private boolean modelReady;
    private boolean released;
    private boolean failed;
    private int loadGeneration;

    private final Runnable watchdogRunnable = () -> {
        if (!released && !modelReady && !failed) {
            notifyFailure("webgl_load_timeout");
        }
    };

    public TelegyouBadge3DRenderer(Context context, int initialBgColor, Listener listener) {
        super(context);
        this.surfaceBgColor = initialBgColor;
        this.listener = listener;
        setBackgroundColor(initialBgColor);
        setClipChildren(true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev != null) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    public void updateSurfaceColor(int bgColor) {
        this.surfaceBgColor = bgColor;
        setBackgroundColor(bgColor);
        if (webView != null && !released) {
            webView.setBackgroundColor(bgColor);
            String hex = String.format(Locale.US, "%06X", bgColor & 0xFFFFFF);
            try {
                webView.evaluateJavascript(
                        "window.tgySetBackground && window.tgySetBackground('" + hex + "');", null);
            } catch (Throwable ignored) {}
        }
    }

    public void renderModel(File glbFile) {
        if (released) return;
        if (glbFile == null || !glbFile.isFile()) {
            notifyFailure("missing_glb_file");
            return;
        }
        activeModelFile = glbFile;
        loadGeneration++;
        activeModelVirtualPath = MODEL_PREFIX + "badge_" + loadGeneration + ".glb";
        modelReady = false;
        failed = false;

        AndroidUtilities.cancelRunOnUIThread(watchdogRunnable);
        AndroidUtilities.runOnUIThread(watchdogRunnable, LOAD_WATCHDOG_MS);

        try {
            ensureWebViewCreated();
            if (webView == null) {
                notifyFailure("webview_unavailable");
                return;
            }
            String hexBg = String.format(Locale.US, "%06X", surfaceBgColor & 0xFFFFFF);
            String modelSrc = VIRTUAL_ORIGIN + activeModelVirtualPath;
            String fullUrl = PAGE_URL + "?bg=" + hexBg + "&src=" + Uri.encode(modelSrc);
            webView.setAlpha(0f);
            webView.loadUrl(fullUrl);
        } catch (Throwable t) {
            FileLog.e(t);
            notifyFailure("webview_init_error");
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void ensureWebViewCreated() {
        if (webView != null || released) return;
        WebView wv = new WebView(getContext());
        wv.setBackgroundColor(surfaceBgColor);
        wv.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        wv.setVerticalScrollBarEnabled(false);
        wv.setHorizontalScrollBarEnabled(false);
        wv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        wv.setLongClickable(false);
        wv.setHapticFeedbackEnabled(false);
        wv.setOnLongClickListener(v -> true);

        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(false);
        s.setDatabaseEnabled(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setGeolocationEnabled(false);
        s.setSaveFormData(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            s.setSafeBrowsingEnabled(false);
        }

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (released || view != webView || title == null) return;
                if (!title.startsWith("TGY3D:")) return;
                // Format: TGY3D:<seq>:<payload>
                int firstColon = title.indexOf(':', 6);
                if (firstColon < 0 || firstColon + 1 >= title.length()) return;
                String state = title.substring(firstColon + 1);
                if ("ready".equals(state)) {
                    onJsModelReady();
                } else if (state.startsWith("error:")) {
                    notifyFailure(state.substring("error:".length()));
                }
            }
        });

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (released || request == null || request.getUrl() == null) {
                    return forbiddenResponse();
                }
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                String host = uri.getHost();
                String path = uri.getPath();
                if (!"https".equalsIgnoreCase(scheme)
                        || !"appassets.androidplatform.net".equalsIgnoreCase(host)
                        || path == null) {
                    return forbiddenResponse();
                }
                if ((BASE_PATH + "badge3d.html").equals(path)) {
                    return assetResponse("telegyou/badge3d/badge3d.html", "text/html");
                }
                if (SCRIPT_PATH.equals(path)) {
                    return assetResponse("telegyou/badge3d/model-viewer.min.js", "text/javascript");
                }
                if (path.equals(activeModelVirtualPath)) {
                    return glbFileResponse(activeModelFile);
                }
                return notFoundResponse();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (released || view != webView) return;
                if (request != null && request.isForMainFrame()) {
                    notifyFailure("main_frame_load_error");
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (view == webView) {
                    destroyWebViewInternal();
                    if (!released) {
                        notifyFailure("render_process_gone");
                    }
                }
                return true;
            }
        });

        addView(wv, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        this.webView = wv;
    }

    private void onJsModelReady() {
        if (released || failed) return;
        modelReady = true;
        AndroidUtilities.cancelRunOnUIThread(watchdogRunnable);
        if (webView != null) {
            webView.animate().alpha(1f).setDuration(180L).start();
        }
        if (listener != null) {
            listener.onModelReady();
        }
    }

    private void notifyFailure(String reason) {
        if (released || failed) return;
        failed = true;
        modelReady = false;
        AndroidUtilities.cancelRunOnUIThread(watchdogRunnable);
        destroyWebViewInternal();
        if (listener != null) {
            listener.onRendererFailure(reason);
        }
    }

    private WebResourceResponse assetResponse(String assetPath, String mimeType) {
        try {
            InputStream in = getContext().getAssets().open(assetPath);
            Map<String, String> headers = new HashMap<>();
            headers.put("Access-Control-Allow-Origin", VIRTUAL_ORIGIN);
            headers.put("Cache-Control", "no-store");
            return new WebResourceResponse(mimeType, "UTF-8", 200, "OK", headers, in);
        } catch (Throwable t) {
            FileLog.e(t);
            return notFoundResponse();
        }
    }

    private WebResourceResponse glbFileResponse(File file) {
        if (file == null || !file.isFile()) {
            return notFoundResponse();
        }
        try {
            FileInputStream fin = new FileInputStream(file);
            Map<String, String> headers = new HashMap<>();
            headers.put("Access-Control-Allow-Origin", VIRTUAL_ORIGIN);
            headers.put("Content-Type", "model/gltf-binary");
            headers.put("Content-Length", String.valueOf(file.length()));
            headers.put("Cache-Control", "no-store");
            return new WebResourceResponse("model/gltf-binary", null, 200, "OK", headers, fin);
        } catch (Throwable t) {
            FileLog.e(t);
            return notFoundResponse();
        }
    }

    private static WebResourceResponse forbiddenResponse() {
        return new WebResourceResponse(
                "text/plain",
                "UTF-8",
                403,
                "Forbidden",
                Collections.singletonMap("Cache-Control", "no-store"),
                new ByteArrayInputStream(new byte[0]));
    }

    private static WebResourceResponse notFoundResponse() {
        return new WebResourceResponse(
                "text/plain",
                "UTF-8",
                404,
                "Not Found",
                Collections.singletonMap("Cache-Control", "no-store"),
                new ByteArrayInputStream(new byte[0]));
    }

    public void onHostPause() {
        if (released || webView == null) return;
        try {
            webView.evaluateJavascript("window.tgyPause && window.tgyPause(true);", null);
            webView.onPause();
        } catch (Throwable ignored) {}
    }

    public void onHostResume() {
        if (released || webView == null) return;
        try {
            webView.onResume();
            webView.evaluateJavascript("window.tgyPause && window.tgyPause(false);", null);
        } catch (Throwable ignored) {}
    }

    public void release() {
        if (released) return;
        released = true;
        listener = null;
        activeModelFile = null;
        activeModelVirtualPath = "";
        AndroidUtilities.cancelRunOnUIThread(watchdogRunnable);
        destroyWebViewInternal();
    }

    private void destroyWebViewInternal() {
        WebView wv = webView;
        webView = null;
        if (wv == null) return;
        try {
            wv.animate().cancel();
            wv.evaluateJavascript("window.tgyDispose && window.tgyDispose();", null);
        } catch (Throwable ignored) {}
        try {
            wv.stopLoading();
        } catch (Throwable ignored) {}
        try {
            wv.setWebChromeClient(null);
            wv.setWebViewClient(new WebViewClient());
            wv.loadUrl("about:blank");
        } catch (Throwable ignored) {}
        try {
            ViewParent parent = wv.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(wv);
            }
            wv.removeAllViews();
            wv.clearHistory();
            wv.destroy();
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (released) {
            destroyWebViewInternal();
        }
    }
}
