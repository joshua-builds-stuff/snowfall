package app.shuv.snowfall.tv;

import android.opengl.GLSurfaceView;
import android.service.dreams.DreamService;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Android TV / Google TV System Ambient Screensaver (Daydream) integration.
 * Uses the exact user settings configured in the Snowfall Google TV app!
 */
public final class SnowfallDreamService extends DreamService {

    private GLSurfaceView glView;
    private TvHudOverlay hudOverlay;
    private HolidayAudioEngine audioEngine;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(true);
        setFullscreen(true);
        setScreenBright(true);

        SnowfallPrefs prefs = new SnowfallPrefs(this);
        audioEngine = new HolidayAudioEngine(prefs);

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(3);
        glView.setEGLConfigChooser(8, 8, 8, 8, 0, 0);
        glView.setRenderer(new SnowfallRenderer(this, prefs));
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        hudOverlay = new TvHudOverlay(this, prefs, audioEngine, true, this::finish);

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
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (glView != null) {
            glView.onResume();
        }
        if (audioEngine != null) {
            audioEngine.start();
        }
    }

    @Override
    public void onDreamingStopped() {
        if (audioEngine != null) {
            audioEngine.stop();
        }
        if (glView != null) {
            glView.onPause();
        }
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        if (audioEngine != null) {
            audioEngine.stop();
        }
        super.onDetachedFromWindow();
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
}
