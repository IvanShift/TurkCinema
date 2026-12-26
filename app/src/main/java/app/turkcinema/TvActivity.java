package app.turkcinema;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.View;

/** Shared locale, display and application services for all TV screens. */
abstract class TvActivity extends Activity {
    TvUi ui;
    CinemaApp app;
    Library library;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Library.localized(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        app = (CinemaApp) getApplication();
        library = new Library(this);
        ui = new TvUi(this);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
}
