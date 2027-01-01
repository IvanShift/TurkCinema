package app.turkcinema;

import android.graphics.Bitmap;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

/** Replace WebView's stretched placeholder for a video without a poster. Dialogs and pop-ups stay refused. */
final class PlayerChrome extends WebChromeClient {
    private final Bitmap poster = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);

    @Override public Bitmap getDefaultVideoPoster() { return poster; }

    private static boolean refuse(JsResult result) {
        result.cancel();
        return true;
    }

    @Override public boolean onJsAlert(WebView view, String url, String text, JsResult result) { return refuse(result); }
    @Override public boolean onJsConfirm(WebView view, String url, String text, JsResult result) { return refuse(result); }
    @Override public boolean onJsPrompt(WebView view, String url, String text, String value, JsPromptResult result) {
        return refuse(result);
    }

    /** A page may ask to stay open. The viewer has already left it. */
    @Override public boolean onJsBeforeUnload(WebView view, String url, String text, JsResult result) {
        result.confirm();
        return true;
    }
}
