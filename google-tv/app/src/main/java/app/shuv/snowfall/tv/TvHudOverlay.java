package app.shuv.snowfall.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 10-foot Google TV HUD Overlay:
 * - Subtle fireside/winter clock & date
 * - Soft auto-fading toast pill for quick D-pad shortcuts & carol changes
 * - Frosted dark-glass Fireside Control Drawer for full D-pad remote customization
 */
public final class TvHudOverlay extends View {

    private static final long DRAWER_AUTO_HIDE_MS = 14_000L;
    private static final long TOAST_DURATION_MS = 3_200L;
    private static final long WELCOME_HINT_MS = 6_500L;

    private static final int ITEM_COUNT = 20;

    private final SnowfallPrefs prefs;
    private final HolidayAudioEngine audio;
    private final boolean dreamMode;
    private final Runnable onDismissDream;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean drawerOpen = false;
    private int selectedRow = 0;
    private int scrollTopRow = 0;
    private int currentVibeIdx = 0;

    private long drawerLastInputMs = 0L;
    private final long launchedAtMs = SystemClock.uptimeMillis();

    private String toastTitle = "";
    private String toastSub = "";
    private long toastUntilMs = 0L;

    private final SimpleDateFormat fmt12 = new SimpleDateFormat("h:mm a", Locale.getDefault());
    private final SimpleDateFormat fmt24 = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat fmtDate = new SimpleDateFormat("EEEE, MMMM d", Locale.getDefault());

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) return;
            long now = SystemClock.uptimeMillis();
            if (drawerOpen && now - drawerLastInputMs > DRAWER_AUTO_HIDE_MS) {
                drawerOpen = false;
            }
            invalidate();
            long nextDelay = (drawerOpen || now < toastUntilMs || now - launchedAtMs < WELCOME_HINT_MS + 1000L)
                ? 50L
                : 15_000L;
            handler.postDelayed(this, nextDelay);
        }
    };

    public TvHudOverlay(
        Context context,
        SnowfallPrefs prefs,
        HolidayAudioEngine audio,
        boolean dreamMode,
        Runnable onDismissDream
    ) {
        super(context);
        this.prefs = prefs;
        this.audio = audio;
        this.dreamMode = dreamMode;
        this.onDismissDream = onDismissDream;

        setFocusable(true);
        setFocusableInTouchMode(true);

        if (audio != null) {
            audio.setTrackListener(carolTitle -> handler.post(() -> {
                SnowfallPrefs.State s = prefs.get();
                if (s.musicStyle < 3 && s.musicVolume > 0 && !audio.isMusicPausedByMediaKey()) {
                    showToast("♪  " + carolTitle, SnowfallPrefs.MUSIC_STYLE_NAMES[s.musicStyle]);
                }
            }));
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.removeCallbacks(tickRunnable);
        handler.post(tickRunnable);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    public boolean isDrawerOpen() {
        return drawerOpen;
    }

    public void showToast(String title, String subtitle) {
        this.toastTitle = title != null ? title : "";
        this.toastSub = subtitle != null ? subtitle : "";
        this.toastUntilMs = SystemClock.uptimeMillis() + TOAST_DURATION_MS;
        wakeTicker();
    }

    private void wakeTicker() {
        handler.removeCallbacks(tickRunnable);
        handler.post(tickRunnable);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) performClick();
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (dreamMode && onDismissDream != null) {
            onDismissDream.run();
            return true;
        }
        drawerOpen = !drawerOpen;
        drawerLastInputMs = SystemClock.uptimeMillis();
        wakeTicker();
        return true;
    }

    static boolean isVolumeKey(int key) {
        return key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN
                || key == KeyEvent.KEYCODE_VOLUME_MUTE;
    }

    static boolean ignoreRepeat(int key, boolean drawer, int row) {
        return switch (key) {
            case KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT -> true;
            case KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT ->
                    drawer && (row == 0 || row == 6 || (row >= 11 && row != 18));
            default -> false;
        };
    }

    public boolean handleKeyDown(int keyCode, KeyEvent event) {
        if (isVolumeKey(keyCode)) return false;
        if (dreamMode) {
            if (SystemClock.uptimeMillis() - launchedAtMs > 350L && onDismissDream != null) {
                onDismissDream.run();
            }
            return true;
        }

        // A held OK must not apply a preset after opening the drawer.
        if (event.getRepeatCount() > 0 && ignoreRepeat(keyCode, drawerOpen, selectedRow)) return true;

        // Media Play/Pause always controls Christmas music
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY || keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) {
            if (audio != null) {
                boolean playing = keyCode == KeyEvent.KEYCODE_MEDIA_PLAY
                        || (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && audio.isMusicPausedByMediaKey());
                audio.setMusicPaused(!playing);
                showToast(
                    playing ? "♪  Christmas Music Resumed" : "Christmas Music Paused",
                    playing ? audio.currentCarolTitle() : "Press Play/Pause to resume"
                );
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
            prefs.triggerSkipTrack();
            return true;
        }

        if (!drawerOpen) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_SETTINGS:
                    drawerOpen = true;
                    drawerLastInputMs = SystemClock.uptimeMillis();
                    wakeTicker();
                    return true;

                case KeyEvent.KEYCODE_DPAD_LEFT: {
                    SnowfallPrefs.State s = prefs.stepScene(-1);
                    showToast(SnowfallPrefs.SCENE_NAMES[s.scene], "Scene  ·  Press OK for all settings");
                    return true;
                }
                case KeyEvent.KEYCODE_DPAD_RIGHT: {
                    SnowfallPrefs.State s = prefs.stepScene(1);
                    showToast(SnowfallPrefs.SCENE_NAMES[s.scene], "Scene  ·  Press OK for all settings");
                    return true;
                }
                case KeyEvent.KEYCODE_DPAD_UP: {
                    SnowfallPrefs.State s = prefs.stepWeather(1);
                    showToast("Snow: " + SnowfallPrefs.WEATHER_NAMES[s.weather], "▲/▼ Snow  ·  ◀/▶ Scene  ·  OK Settings");
                    return true;
                }
                case KeyEvent.KEYCODE_DPAD_DOWN: {
                    SnowfallPrefs.State s = prefs.stepWeather(-1);
                    showToast("Snow: " + SnowfallPrefs.WEATHER_NAMES[s.weather], "▲/▼ Snow  ·  ◀/▶ Scene  ·  OK Settings");
                    return true;
                }
                default:
                    return false;
            }
        }

        // Drawer is open
        drawerLastInputMs = SystemClock.uptimeMillis();
        switch (keyCode) {
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_MENU:
                drawerOpen = false;
                wakeTicker();
                return true;

            case KeyEvent.KEYCODE_DPAD_UP:
                selectedRow = (selectedRow - 1 + ITEM_COUNT) % ITEM_COUNT;
                wakeTicker();
                return true;

            case KeyEvent.KEYCODE_DPAD_DOWN:
                selectedRow = (selectedRow + 1) % ITEM_COUNT;
                wakeTicker();
                return true;

            case KeyEvent.KEYCODE_DPAD_LEFT:
                adjustRow(selectedRow, -1, false);
                wakeTicker();
                return true;

            case KeyEvent.KEYCODE_DPAD_RIGHT:
                adjustRow(selectedRow, 1, false);
                wakeTicker();
                return true;

            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                adjustRow(selectedRow, 1, true);
                wakeTicker();
                return true;

            default:
                return false;
        }
    }

    private void adjustRow(int row, int delta, boolean isCenterClick) {
        if (audio != null && (row == 0 || (row >= 4 && row <= 7))) audio.setMusicPaused(false);
        switch (row) {
            case 0:
                if (!isCenterClick) currentVibeIdx = (currentVibeIdx + delta + SnowfallPrefs.VIBE_PRESET_NAMES.length) % SnowfallPrefs.VIBE_PRESET_NAMES.length;
                prefs.applyVibePreset(currentVibeIdx);
                showToast("Preset: " + SnowfallPrefs.VIBE_PRESET_NAMES[currentVibeIdx], "Applied cozy vibe");
                break;
            case 1:
                prefs.stepScene(delta);
                break;
            case 2:
                prefs.stepFireLevel(delta);
                break;
            case 3:
                prefs.stepFireCrackle(delta);
                break;
            case 4:
                prefs.stepMusicStyle(delta);
                break;
            case 5:
                prefs.stepCarol(delta);
                break;
            case 6:
                if (isCenterClick || delta > 0) {
                    prefs.triggerSkipTrack();
                }
                break;
            case 7:
                prefs.stepMusicVolume(isCenterClick && prefs.get().musicVolume == 5 ? -5 : delta);
                break;
            case 8:
                prefs.stepWindAmbience(delta);
                break;
            case 9:
                prefs.stepWeather(delta);
                break;
            case 10:
                prefs.stepLights(delta);
                break;
            case 11:
                prefs.toggleGarland();
                break;
            case 12:
                prefs.triggerSantaNow();
                showToast("Ho Ho Ho! Santa Incoming!", "Watch the sky / window");
                break;
            case 13:
                prefs.triggerPartyNow();
                showToast("Winter Dance Party!", "Penguins, Snowman & Raccoon");
                break;
            case 14:
                prefs.toggleSleigh();
                break;
            case 15:
                prefs.toggleTricks();
                break;
            case 16:
                prefs.toggleCharacters();
                break;
            case 17:
                prefs.triggerClearDrifts();
                showToast("Cleared Snow Drifts", "Fresh snowfall accumulating");
                break;
            case 18:
                prefs.stepClockMode(delta);
                break;
            case 19:
                prefs.togglePotato();
                break;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float dp = h / 540.0f; // Consistent 10-foot TV scaling across 720p, 1080p, 4K
        long now = SystemClock.uptimeMillis();
        SnowfallPrefs.State s = prefs.get();

        // 1. Subtle Ambient Clock & Date
        if (s.clockMode != 2) {
            drawAmbientClock(canvas, w, h, dp, s);
        }

        // 2. Gentle Welcome Remote Hint (first 6.5s on launch, not in DreamService)
        if (!dreamMode && !drawerOpen && now - launchedAtMs < WELCOME_HINT_MS) {
            float age = (now - launchedAtMs) / 1000f;
            float alpha = age < 0.5f ? (age / 0.5f) : (age > 5.3f ? Math.max(0f, (6.5f - age) / 1.2f) : 1f);
            drawBottomPill(
                canvas, w, h, dp, alpha,
                "Press OK for Fireside & Music Settings",
                "◀ ▶ Switch Scene (Yule Log / Cabin Window / Aurora)   ·   ▲ ▼ Snow Intensity (incl. INSANE)"
            );
        } else if (!drawerOpen && now < toastUntilMs) {
            float rem = (toastUntilMs - now) / 1000f;
            float alpha = Math.min(1f, rem / 0.6f);
            drawBottomPill(canvas, w, h, dp, alpha, toastTitle, toastSub);
        }

        // 3. Full 10-Foot Fireside Settings Drawer
        if (drawerOpen) {
            drawSettingsDrawer(canvas, w, h, dp, s);
        }
    }

    private void drawAmbientClock(Canvas canvas, int w, int h, float dp, SnowfallPrefs.State s) {
        Date nowDate = new Date();
        String timeStr = (s.clockMode == 1 ? fmt24 : fmt12).format(nowDate);
        String dateStr = fmtDate.format(nowDate);

        textPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        textPaint.setTextSize(42f * dp);
        textPaint.setShadowLayer(10f * dp, 0f, 3f * dp, 0xaa050c1a);

        float marginX = 34f * dp;
        float baseY = h - 44f * dp;

        // Place clock on bottom-left if drawer is open, otherwise bottom-right
        if (drawerOpen || s.scene == 0) {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            float rx = drawerOpen ? (w - 405f * dp) : (w - marginX);
            textPaint.setColor(0xe6fff8ec);
            canvas.drawText(timeStr, rx, baseY - 18f * dp, textPaint);

            textPaint.setTextSize(13.5f * dp);
            textPaint.setColor(0xb8ffe2b0);
            canvas.drawText(dateStr, rx, baseY + 2f * dp, textPaint);
        } else {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setColor(0xe6f2f8ff);
            canvas.drawText(timeStr, w - marginX, baseY - 18f * dp, textPaint);

            textPaint.setTextSize(13.5f * dp);
            textPaint.setColor(0xb8c8ddf8);
            canvas.drawText(dateStr, w - marginX, baseY + 2f * dp, textPaint);
        }
        textPaint.clearShadowLayer();
    }

    private void drawBottomPill(Canvas canvas, int w, int h, float dp, float alpha, String title, String sub) {
        if (alpha <= 0.01f) return;
        int aBg = Math.round(215 * alpha);
        int aBorder = Math.round(135 * alpha);
        int aTitle = Math.round(250 * alpha);
        int aSub = Math.round(195 * alpha);

        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(16f * dp);
        float tw1 = textPaint.measureText(title);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(12.5f * dp);
        float tw2 = sub.isEmpty() ? 0f : textPaint.measureText(sub);

        float boxW = Math.max(tw1, tw2) + 48f * dp;
        float boxH = sub.isEmpty() ? 42f * dp : 58f * dp;
        float left = (w - boxW) * 0.5f;
        float top = h - boxH - 28f * dp;

        rect.set(left, top, left + boxW, top + boxH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((aBg << 24) | 0x101828);
        canvas.drawRoundRect(rect, 18f * dp, 18f * dp, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * dp);
        paint.setColor((aBorder << 24) | 0xffd996);
        canvas.drawRoundRect(rect, 18f * dp, 18f * dp, paint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(15.5f * dp);
        textPaint.setColor((aTitle << 24) | 0xfff7e8);
        canvas.drawText(title, w * 0.5f, top + 24f * dp, textPaint);

        if (!sub.isEmpty()) {
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textPaint.setTextSize(12f * dp);
            textPaint.setColor((aSub << 24) | 0xffdf9e);
            canvas.drawText(sub, w * 0.5f, top + 44f * dp, textPaint);
        }
    }

    private void drawSettingsDrawer(Canvas canvas, int w, int h, float dp, SnowfallPrefs.State s) {
        float panelW = 382f * dp;
        float left = w - panelW - 18f * dp;
        float top = 18f * dp;
        float right = w - 18f * dp;
        float bottom = h - 18f * dp;

        // Frosted dark fireside glass card
        rect.set(left, top, right, bottom);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
            left, top, left, bottom,
            0xee121929, 0xf219141d, Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(rect, 20f * dp, 20f * dp, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * dp);
        paint.setColor(0x66ffdca2);
        canvas.drawRoundRect(rect, 20f * dp, 20f * dp, paint);

        // Header
        float padX = left + 22f * dp;
        float y = top + 32f * dp;
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTypeface(Typeface.create("serif", Typeface.BOLD));
        textPaint.setTextSize(22f * dp);
        textPaint.setColor(0xfffff6e6);
        canvas.drawText("Snowfall  ·  Fireside TV", padX, y, textPaint);

        y += 18f * dp;
        String nowPlaying = "◀ ▶ Adjust   ·   OK Select   ·   Back Hide";
        if (audio != null && s.musicStyle < 4 && s.musicVolume > 0) {
            if (audio.isMusicPausedByMediaKey()) nowPlaying = "Paused   ·   Adjust music to resume";
            else nowPlaying = s.musicStyle == 3 ? "♪ Winter Aurora Drone" : "♪ " + audio.currentCarolTitle();
        }
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(11.5f * dp);
        textPaint.setColor(0xd8ffd896);
        canvas.drawText(nowPlaying, padX, y, textPaint);

        y += 12f * dp;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33ffdca2);
        canvas.drawRect(padX, y, right - 22f * dp, y + 1f * dp, paint);
        y += 10f * dp;

        // Visible rows window (11 rows visible cleanly at 10-foot viewing distance)
        int visibleRows = 11;
        if (selectedRow < scrollTopRow) {
            scrollTopRow = selectedRow;
        } else if (selectedRow >= scrollTopRow + visibleRows) {
            scrollTopRow = selectedRow - visibleRows + 1;
        }

        float rowH = 37f * dp;
        for (int vis = 0; vis < visibleRows; vis++) {
            int row = scrollTopRow + vis;
            if (row >= ITEM_COUNT) break;

            boolean focused = (row == selectedRow);
            float ry = y + vis * rowH;

            if (focused) {
                rect.set(left + 12f * dp, ry + 1f * dp, right - 12f * dp, ry + rowH - 2f * dp);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x38ffcf7c);
                canvas.drawRoundRect(rect, 10f * dp, 10f * dp, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.3f * dp);
                paint.setColor(0xd8ffe0a3);
                canvas.drawRoundRect(rect, 10f * dp, 10f * dp, paint);
            }

            String label = rowLabel(row);
            String value = rowValue(row, s);
            boolean isAction = isActionRow(row);

            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTypeface(Typeface.create(focused ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            textPaint.setTextSize(13.5f * dp);
            textPaint.setColor(focused ? 0xfffffbf2 : 0xd6e5ecf8);
            canvas.drawText(label, padX, ry + 23.5f * dp, textPaint);

            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            textPaint.setTextSize(13.0f * dp);
            if (row == 9 && s.weather == 7) {
                textPaint.setColor(0xffff6e54); // Fiery highlight for INSANE mode!
            } else if (isAction) {
                textPaint.setColor(focused ? 0xffffdf8e : 0xcc9fd8ff);
            } else {
                textPaint.setColor(focused ? 0xffffdf96 : 0xc8b8cae4);
            }
            String formattedVal = isAction ? value : (focused ? ("◀ " + value + " ▶") : value);
            canvas.drawText(formattedVal, right - 22f * dp, ry + 23.5f * dp, textPaint);
        }

        // Scroll indicator footer
        float footY = bottom - 14f * dp;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(10.5f * dp);
        textPaint.setColor(0x99c9d6ea);
        String scrollHint = String.format(Locale.US, "Option %d of %d   ·   ▲ ▼ More Settings   ·   Back to Watch", selectedRow + 1, ITEM_COUNT);
        canvas.drawText(scrollHint, (left + right) * 0.5f, footY, textPaint);
    }

    private static boolean isActionRow(int row) {
        return row == 6 || row == 12 || row == 13 || row == 17;
    }

    private static String rowLabel(int row) {
        switch (row) {
            case 0: return "Quick Vibe";
            case 1: return "Scene";
            case 2: return "Fireplace Flames";
            case 3: return "Fire Crackle";
            case 4: return "Christmas Music";
            case 5: return "Carol Song";
            case 6: return "Next Carol";
            case 7: return "Music Volume";
            case 8: return "Winter Wind";
            case 9: return "Snow Style";
            case 10: return "Christmas Lights";
            case 11: return "Evergreen Garland";
            case 12: return "Santa Flyby";
            case 13: return "Winter Visitors";
            case 14: return "Auto Santa Sleigh";
            case 15: return "Santa Tricks (6x)";
            case 16: return "Auto Characters";
            case 17: return "Snow Drifts";
            case 18: return "Clock Overlay";
            case 19: return "Eco / Potato Mode";
            default: return "";
        }
    }

    private String rowValue(int row, SnowfallPrefs.State s) {
        switch (row) {
            case 0: return SnowfallPrefs.VIBE_PRESET_NAMES[currentVibeIdx];
            case 1: return SnowfallPrefs.SCENE_NAMES[s.scene];
            case 2: return SnowfallPrefs.FIRE_LEVEL_NAMES[s.fireLevel];
            case 3: return SnowfallPrefs.CRACKLE_NAMES[s.fireCrackle];
            case 4: return SnowfallPrefs.MUSIC_STYLE_NAMES[s.musicStyle];
            case 5: return SnowfallPrefs.CAROL_NAMES[s.carolSelection];
            case 6: return "Skip Song ⏭";
            case 7: return (s.musicVolume * 20) + "%";
            case 8: return SnowfallPrefs.WIND_NAMES[s.windAmbience];
            case 9: return SnowfallPrefs.WEATHER_NAMES[s.weather];
            case 10: return SnowfallPrefs.LIGHT_NAMES[s.lights];
            case 11: return s.garland ? "On" : "Off";
            case 12: return "Send Santa Now 🎅";
            case 13: return "Dance Party Now 🐧";
            case 14: return s.sleigh ? "On" : "Off";
            case 15: return s.tricks ? "On" : "Off";
            case 16: return s.characters ? "On" : "Off";
            case 17: return "Clear Now";
            case 18: return SnowfallPrefs.CLOCK_NAMES[s.clockMode];
            case 19: return s.potato ? "On (reduced effects)" : "Off";
            default: return "";
        }
    }
}
