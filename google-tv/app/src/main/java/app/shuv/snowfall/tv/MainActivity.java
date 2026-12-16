package app.shuv.snowfall.tv;

import android.app.Activity;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Main Google TV Leanback & Mobile Activity for Snowfall · Yule Log & Winter Scenes.
 */
public final class MainActivity extends Activity {

    private GLSurfaceView glView;
    private TvHudOverlay hudOverlay;
    private HolidayAudioEngine audioEngine;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        SnowfallPrefs prefs = new SnowfallPrefs(this);
        audioEngine = new HolidayAudioEngine(prefs);

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(3);
        glView.setEGLConfigChooser(8, 8, 8, 8, 0, 0);
        glView.setPreserveEGLContextOnPause(true);
        glView.setRenderer(new SnowfallRenderer(this, prefs));
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        hudOverlay = new TvHudOverlay(this, prefs, audioEngine, false, null);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff050b18);
        root.addView(glView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));
        root.addView(hudOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(root);
        hideSystemBars();
        hudOverlay.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (glView != null) {
            glView.onResume();
        }
        if (audioEngine != null) {
            audioEngine.start();
        }
        if (hudOverlay != null) {
            hudOverlay.requestFocus();
        }
    }

    @Override
    protected void onPause() {
        if (audioEngine != null) {
            audioEngine.stop();
        }
        if (glView != null) {
            glView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (audioEngine != null) {
            audioEngine.stop();
        }
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && hudOverlay != null) {
            if (hudOverlay.handleKeyDown(event.getKeyCode(), event)) {
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        View decor = getWindow() != null ? getWindow().peekDecorView() : null;
        if (decor == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
        }
    }
}
