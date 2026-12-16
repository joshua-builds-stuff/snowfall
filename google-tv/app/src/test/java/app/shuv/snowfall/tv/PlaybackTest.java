package app.shuv.snowfall.tv;

import android.view.KeyEvent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PlaybackTest {
    @Test public void shaderInputsStayDefined() {
        Pattern edges = Pattern.compile("smoothstep\\(([0-9.-]+), ([0-9.-]+),");
        for (String text : new String[] { GlShaders.FS_OUTDOOR_BG, GlShaders.FS_FIRE_QUAD, GlShaders.FS_PRIM }) {
            Matcher matcher = edges.matcher(text);
            while (matcher.find()) {
                assertTrue(matcher.group(), Double.parseDouble(matcher.group(1)) < Double.parseDouble(matcher.group(2)));
            }
            for (String line : text.split("\\n")) {
                if (line.contains("pow(")) assertTrue(line, line.contains("pow(clamp("));
            }
        }
        assertEquals(0.125f, GlShaders.shaderSeconds(48 * 3600.0 + 0.125), 0.0001f);
        assertTrue(GlShaders.shaderSeconds(172800 + 1.0 / 60) > GlShaders.shaderSeconds(172800));
    }

    @Test public void heldSelectDoesNotOverwriteTheActivePreset() {
        assertTrue(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_DPAD_CENTER, true, 0));
        assertTrue(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_ENTER, true, 0));
        assertTrue(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_MENU, false, 0));
        assertTrue(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_DPAD_RIGHT, true, 19));
        assertTrue(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, false, 0));
        assertFalse(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_DPAD_DOWN, true, 0));
        assertFalse(TvHudOverlay.ignoreRepeat(KeyEvent.KEYCODE_DPAD_RIGHT, true, 7));
        assertTrue(TvHudOverlay.isVolumeKey(KeyEvent.KEYCODE_VOLUME_MUTE));
        assertTrue(TvHudOverlay.isVolumeKey(KeyEvent.KEYCODE_VOLUME_UP));
        assertFalse(TvHudOverlay.isVolumeKey(KeyEvent.KEYCODE_BACK));
    }

    @Test public void audioLimiterIsContinuousAndBounded() {
        float prev = HolidayAudioEngine.softClip(-2f);
        for (int i = -19999; i <= 20000; i++) {
            float y = HolidayAudioEngine.softClip(i / 10000f);
            assertTrue(Math.abs(y) < 0.9f);
            assertTrue(y >= prev - 0.000001f);
            assertTrue(Math.abs(y - prev) < 0.00011f);
            prev = y;
        }
    }

    @Test public void sceneChangesPreserveExplicitSilenceAndMediaCommandsAreIdempotent() {
        SnowfallPrefs prefs = new SnowfallPrefs();
        prefs.applyVibePreset(4);
        assertEquals(0, prefs.stepScene(-1).fireCrackle);
        HolidayAudioEngine audio = new HolidayAudioEngine(prefs);
        audio.setMusicPaused(true);
        audio.setMusicPaused(true);
        assertTrue(audio.isMusicPausedByMediaKey());
        audio.setMusicPaused(false);
        audio.setMusicPaused(false);
        assertFalse(audio.isMusicPausedByMediaKey());
    }
}
