package app.turkcinema;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

/** Shared locale, display and application services for all TV screens. */
abstract class TvActivity extends Activity {
    TvUi ui;
    CinemaApp app;
    Library library;
    private InputMode mode;
    private boolean touch;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Library.localized(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        app = (CinemaApp) getApplication();
        library = new Library(this);
        mode = library.inputMode();
        touch = mode.touch(app.pointerInput);
        ui = new TvUi(this);
    }

    final boolean touchMode() { return touch; }

    @Override protected void onStart() {
        super.onStart();
        app.updateSchedule.started();
    }

    @Override protected void onStop() {
        app.updateSchedule.stopped(isChangingConfigurations());
        super.onStop();
        // Watching, unstarring or muting a show here can outdate its card on the TV home screen.
        PlayNext.sync(app);
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        EpisodeAlertMenu.permissionResult(this, request);
    }

    protected void onInputModeChanged() {}
    protected void onPointerDown() {}

    private void usePointer(boolean pointer) {
        app.pointerInput = pointer;
        boolean next = mode.touch(pointer);
        if (next == touch) return;
        touch = next;
        onInputModeChanged();
    }

    @Override protected void onResume() {
        super.onResume();
        usePointer(app.pointerInput);
    }

    @Override public final boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            usePointer(true);
            onPointerDown();
        }
        return super.dispatchTouchEvent(event);
    }

    @Override public final boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN && RemoteKeys.isNavigation(code)) {
            usePointer(false);
        }
        return handleKeyEvent(event);
    }

    protected boolean handleKeyEvent(KeyEvent event) { return super.dispatchKeyEvent(event); }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }
}
