package app.turkcinema;

import static app.turkcinema.TvUi.*;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shows the documentation site without leaving the app. Back follows the visited pages first. */
public final class GuideActivity extends TvActivity {
    private FrameLayout screen;
    private LinearLayout notice;
    private TextView message, retry;
    private WebView view;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        screen = new FrameLayout(this);
        screen.setBackgroundColor(BG);
        notice = ui.column();
        notice.setGravity(Gravity.CENTER);
        message = ui.text("", 18, TEXT, false);
        message.setGravity(Gravity.CENTER);
        message.setLineSpacing(ui.dp(4), 1f);
        notice.addView(message, ui.dp(520), WRAP);
        ui.gap(notice, 18);
        retry = ui.button(getString(R.string.retry), this::load);
        notice.addView(retry, WRAP, WRAP);
        screen.addView(notice, FILL, FILL);
        setContentView(screen);
        load();
    }

    private void load() {
        message.setText(R.string.loading);
        retry.setVisibility(View.GONE);
        notice.setVisibility(View.VISIBLE);
        // The site follows the proxy setting like every other page.
        if (!app.webProxy.whenReady(ready -> {
            if (isFinishing() || isDestroyed()) return;
            if (ready) open();
            else fail();
        })) fail();
    }

    private void open() {
        close();
        try {
            view = new WebView(this);
        } catch (RuntimeException missing) {
            fail();
            return;
        }
        configure(view);
        screen.addView(view, 0, new FrameLayout.LayoutParams(FILL, FILL));
        view.loadUrl(Guide.page(library.language()));
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configure(WebView page) {
        page.setBackgroundColor(BG);
        WebSettings settings = page.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSafeBrowsingEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setGeolocationEnabled(false);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);
        settings.setNeedInitialFocus(false); // Otherwise the hidden "skip to content" link appears.
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView from, WebResourceRequest request) {
                if (!request.isForMainFrame() || Guide.contains(request.getUrl().toString())) return false;
                if ("https".equals(request.getUrl().getScheme())) Guide.browse(GuideActivity.this, request.getUrl());
                return true;
            }

            @Override public void onPageCommitVisible(WebView from, String url) {
                if (from != view) return;
                from.evaluateJavascript(GuideScript.KEYS, null);
                notice.setVisibility(View.GONE);
                from.requestFocus();
            }

            @Override public void onReceivedError(WebView from, WebResourceRequest request, WebResourceError error) {
                if (from == view && request.isForMainFrame()) fail();
            }

            @Override public void onReceivedHttpError(WebView from, WebResourceRequest request,
                                                      WebResourceResponse response) {
                if (from == view && request.isForMainFrame()) fail();
            }

            @Override public boolean onRenderProcessGone(WebView from, RenderProcessGoneDetail detail) {
                if (from == view) fail();
                return true;
            }
        });
    }

    private void fail() {
        close();
        message.setText(getString(R.string.guide_failed, Guide.address()));
        notice.setVisibility(View.VISIBLE);
        retry.setVisibility(View.VISIBLE);
        retry.requestFocus();
    }

    private void close() {
        if (view == null) return;
        WebView old = view;
        view = null;
        screen.removeView(old);
        old.destroy();
    }

    @Override public void onBackPressed() {
        if (view != null && view.canGoBack()) view.goBack();
        else super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        if (view != null) view.onResume();
    }

    @Override protected void onPause() {
        if (view != null) view.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        close();
        super.onDestroy();
    }
}
