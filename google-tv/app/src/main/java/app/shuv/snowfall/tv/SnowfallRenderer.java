package app.shuv.snowfall.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.os.SystemClock;
import android.util.Log;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Hybrid Cycles-Raytraced 3D PBR + Real-Time OpenGL ES 3.0 Renderer for Snowfall Google TV.
 */
public final class SnowfallRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "SnowfallRenderer";
    private static final float LOGICAL_HEIGHT = 540.0f;

    private final Context appContext;
    private final SnowfallPrefs prefs;
    private final SnowSimulation sim;

    private final PrimBuffer outdoorPrims = new PrimBuffer(9500);
    private final PrimBuffer foregroundPrims = new PrimBuffer(1024);
    private final PrimBuffer staticGarlandPrims = new PrimBuffer(4096);

    private final double[] outRect = new double[4];
    private int vpWidth = 1920;
    private int vpHeight = 1080;
    private float logicalW = 960.0f;
    private float logicalH = LOGICAL_HEIGHT;
    private float pixelScale = 2.0f;

    private int outdoorBgProg;
    private int cyclesRoomProg;
    private int fireQuadProg;
    private int primProg;
    private int bankProg;

    private int emptyVao;
    private int dynPrimVao;
    private int dynPrimVbo;
    private int dynPrimVboCapBytes;

    private int staticGarlandVao;
    private int staticGarlandVbo;
    private int staticGarlandCount;
    private int cachedGarlandScene = -1;
    private int cachedGarlandW = -1;

    // Cycles-raytraced 3D PBR 1080p textures
    private int texYuleBase;
    private int texYuleFireGi;
    private int texBayBase;
    private int texBayFireGi;
    private int texAuroraValley;

    private long lastFrameNs;
    private long lastClearSeq;
    private long lastSantaSeq;
    private long lastPartySeq;

    // Uniform locations
    private int uOutValley, uOutSize, uOutTime, uOutScene;
    private int uRmBase, uRmFireGi, uRmFireGain, uRmCandleGain;
    private int uFqRect, uFqTime, uFqFireLevel;
    private int uPrLogicalSize, uPrScale;
    private int uBkLogicalSize, uBkScale, uBkRect, uBkParams;

    public SnowfallRenderer(Context context, SnowfallPrefs prefs) {
        this.appContext = context.getApplicationContext();
        this.prefs = prefs;
        SnowfallPrefs.State s = prefs.get();
        this.lastClearSeq = s.clearSeq;
        this.lastSantaSeq = s.santaSeq;
        this.lastPartySeq = s.partySeq;
        this.sim = new SnowSimulation(960.0, LOGICAL_HEIGHT, System.currentTimeMillis());
        for (int i = 0; i < 6; i++) {
            this.sim.step(0.05, s);
        }
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        outdoorBgProg = linkProgram(GlShaders.VS_FULLSCREEN, GlShaders.FS_OUTDOOR_BG);
        cyclesRoomProg = linkProgram(GlShaders.VS_FULLSCREEN, GlShaders.FS_CYCLES_ROOM);
        fireQuadProg = linkProgram(GlShaders.VS_FIRE_QUAD, GlShaders.FS_FIRE_QUAD);
        primProg = linkProgram(GlShaders.VS_PRIM, GlShaders.FS_PRIM);
        bankProg = linkProgram(GlShaders.VS_BANK, GlShaders.FS_BANK);

        uOutValley = GLES30.glGetUniformLocation(outdoorBgProg, "uValley");
        uOutSize = GLES30.glGetUniformLocation(outdoorBgProg, "uSize");
        uOutTime = GLES30.glGetUniformLocation(outdoorBgProg, "uTime");
        uOutScene = GLES30.glGetUniformLocation(outdoorBgProg, "uScene");

        uRmBase = GLES30.glGetUniformLocation(cyclesRoomProg, "uRoomBase");
        uRmFireGi = GLES30.glGetUniformLocation(cyclesRoomProg, "uRoomFireGi");
        uRmFireGain = GLES30.glGetUniformLocation(cyclesRoomProg, "uFireGain");
        uRmCandleGain = GLES30.glGetUniformLocation(cyclesRoomProg, "uCandleGain");

        uFqRect = GLES30.glGetUniformLocation(fireQuadProg, "uFireRect");
        uFqTime = GLES30.glGetUniformLocation(fireQuadProg, "uTime");
        uFqFireLevel = GLES30.glGetUniformLocation(fireQuadProg, "uFireLevel");

        uPrLogicalSize = GLES30.glGetUniformLocation(primProg, "uLogicalSize");
        uPrScale = GLES30.glGetUniformLocation(primProg, "uScale");

        uBkLogicalSize = GLES30.glGetUniformLocation(bankProg, "uLogicalSize");
        uBkScale = GLES30.glGetUniformLocation(bankProg, "uScale");
        uBkRect = GLES30.glGetUniformLocation(bankProg, "uBankRect");
        uBkParams = GLES30.glGetUniformLocation(bankProg, "uBankParams");

        int[] vaos = new int[3];
        GLES30.glGenVertexArrays(3, vaos, 0);
        emptyVao = vaos[0];
        dynPrimVao = vaos[1];
        staticGarlandVao = vaos[2];

        int[] vbos = new int[2];
        GLES30.glGenBuffers(2, vbos, 0);
        dynPrimVbo = vbos[0];
        staticGarlandVbo = vbos[1];
        dynPrimVboCapBytes = 0;

        setupPrimVao(dynPrimVao, dynPrimVbo);
        setupPrimVao(staticGarlandVao, staticGarlandVbo);

        int[] texs = new int[5];
        GLES30.glGenTextures(5, texs, 0);
        texYuleBase = texs[0];
        texYuleFireGi = texs[1];
        texBayBase = texs[2];
        texBayFireGi = texs[3];
        texAuroraValley = texs[4];

        loadDrawableTexture(texYuleBase, R.drawable.yule_base, true);
        loadDrawableTexture(texYuleFireGi, R.drawable.yule_fire_gi, false);
        loadDrawableTexture(texBayBase, R.drawable.bay_base, true);
        loadDrawableTexture(texBayFireGi, R.drawable.bay_fire_gi, false);
        loadDrawableTexture(texAuroraValley, R.drawable.aurora_valley, true);

        cachedGarlandScene = -1;
        cachedGarlandW = -1;
        lastFrameNs = SystemClock.elapsedRealtimeNanos();
    }

    private void loadDrawableTexture(int texId, int resId, boolean premultipliedAlpha) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inScaled = false;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        opts.inPremultiplied = premultipliedAlpha;
        Bitmap bmp = BitmapFactory.decodeResource(appContext.getResources(), resId, opts);
        if (bmp == null) return;
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        bmp.recycle();
    }

    private static void setupPrimVao(int vao, int vbo) {
        GLES30.glBindVertexArray(vao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        int stride = PrimBuffer.BYTES_PER_PRIM;
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, stride, 0);
        GLES30.glVertexAttribDivisor(0, 1);

        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 16);
        GLES30.glVertexAttribDivisor(1, 1);

        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 32);
        GLES30.glVertexAttribDivisor(2, 1);
        GLES30.glBindVertexArray(0);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        vpWidth = Math.max(1, width);
        vpHeight = Math.max(1, height);
        GLES30.glViewport(0, 0, vpWidth, vpHeight);
        logicalH = LOGICAL_HEIGHT;
        logicalW = LOGICAL_HEIGHT * ((float) vpWidth / (float) vpHeight);
        pixelScale = (float) vpHeight / LOGICAL_HEIGHT;
        sim.resize(logicalW, logicalH);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        SnowfallPrefs.State opt = prefs.get();

        if (opt.potato) {
            SystemClock.sleep(46);
        }

        long nowNs = SystemClock.elapsedRealtimeNanos();
        double dt = (nowNs - lastFrameNs) * 1e-9;
        lastFrameNs = nowNs;
        if (dt < 0.0 || dt > 0.25) dt = 0.0167;

        if (opt.clearSeq != lastClearSeq) {
            sim.clearDrifts();
            lastClearSeq = opt.clearSeq;
        }
        if (opt.santaSeq != lastSantaSeq) {
            sim.sendSleighNow();
            lastSantaSeq = opt.santaSeq;
        }
        if (opt.partySeq != lastPartySeq) {
            sim.startPartyNow();
            lastPartySeq = opt.partySeq;
        }

        sim.step(dt, opt);

        if (opt.garland && (cachedGarlandScene != opt.scene || cachedGarlandW != Math.round(logicalW))) {
            rebuildStaticGarland(opt.scene);
            cachedGarlandScene = opt.scene;
            cachedGarlandW = Math.round(logicalW);
        }

        float t = GlShaders.shaderSeconds(sim.time);

        // ---------------------------------------------------------------------
        // Pass 1: Live 4-Curtain Aurora Sky & Cycles 3D Alpine Mountain Valley
        // ---------------------------------------------------------------------
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST);
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        GLES30.glUseProgram(outdoorBgProg);
        GLES30.glUniform2f(uOutSize, vpWidth, vpHeight);
        GLES30.glUniform1f(uOutTime, t);
        GLES30.glUniform1i(uOutScene, opt.scene);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texAuroraValley);
        GLES30.glUniform1i(uOutValley, 0);
        GLES30.glBindVertexArray(emptyVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);

        // Premultiplied alpha blending for all subsequent passes
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA);

        // ---------------------------------------------------------------------
        // Pass 2: Outdoor Snowflakes, Santa + 6 Tricks, Parade & Snowdrift
        //         (Scissor-clipped to window in Scenes 0 & 1 so they stay outside!)
        // ---------------------------------------------------------------------
        sim.getOutdoorRect(opt.scene, outRect);
        if (opt.scene == 0 || opt.scene == 1) {
            int sx = Math.max(0, (int) Math.floor(outRect[0] * pixelScale));
            int sw = Math.max(1, (int) Math.ceil((outRect[2] - outRect[0]) * pixelScale));
            int sy = Math.max(0, vpHeight - (int) Math.ceil(outRect[3] * pixelScale));
            int sh = Math.max(1, (int) Math.ceil((outRect[3] - outRect[1]) * pixelScale));
            GLES30.glEnable(GLES30.GL_SCISSOR_TEST);
            GLES30.glScissor(sx, sy, sw, sh);
        }

        outdoorPrims.clear();
        sim.emitOutdoorPrimitives(outdoorPrims, opt);
        drawPrimBuffer(outdoorPrims);

        double outH = outRect[3] - outRect[1];
        float bankAmp = (float) sim.groundAmplitude(outH);
        if (bankAmp > 0.15f && opt.scene != 2) {
            // Scene 2 already has full 3D Cycles snow hills to the bottom edge
            GLES30.glUseProgram(bankProg);
            GLES30.glUniform2f(uBkLogicalSize, logicalW, logicalH);
            GLES30.glUniform1f(uBkScale, pixelScale);
            GLES30.glUniform4f(uBkRect, (float) outRect[0], (float) outRect[2], (float) outRect[3], bankAmp + 2.0f);
            GLES30.glUniform4f(uBkParams, 0.0f, bankAmp, (float) sim.windPhase, 0.0f);
            GLES30.glBindVertexArray(emptyVao);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        }

        GLES30.glDisable(GLES30.GL_SCISSOR_TEST);

        // ---------------------------------------------------------------------
        // Pass 3: Cycles 3D Raytraced Cabin Hearth + Real-Time Dynamic Fire GI!
        //         (Naturally occludes outdoor snow behind 3D window muntins & mug!)
        // ---------------------------------------------------------------------
        if (opt.scene == 0 || opt.scene == 1) {
            float baseLevel = (opt.fireLevel == 0) ? 0.24f : (0.38f + 0.24f * opt.fireLevel);
            float flicker = 0.84f
                + 0.10f * (float) Math.sin(sim.time * 4.3)
                + 0.06f * (float) Math.sin(sim.time * 9.1 + 1.2)
                + 0.04f * (float) Math.cos(sim.time * 14.3);
            float fireGain = baseLevel * flicker;
            float candleGain = 0.97f + 0.03f * (float) Math.sin(sim.time * 6.4 + 0.7);

            GLES30.glUseProgram(cyclesRoomProg);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, opt.scene == 0 ? texYuleBase : texBayBase);
            GLES30.glUniform1i(uRmBase, 0);

            GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, opt.scene == 0 ? texYuleFireGi : texBayFireGi);
            GLES30.glUniform1i(uRmFireGi, 1);

            GLES30.glUniform1f(uRmFireGain, fireGain);
            GLES30.glUniform1f(uRmCandleGain, candleGain);
            GLES30.glBindVertexArray(emptyVao);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);

            // -----------------------------------------------------------------
            // Pass 4: Curling Multi-Tongue Volumetric Flames over 3D Logs
            // -----------------------------------------------------------------
            GLES30.glUseProgram(fireQuadProg);
            if (opt.scene == 0) {
                GLES30.glUniform4f(uFqRect, 0.264f, 0.500f, 0.474f, 0.888f);
            } else {
                GLES30.glUniform4f(uFqRect, 0.030f, 0.695f, 0.242f, 0.985f);
            }
            GLES30.glUniform1f(uFqTime, t);
            GLES30.glUniform1f(uFqFireLevel, (float) opt.fireLevel);
            GLES30.glBindVertexArray(emptyVao);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        }

        // ---------------------------------------------------------------------
        // Pass 5: Garland Boughs (Scenes 2/3) + Volumetric C9 Bulbs + Hearth Sparks
        // ---------------------------------------------------------------------
        if (opt.garland && staticGarlandCount > 0) {
            GLES30.glUseProgram(primProg);
            GLES30.glUniform2f(uPrLogicalSize, logicalW, logicalH);
            GLES30.glUniform1f(uPrScale, pixelScale);
            GLES30.glBindVertexArray(staticGarlandVao);
            GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, staticGarlandCount);
        }

        foregroundPrims.clear();
        sim.emitForegroundPrimitives(foregroundPrims, opt);
        drawPrimBuffer(foregroundPrims);

        GLES30.glBindVertexArray(0);
    }

    private void rebuildStaticGarland(int scene) {
        staticGarlandPrims.clear();
        SnowSimulation.emitStaticGarlandForScene(staticGarlandPrims, logicalW, logicalH, scene);
        staticGarlandCount = staticGarlandPrims.count();
        if (staticGarlandCount > 0) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, staticGarlandVbo);
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                staticGarlandCount * PrimBuffer.BYTES_PER_PRIM,
                staticGarlandPrims.toNativeBuffer(),
                GLES30.GL_STATIC_DRAW
            );
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
        }
    }

    private void drawPrimBuffer(PrimBuffer buf) {
        int n = buf.count();
        if (n <= 0) return;
        int bytes = n * PrimBuffer.BYTES_PER_PRIM;
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, dynPrimVbo);
        if (bytes > dynPrimVboCapBytes) {
            dynPrimVboCapBytes = Math.max(bytes, dynPrimVboCapBytes * 2);
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, dynPrimVboCapBytes, null, GLES30.GL_DYNAMIC_DRAW);
        }
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, bytes, buf.toNativeBuffer());

        GLES30.glUseProgram(primProg);
        GLES30.glUniform2f(uPrLogicalSize, logicalW, logicalH);
        GLES30.glUniform1f(uPrScale, pixelScale);
        GLES30.glBindVertexArray(dynPrimVao);
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, n);
    }

    private static int compileShader(int type, String src) {
        int s = GLES30.glCreateShader(type);
        GLES30.glShaderSource(s, src);
        GLES30.glCompileShader(s);
        int[] status = new int[1];
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES30.glGetShaderInfoLog(s);
            GLES30.glDeleteShader(s);
            Log.e(TAG, "Shader compile error: " + log);
            throw new RuntimeException("GLSL compile error: " + log);
        }
        return s;
    }

    private static int linkProgram(String vsSrc, String fsSrc) {
        int vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc);
        int fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc);
        int prog = GLES30.glCreateProgram();
        GLES30.glAttachShader(prog, vs);
        GLES30.glAttachShader(prog, fs);
        GLES30.glLinkProgram(prog);
        GLES30.glDeleteShader(vs);
        GLES30.glDeleteShader(fs);
        int[] status = new int[1];
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES30.glGetProgramInfoLog(prog);
            GLES30.glDeleteProgram(prog);
            Log.e(TAG, "Program link error: " + log);
            throw new RuntimeException("GLSL link error: " + log);
        }
        return prog;
    }
}
