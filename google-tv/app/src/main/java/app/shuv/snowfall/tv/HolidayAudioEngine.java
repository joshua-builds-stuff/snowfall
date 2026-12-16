package app.shuv.snowfall.tv;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * Self-contained 44.1 kHz Stereo DSP Holiday Audio Engine:
 * - Multi-timbral calm Christmas synthesizer (Felt Piano & Strings, Celesta & Music Box,
 *   Cozy Harp & Pad, Winter Aurora Drone)
 * - 8 polyphonic public-domain Christmas carol arrangements with bass + rolled chords + melody
 * - True stereo warm cabin hall reverb (4 damped comb filters + 2 stereo allpass diffusers)
 * - Organic stereo Yule Log fireplace crackling (hearth rumble, flame draft, wood snaps & sizzles)
 * - Optional winter snow-wind ambience that responds to Blizzard / INSANE whiteout modes
 */
public final class HolidayAudioEngine {

    public static final int SAMPLE_RATE = 44100;
    private static final int BLOCK_FRAMES = 1024;
    private static final int MAX_VOICES = 14;

    public interface TrackListener {
        void onCarolChanged(String carolTitle);
    }

    private static final class NoteEvent {
        final double beatStart;
        final double durationBeats;
        final int midiNote;
        final float velocity;
        final boolean isPad;

        NoteEvent(double beatStart, double durationBeats, int midiNote, float velocity, boolean isPad) {
            this.beatStart = beatStart;
            this.durationBeats = durationBeats;
            this.midiNote = midiNote;
            this.velocity = velocity;
            this.isPad = isPad;
        }
    }

    private static final class CarolScore {
        final String title;
        final double bpm;
        final double totalBeats;
        final NoteEvent[] events;

        CarolScore(String title, double bpm, double totalBeats, NoteEvent[] events) {
            this.title = title;
            this.bpm = bpm;
            this.totalBeats = totalBeats;
            this.events = events;
        }
    }

    private static final class Voice {
        boolean active;
        boolean isPad;
        double phase1;
        double phase2;
        double phase3;
        double freq;
        float velocity;
        int fadeSamples;
        double ageSec;
        double holdSec;
        float lpState;
        float panL;
        float panR;
    }

    // Stereo Schroeder/Moorer damped hall reverb
    private static final class StereoReverb {
        private final float[][] combL;
        private final float[][] combR;
        private final int[] combIdxL = new int[4];
        private final int[] combIdxR = new int[4];
        private final float[] dampL = new float[4];
        private final float[] dampR = new float[4];

        private final float[][] apL;
        private final float[][] apR;
        private final int[] apIdxL = new int[2];
        private final int[] apIdxR = new int[2];

        StereoReverb() {
            int[] cLen = {1557, 1617, 1491, 1422};
            combL = new float[4][];
            combR = new float[4][];
            for (int i = 0; i < 4; i++) {
                combL[i] = new float[cLen[i]];
                combR[i] = new float[cLen[i] + 23];
            }
            int[] aLen = {225, 556};
            apL = new float[2][];
            apR = new float[2][];
            for (int i = 0; i < 2; i++) {
                apL[i] = new float[aLen[i]];
                apR[i] = new float[aLen[i] + 19];
            }
        }

        void process(float inL, float inR, float[] outLR) {
            float sumL = 0f;
            float sumR = 0f;
            final float feedback = 0.82f;
            final float damp = 0.36f;
            final float dampInv = 1f - damp;

            for (int i = 0; i < 4; i++) {
                float[] bL = combL[i];
                int idxL = combIdxL[i];
                float outL = bL[idxL];
                dampL[i] = outL * dampInv + dampL[i] * damp;
                bL[idxL] = inL + dampL[i] * feedback;
                if (++idxL >= bL.length) idxL = 0;
                combIdxL[i] = idxL;
                sumL += outL;

                float[] bR = combR[i];
                int idxR = combIdxR[i];
                float outR = bR[idxR];
                dampR[i] = outR * dampInv + dampR[i] * damp;
                bR[idxR] = inR + dampR[i] * feedback;
                if (++idxR >= bR.length) idxR = 0;
                combIdxR[i] = idxR;
                sumR += outR;
            }

            float yL = sumL * 0.22f;
            float yR = sumR * 0.22f;
            final float apGain = 0.5f;

            for (int i = 0; i < 2; i++) {
                float[] aL = apL[i];
                int iL = apIdxL[i];
                float bufL = aL[iL];
                float nextL = yL + bufL * apGain;
                aL[iL] = nextL;
                yL = bufL - nextL * apGain;
                if (++iL >= aL.length) iL = 0;
                apIdxL[i] = iL;

                float[] aR = apR[i];
                int iR = apIdxR[i];
                float bufR = aR[iR];
                float nextR = yR + bufR * apGain;
                aR[iR] = nextR;
                yR = bufR - nextR * apGain;
                if (++iR >= aR.length) iR = 0;
                apIdxR[i] = iR;
            }

            outLR[0] = yL;
            outLR[1] = yR;
        }
    }

    private final SnowfallPrefs prefs;
    private final CarolScore[] carols;
    private final Voice[] voices = new Voice[MAX_VOICES];
    private final StereoReverb reverb = new StereoReverb();
    private final float[] revOut = new float[2];

    private volatile boolean musicPausedByMediaKey;
    private volatile Thread audioThread;
    private volatile TrackListener trackListener;

    // Sequencer state
    private volatile int currentCarolIdx = 0;
    private int nextEventIdx = 0;
    private double currentBeat = 0.0;
    private long lastSkipSeq = 0L;
    private int lastCarolSelection = -1;
    private int lastMusicStyle = -1;
    private double droneTimer = 0.0;
    private int droneChordIdx = 0;

    // Fireplace & Wind DSP state
    private long noiseSeed = 0x517cc1b727220a95L;
    private float hearthBrownL = 0f;
    private float hearthBrownR = 0f;
    private float flameDraftLp = 0f;
    private float popEnv1 = 0f, popPhase1 = 0f, popFreq1 = 900f, popPan1 = 0.5f;
    private float popEnv2 = 0f, popPhase2 = 0f, popFreq2 = 1600f, popPan2 = 0.5f;
    private float sizzleEnv = 0f, sizzleLp = 0f;
    private float windBp1 = 0f, windLp1 = 0f;
    private float windBp2 = 0f, windLp2 = 0f;
    private double dspTime = 0.0;

    // Smooth gain followers to eliminate any volume-step zipper noise
    private float smoothMusicGain = 0f;
    private float smoothFireGain = 0f;
    private float smoothWindGain = 0f;

    public HolidayAudioEngine(SnowfallPrefs prefs) {
        this.prefs = prefs;
        for (int i = 0; i < MAX_VOICES; i++) {
            voices[i] = new Voice();
        }
        this.carols = buildCarolLibrary();
        if (prefs != null) {
            SnowfallPrefs.State s = prefs.get();
            this.lastSkipSeq = s.skipTrackSeq;
            this.lastCarolSelection = s.carolSelection;
            if (s.carolSelection > 0) {
                this.currentCarolIdx = (s.carolSelection - 1) % carols.length;
            }
        }
    }

    public void setTrackListener(TrackListener listener) {
        this.trackListener = listener;
    }

    public String currentCarolTitle() {
        return carols[currentCarolIdx % carols.length].title;
    }

    public void setMusicPaused(boolean paused) {
        musicPausedByMediaKey = paused;
    }

    public boolean isMusicPausedByMediaKey() {
        return musicPausedByMediaKey;
    }

    public synchronized void start() {
        if (audioThread != null && audioThread.isAlive()) return;
        audioThread = new Thread(this::runAudioLoop, "SnowfallHolidayAudio");
        audioThread.setPriority(Thread.NORM_PRIORITY + 1);
        audioThread.start();
    }

    public synchronized void stop() {
        Thread prior = audioThread;
        audioThread = null;
        if (prior != null) prior.interrupt();
    }

    private void runAudioLoop() {
        Thread owner = Thread.currentThread();
        AudioTrack track = null;
        try {
            int minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            int bufferBytes = Math.max(minBuf, BLOCK_FRAMES * 4 * 3);
            track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build())
                .setAudioFormat(new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build())
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
            if (audioThread != owner) return;
            track.play();
            short[] pcm = new short[BLOCK_FRAMES * 2];
            while (audioThread == owner && !owner.isInterrupted()) {
                // Never let a retired writer touch the shared synthesizer on a quick
                // pause/resume. Keep potentially blocking device I/O outside the lock.
                synchronized (this) {
                    if (audioThread != owner) return;
                    synthesizeBlock(pcm, BLOCK_FRAMES, prefs.get());
                }
                int offset = 0;
                while (offset < pcm.length && audioThread == owner) {
                    int written = track.write(pcm, offset, pcm.length - offset);
                    if (written <= 0) return;
                    offset += written;
                }
            }
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
            android.util.Log.w("Snowfall", "Audio output unavailable", e);
        } finally {
            if (track != null) track.release();
        }
    }

    /**
     * Synthesizes `frames` stereo 16-bit PCM frames into `pcmStereo` (length >= frames * 2).
     * Public & pure-Java so JVM unit tests can verify audio quality, smoothness, and headroom.
     */
    public void synthesizeBlock(short[] pcmStereo, int frames, SnowfallPrefs.State opt) {
        handleTrackSelection(opt);

        float targetMusic = (opt.musicStyle >= 4 || opt.musicVolume == 0 || musicPausedByMediaKey)
            ? 0f
            : (opt.musicVolume / 5.0f) * 0.62f;

        float fireMultiplier = opt.hasFireplace()
            ? (0.35f + 0.24f * opt.fireLevel)
            : 0.75f; // Allow standalone cozy fireplace crackle even on Aurora sky if user enabled it!
        float targetFire = (opt.fireCrackle == 0)
            ? 0f
            : (opt.fireCrackle / 3.0f) * 0.42f * (opt.hasFireplace() ? fireMultiplier : 0.85f);

        float weatherWind = 0.25f;
        if (opt.weather == 7) weatherWind = 1.0f;       // INSANE gale
        else if (opt.weather == 3) weatherWind = 0.68f; // Blizzard
        else if (opt.weather == 2) weatherWind = 0.40f; // Heavy
        else if (opt.weather == 8) weatherWind = 0.0f;  // Off

        float targetWind = (opt.windAmbience == 0)
            ? 0f
            : (opt.windAmbience == 1 ? 0.16f : 0.34f * weatherWind);

        final double dt = 1.0 / SAMPLE_RATE;
        CarolScore score = carols[currentCarolIdx % carols.length];
        double beatsPerSample = (score.bpm / 60.0) * dt;

        for (int f = 0; f < frames; f++) {
            dspTime += dt;
            smoothMusicGain += (targetMusic - smoothMusicGain) * 0.0008f;
            smoothFireGain += (targetFire - smoothFireGain) * 0.0008f;
            smoothWindGain += (targetWind - smoothWindGain) * 0.0008f;

            float dryL = 0f;
            float dryR = 0f;

            // 1. Advance Christmas Music or Winter Drone Sequencer
            if (smoothMusicGain > 0.0005f || targetMusic > 0f) {
                if (opt.musicStyle == 3) {
                    // Ambient Winter Aurora Drone (slow chord morph every 7.5 seconds)
                    droneTimer -= dt;
                    if (droneTimer <= 0.0) {
                        droneTimer = 7.5;
                        int[][] droneChords = {
                            {48, 55, 62, 64, 71}, // Cmaj9
                            {45, 52, 59, 60, 67}, // Am9
                            {41, 48, 55, 57, 64}, // Fmaj9
                            {43, 50, 57, 59, 67}  // G6/9
                        };
                        int[] ch = droneChords[droneChordIdx % droneChords.length];
                        droneChordIdx++;
                        for (int m : ch) {
                            triggerVoice(m, 0.32f, 8.2, true);
                        }
                    }
                } else {
                    currentBeat += beatsPerSample;
                    while (nextEventIdx < score.events.length && score.events[nextEventIdx].beatStart <= currentBeat) {
                        NoteEvent ev = score.events[nextEventIdx++];
                        double holdSec = (ev.durationBeats * 60.0 / score.bpm);
                        triggerVoice(ev.midiNote, ev.velocity, holdSec, ev.isPad);
                    }
                    if (currentBeat >= score.totalBeats + 3.0) {
                        advanceCarol(opt);
                        score = carols[currentCarolIdx % carols.length];
                        beatsPerSample = (score.bpm / 60.0) * dt;
                    }
                }

                // Render active polyphonic voices
                for (int v = 0; v < MAX_VOICES; v++) {
                    Voice vc = voices[v];
                    if (!vc.active) continue;
                    vc.ageSec += dt;
                    float sample = renderVoiceSample(vc, opt.musicStyle, dt);
                    if (vc.fadeSamples > 0) {
                        sample *= vc.fadeSamples / (float) FADE_SAMPLES;
                        if (--vc.fadeSamples == 0) vc.active = false;
                    }
                    dryL += sample * vc.panL;
                    dryR += sample * vc.panR;
                }
            }

            // Lush warm cabin hall reverb on musical instruments
            reverb.process(dryL, dryR, revOut);
            float mixL = (dryL * 0.68f + revOut[0] * 0.56f) * smoothMusicGain;
            float mixR = (dryR * 0.68f + revOut[1] * 0.56f) * smoothMusicGain;

            // 2. Organic Stereo Yule Log Fireplace Crackle
            if (smoothFireGain > 0.0005f) {
                float nL = whiteNoise();
                float nR = whiteNoise();

                // Warm low hearth rumble (brown noise)
                hearthBrownL = clampF(hearthBrownL * 0.992f + nL * 0.024f, -1f, 1f);
                hearthBrownR = clampF(hearthBrownR * 0.992f + nR * 0.024f, -1f, 1f);
                float draftMod = 0.72f + 0.28f * (float) Math.sin(dspTime * 1.9 + Math.sin(dspTime * 0.7));
                flameDraftLp += ((nL + nR) * 0.18f - flameDraftLp) * 0.045f;

                // Stochastic wood snaps & pops
                if (popEnv1 < 0.001f && nextRand01() < 0.00042f * (0.6f + opt.fireCrackle * 0.35f)) {
                    popPhase1 = 0f;
                    popEnv1 = 0.45f + 0.55f * nextRand01();
                    popFreq1 = 520f + 1650f * nextRand01();
                    popPan1 = 0.2f + 0.6f * nextRand01();
                }
                if (popEnv2 < 0.001f && nextRand01() < 0.00028f * (0.6f + opt.fireCrackle * 0.35f)) {
                    popPhase2 = 0f;
                    popEnv2 = 0.35f + 0.50f * nextRand01();
                    popFreq2 = 1100f + 1900f * nextRand01();
                    popPan2 = 0.15f + 0.7f * nextRand01();
                }
                if (sizzleEnv < 0.002f && nextRand01() < 0.00010f) {
                    sizzleEnv = 0.28f + 0.25f * nextRand01();
                }

                float pop1 = 0f;
                if (popEnv1 > 0.0005f) {
                    popPhase1 += (float) (SnowSimulation.TAU * popFreq1 * dt);
                    pop1 = (float) Math.sin(popPhase1) * popEnv1 + nL * popEnv1 * 0.45f;
                    popEnv1 *= 0.986f; // ~7ms crisp wood snap
                }
                float pop2 = 0f;
                if (popEnv2 > 0.0005f) {
                    popPhase2 += (float) (SnowSimulation.TAU * popFreq2 * dt);
                    pop2 = (float) Math.sin(popPhase2) * popEnv2 + nR * popEnv2 * 0.40f;
                    popEnv2 *= 0.982f;
                }
                float sizzle = 0f;
                if (sizzleEnv > 0.0005f) {
                    sizzleLp += (nL - sizzleLp) * 0.45f;
                    sizzle = (nL - sizzleLp) * sizzleEnv * 0.55f;
                    sizzleEnv *= 0.9994f; // ~40ms gentle steam/sap sizzle
                }

                float fireL = hearthBrownL * 0.55f * draftMod + flameDraftLp * 0.22f * draftMod
                    + pop1 * (1f - popPan1) * 0.85f + pop2 * (1f - popPan2) * 0.75f + sizzle;
                float fireR = hearthBrownR * 0.55f * draftMod + flameDraftLp * 0.22f * draftMod
                    + pop1 * popPan1 * 0.85f + pop2 * popPan2 * 0.75f + sizzle * 0.9f;

                mixL += fireL * smoothFireGain;
                mixR += fireR * smoothFireGain;
            }

            // 3. Winter Wind Ambience (muffled cabin snow-wind or howling INSANE blizzard!)
            if (smoothWindGain > 0.0005f) {
                float wnL = whiteNoise();
                float wnR = whiteNoise();
                float sweep1 = 0.014f + 0.010f * (float) Math.sin(dspTime * 0.37);
                float sweep2 = 0.018f + 0.012f * (float) Math.cos(dspTime * 0.29 + 1.1);
                windLp1 += (wnL - windLp1) * sweep1;
                windBp1 += (windLp1 - windBp1) * 0.004f;
                windLp2 += (wnR - windLp2) * sweep2;
                windBp2 += (windLp2 - windBp2) * 0.004f;

                float gust = 0.65f + 0.35f * (float) Math.sin(dspTime * 0.53 + 0.6 * Math.sin(dspTime * 0.19));
                mixL += (windLp1 - windBp1) * gust * smoothWindGain * 1.35f;
                mixR += (windLp2 - windBp2) * gust * smoothWindGain * 1.35f;
            }

            // Soft warm analog tape saturation limiter so peaks NEVER clip harshly
            mixL = softClip(mixL);
            mixR = softClip(mixR);

            pcmStereo[f * 2] = (short) Math.round(mixL * 32000f);
            pcmStereo[f * 2 + 1] = (short) Math.round(mixR * 32000f);
        }
    }

    private void handleTrackSelection(SnowfallPrefs.State opt) {
        if (opt.musicStyle != lastMusicStyle) {
            if (lastMusicStyle == 3 || opt.musicStyle == 3) {
                fadePreviousVoices();
                droneTimer = 0;
            }
            lastMusicStyle = opt.musicStyle;
        }
        if (opt.skipTrackSeq != lastSkipSeq) {
            lastSkipSeq = opt.skipTrackSeq;
            currentCarolIdx = (currentCarolIdx + 1) % carols.length;
            resetCarolCursor(true);
            return;
        }
        if (opt.carolSelection != lastCarolSelection) {
            lastCarolSelection = opt.carolSelection;
            if (opt.carolSelection > 0) {
                currentCarolIdx = (opt.carolSelection - 1) % carols.length;
                resetCarolCursor(true);
            }
        }
    }

    private void advanceCarol(SnowfallPrefs.State opt) {
        if (opt.carolSelection > 0) {
            currentCarolIdx = (opt.carolSelection - 1) % carols.length;
        } else {
            currentCarolIdx = (currentCarolIdx + 1) % carols.length;
        }
        resetCarolCursor(true);
    }

    private static final int FADE_SAMPLES = SAMPLE_RATE / 40;

    private void fadePreviousVoices() {
        for (Voice voice : voices) {
            if (voice.active && voice.fadeSamples == 0) voice.fadeSamples = FADE_SAMPLES;
        }
    }

    private void resetCarolCursor(boolean notify) {
        if (lastMusicStyle != 3) fadePreviousVoices();
        currentBeat = -0.5;
        nextEventIdx = 0;
        TrackListener l = trackListener;
        if (notify && l != null) {
            l.onCarolChanged(carols[currentCarolIdx % carols.length].title);
        }
    }

    private void triggerVoice(int midiNote, float velocity, double holdSec, boolean isPad) {
        int slot = -1;
        double oldestAge = -1.0;
        for (int i = 0; i < MAX_VOICES; i++) {
            if (!voices[i].active) {
                slot = i;
                break;
            }
            if (voices[i].ageSec > oldestAge) {
                oldestAge = voices[i].ageSec;
                slot = i;
            }
        }
        if (slot < 0) slot = 0;
        Voice v = voices[slot];
        v.active = true;
        v.fadeSamples = 0;
        v.isPad = isPad;
        v.freq = 440.0 * Math.pow(2.0, (midiNote - 69) / 12.0);
        v.velocity = velocity;
        v.ageSec = 0.0;
        v.holdSec = Math.max(0.25, holdSec);
        v.phase1 = 0.0;
        v.phase2 = 0.0;
        v.phase3 = 0.0;
        v.lpState = 0f;
        // Subtle natural stereo piano spread (low notes slightly left, high notes slightly right)
        float pan = clampF(0.5f + (midiNote - 62) * 0.012f, 0.22f, 0.78f);
        v.panL = (float) Math.cos(pan * Math.PI * 0.5);
        v.panR = (float) Math.sin(pan * Math.PI * 0.5);
    }

    private static float renderVoiceSample(Voice v, int style, double dt) {
        double t = v.ageSec;
        if (v.isPad || style == 3) {
            // Warm slow-breathing string / choir pad
            double total = v.holdSec + 1.8;
            if (t >= total) {
                v.active = false;
                return 0f;
            }
            double attack = Math.min(1.0, t / 0.85);
            double release = t < v.holdSec ? 1.0 : Math.max(0.0, 1.0 - (t - v.holdSec) / 1.8);
            float env = (float) (attack * attack * (3.0 - 2.0 * attack) * release);

            v.phase1 += SnowSimulation.TAU * v.freq * dt;
            v.phase2 += SnowSimulation.TAU * (v.freq * 1.0035) * dt;
            v.phase3 += SnowSimulation.TAU * (v.freq * 1.998) * dt;
            float raw = (float) (0.55 * Math.sin(v.phase1) + 0.35 * Math.sin(v.phase2) + 0.14 * Math.sin(v.phase3));
            v.lpState += (raw - v.lpState) * 0.06f;
            return v.lpState * env * v.velocity * 0.22f;
        }

        if (style == 1) {
            // Celesta & Winter Music Box
            double decay = Math.exp(-t * 1.85);
            if (decay < 0.002 || t > v.holdSec + 2.2) {
                v.active = false;
                return 0f;
            }
            double att = t < 0.006 ? (0.5 - 0.5 * Math.cos(Math.PI * t / 0.006)) : 1.0;
            v.phase1 += SnowSimulation.TAU * v.freq * dt;
            v.phase2 += SnowSimulation.TAU * (v.freq * 2.0) * dt;
            v.phase3 += SnowSimulation.TAU * (v.freq * 4.01) * dt; // Delicate bell tine shimmer
            double chime = Math.sin(v.phase1)
                + 0.24 * Math.sin(v.phase2) * Math.exp(-t * 3.5)
                + 0.10 * Math.sin(v.phase3) * Math.exp(-t * 9.0);
            return (float) (chime * att * decay) * v.velocity * 0.26f;
        }

        if (style == 2) {
            // Cozy Acoustic Harp
            double decay = Math.exp(-t * 1.45);
            if (decay < 0.002 || t > v.holdSec + 2.5) {
                v.active = false;
                return 0f;
            }
            double att = t < 0.010 ? (0.5 - 0.5 * Math.cos(Math.PI * t / 0.010)) : 1.0;
            v.phase1 += SnowSimulation.TAU * v.freq * dt;
            v.phase2 += SnowSimulation.TAU * (v.freq * 2.001) * dt;
            v.phase3 += SnowSimulation.TAU * (v.freq * 3.002) * dt;
            float raw = (float) (
                Math.sin(v.phase1)
                + 0.42 * Math.sin(v.phase2) * Math.exp(-t * 2.1)
                + 0.20 * Math.sin(v.phase3) * Math.exp(-t * 3.8)
            );
            float filtCoeff = (float) (0.08 + 0.22 * Math.exp(-t * 4.0));
            v.lpState += (raw - v.lpState) * filtCoeff;
            return v.lpState * (float) (att * decay) * v.velocity * 0.28f;
        }

        // Style 0 (Default): Warm Intimate Felt Piano
        double sustainRate = t < v.holdSec ? 1.15 : 3.2;
        double decay = Math.exp(-Math.min(t, v.holdSec) * 1.15)
                     * (t <= v.holdSec ? 1.0 : Math.exp(-(t - v.holdSec) * sustainRate));
        if (decay < 0.0015) {
            v.active = false;
            return 0f;
        }
        // Soft 14ms felted hammer rise (zero click!)
        double att = t < 0.014 ? (0.5 - 0.5 * Math.cos(Math.PI * t / 0.014)) : 1.0;
        v.phase1 += SnowSimulation.TAU * v.freq * dt;
        v.phase2 += SnowSimulation.TAU * (v.freq * 1.0012) * dt; // Subtle warm piano unison string pair
        v.phase3 += SnowSimulation.TAU * (v.freq * 2.0005) * dt;
        float raw = (float) (
            0.62 * Math.sin(v.phase1)
            + 0.38 * Math.sin(v.phase2)
            + 0.26 * Math.sin(v.phase3) * Math.exp(-t * 2.2)
            + 0.09 * Math.sin(v.phase1 * 3.0) * Math.exp(-t * 4.0)
        );
        // Dynamic hammer-felt lowpass filter: warm attack mellowing smoothly into pure fundamental
        float cutoff = (float) (0.065 + 0.19 * v.velocity * Math.exp(-t * 3.4));
        v.lpState += (raw - v.lpState) * cutoff;
        return v.lpState * (float) (att * decay) * v.velocity * 0.32f;
    }

    private float whiteNoise() {
        noiseSeed += 0x9e3779b97f4a7c15L;
        long z = noiseSeed;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        z = z ^ (z >>> 31);
        return ((z >>> 40) / 8388608.0f) - 1.0f;
    }

    private float nextRand01() {
        return (whiteNoise() + 1.0f) * 0.5f;
    }

    static float softClip(float x) {
        // Limit the cubic at its extrema, where its slope reaches zero.
        x = clampF(x, -1.3245324f, 1.3245324f);
        return x - (x * x * x) * 0.19f;
    }

    private static float clampF(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // =========================================================================
    // 8 Traditional Public-Domain Christmas Carol Scores (Polyphonic Fireside Arrangements)
    // =========================================================================
    private static final class ScoreBuilder {
        final java.util.ArrayList<NoteEvent> list = new java.util.ArrayList<>();
        double maxBeat = 0.0;

        void mel(double beat, double dur, int midi, float vel) {
            list.add(new NoteEvent(beat, dur, midi, vel, false));
            maxBeat = Math.max(maxBeat, beat + dur);
        }

        // Warm rolled fireside accompaniment chord + soft string pad
        void chord(double beat, double dur, int bass, int n1, int n2, int n3) {
            list.add(new NoteEvent(beat, dur * 0.95, bass, 0.46f, false));
            list.add(new NoteEvent(beat + 0.06, dur * 0.90, n1, 0.34f, false));
            list.add(new NoteEvent(beat + 0.12, dur * 0.85, n2, 0.32f, false));
            list.add(new NoteEvent(beat + 0.18, dur * 0.82, n3, 0.30f, false));
            // Subtle warm string pad underneath
            list.add(new NoteEvent(beat, dur, bass + 12, 0.28f, true));
            list.add(new NoteEvent(beat, dur, n2, 0.22f, true));
            maxBeat = Math.max(maxBeat, beat + dur);
        }

        CarolScore build(String title, double bpm) {
            list.sort((a, b) -> Double.compare(a.beatStart, b.beatStart));
            return new CarolScore(title, bpm, maxBeat, list.toArray(new NoteEvent[0]));
        }
    }

    private static CarolScore[] buildCarolLibrary() {
        return new CarolScore[]{
            buildSilentNight(),
            buildOChristmasTree(),
            buildWhatChildIsThis(),
            buildInTheBleakMidwinter(),
            buildCarolOfTheBellsCalm(),
            buildTheFirstNoel(),
            buildAuldLangSyne(),
            buildWeWishYouAMerryChristmas()
        };
    }

    // 1. Silent Night (C Major, slow 3/4, 66 BPM)
    private static CarolScore buildSilentNight() {
        ScoreBuilder s = new ScoreBuilder();
        // Bar 1-4 (3 beats/bar): C major
        s.chord(0, 3, 48, 55, 60, 64); s.mel(0, 1.5, 67, 0.72f); s.mel(1.5, 0.5, 69, 0.62f); s.mel(2, 1, 67, 0.68f);
        s.chord(3, 3, 48, 55, 59, 64); s.mel(3, 3, 64, 0.70f);
        s.chord(6, 3, 48, 55, 60, 64); s.mel(6, 1.5, 67, 0.74f); s.mel(7.5, 0.5, 69, 0.64f); s.mel(8, 1, 67, 0.68f);
        s.chord(9, 3, 45, 52, 57, 60); s.mel(9, 3, 64, 0.70f);
        // Bar 5-8: G7 -> C
        s.chord(12, 3, 43, 50, 55, 59); s.mel(12, 2, 74, 0.80f); s.mel(14, 1, 74, 0.72f);
        s.chord(15, 3, 43, 50, 53, 59); s.mel(15, 3, 71, 0.74f);
        s.chord(18, 3, 48, 55, 60, 64); s.mel(18, 2, 72, 0.78f); s.mel(20, 1, 72, 0.70f);
        s.chord(21, 3, 48, 55, 59, 64); s.mel(21, 3, 67, 0.70f);
        // Bar 9-12: F -> C
        s.chord(24, 3, 41, 48, 53, 57); s.mel(24, 2, 69, 0.74f); s.mel(26, 1, 69, 0.68f);
        s.chord(27, 3, 41, 48, 53, 60); s.mel(27, 1.5, 72, 0.78f); s.mel(28.5, 0.5, 71, 0.66f); s.mel(29, 1, 69, 0.68f);
        s.chord(30, 3, 48, 55, 60, 64); s.mel(30, 1.5, 67, 0.74f); s.mel(31.5, 0.5, 69, 0.64f); s.mel(32, 1, 67, 0.68f);
        s.chord(33, 3, 45, 52, 57, 60); s.mel(33, 3, 64, 0.68f);
        // Bar 13-16: F -> C
        s.chord(36, 3, 41, 48, 53, 57); s.mel(36, 2, 69, 0.74f); s.mel(38, 1, 69, 0.68f);
        s.chord(39, 3, 41, 48, 53, 60); s.mel(39, 1.5, 72, 0.78f); s.mel(40.5, 0.5, 71, 0.66f); s.mel(41, 1, 69, 0.68f);
        s.chord(42, 3, 48, 55, 60, 64); s.mel(42, 1.5, 67, 0.74f); s.mel(43.5, 0.5, 69, 0.64f); s.mel(44, 1, 67, 0.68f);
        s.chord(45, 3, 48, 55, 59, 64); s.mel(45, 3, 64, 0.68f);
        // Bar 17-24: Climax & tender resolution
        s.chord(48, 3, 43, 50, 55, 59); s.mel(48, 2, 74, 0.82f); s.mel(50, 1, 74, 0.74f);
        s.chord(51, 3, 43, 50, 53, 59); s.mel(51, 1.5, 77, 0.84f); s.mel(52.5, 0.5, 74, 0.72f); s.mel(53, 1, 71, 0.70f);
        s.chord(54, 3, 48, 55, 60, 64); s.mel(54, 3, 72, 0.78f);
        s.chord(57, 3, 45, 52, 57, 64); s.mel(57, 3, 76, 0.80f);
        s.chord(60, 3, 48, 55, 60, 64); s.mel(60, 1.5, 72, 0.74f); s.mel(61.5, 0.5, 67, 0.66f); s.mel(62, 1, 64, 0.64f);
        s.chord(63, 3, 43, 50, 55, 59); s.mel(63, 1.5, 67, 0.72f); s.mel(64.5, 0.5, 65, 0.64f); s.mel(65, 1, 62, 0.62f);
        s.chord(66, 6, 48, 55, 60, 64); s.mel(66, 6, 60, 0.72f);
        return s.build("Silent Night", 64.0);
    }

    // 2. O Christmas Tree (F Major, 3/4, 70 BPM)
    private static CarolScore buildOChristmasTree() {
        ScoreBuilder s = new ScoreBuilder();
        s.mel(0, 1, 60, 0.64f);
        s.chord(1, 3, 41, 48, 53, 57); s.mel(1, 1.5, 65, 0.74f); s.mel(2.5, 0.5, 65, 0.66f); s.mel(3, 1, 65, 0.72f);
        s.chord(4, 3, 48, 55, 58, 64); s.mel(4, 2, 67, 0.74f); s.mel(6, 1, 69, 0.72f);
        s.chord(7, 3, 41, 48, 53, 57); s.mel(7, 1.5, 69, 0.76f); s.mel(8.5, 0.5, 69, 0.66f); s.mel(9, 1, 69, 0.72f);
        s.chord(10, 3, 43, 50, 55, 58); s.mel(10, 1, 67, 0.68f); s.mel(11, 1, 69, 0.70f); s.mel(12, 1, 70, 0.74f);
        s.chord(13, 3, 48, 55, 58, 64); s.mel(13, 2, 64, 0.70f); s.mel(15, 1, 67, 0.72f);
        s.chord(16, 3, 41, 48, 53, 57); s.mel(16, 2.5, 65, 0.74f);
        // Bridge
        s.mel(18.5, 0.5, 72, 0.70f);
        s.chord(19, 3, 41, 53, 57, 60); s.mel(19, 1, 72, 0.78f); s.mel(20, 1, 69, 0.72f); s.mel(21, 1, 74, 0.80f);
        s.chord(22, 3, 48, 55, 58, 64); s.mel(22, 1.5, 72, 0.76f); s.mel(23.5, 0.5, 72, 0.68f); s.mel(24, 1, 70, 0.72f);
        s.chord(25, 3, 46, 53, 58, 62); s.mel(25, 1.5, 70, 0.76f); s.mel(26.5, 0.5, 67, 0.68f); s.mel(27, 1, 72, 0.78f);
        s.chord(28, 3, 41, 48, 53, 57); s.mel(28, 1.5, 69, 0.74f); s.mel(29.5, 0.5, 69, 0.66f); s.mel(30, 1, 60, 0.64f);
        // Return
        s.chord(31, 3, 41, 48, 53, 57); s.mel(31, 1.5, 65, 0.74f); s.mel(32.5, 0.5, 65, 0.66f); s.mel(33, 1, 65, 0.72f);
        s.chord(34, 3, 48, 55, 58, 64); s.mel(34, 2, 67, 0.74f); s.mel(36, 1, 69, 0.72f);
        s.chord(37, 3, 41, 48, 53, 57); s.mel(37, 1.5, 69, 0.76f); s.mel(38.5, 0.5, 69, 0.66f); s.mel(39, 1, 69, 0.72f);
        s.chord(40, 3, 43, 50, 55, 58); s.mel(40, 1, 67, 0.68f); s.mel(41, 1, 69, 0.70f); s.mel(42, 1, 70, 0.74f);
        s.chord(43, 3, 48, 55, 58, 64); s.mel(43, 2, 64, 0.70f); s.mel(45, 1, 67, 0.72f);
        s.chord(46, 5, 41, 48, 53, 57); s.mel(46, 5, 65, 0.76f);
        return s.build("O Christmas Tree", 68.0);
    }

    // 3. What Child Is This / Greensleeves (A minor / C major, 3/4 feel, 76 BPM)
    private static CarolScore buildWhatChildIsThis() {
        ScoreBuilder s = new ScoreBuilder();
        s.mel(0, 1, 69, 0.68f);
        s.chord(1, 3, 45, 52, 57, 60); s.mel(1, 2, 72, 0.76f); s.mel(3, 1, 74, 0.74f);
        s.chord(4, 3, 43, 50, 55, 59); s.mel(4, 1.5, 76, 0.78f); s.mel(5.5, 0.5, 77, 0.70f); s.mel(6, 1, 76, 0.72f);
        s.chord(7, 3, 41, 48, 53, 57); s.mel(7, 2, 74, 0.76f); s.mel(9, 1, 71, 0.70f);
        s.chord(10, 3, 43, 50, 55, 59); s.mel(10, 1.5, 67, 0.72f); s.mel(11.5, 0.5, 69, 0.66f); s.mel(12, 1, 71, 0.70f);
        s.chord(13, 3, 45, 52, 57, 60); s.mel(13, 2, 72, 0.74f); s.mel(15, 1, 69, 0.70f);
        s.chord(16, 3, 40, 47, 52, 56); s.mel(16, 1.5, 69, 0.72f); s.mel(17.5, 0.5, 68, 0.66f); s.mel(18, 1, 69, 0.70f);
        s.chord(19, 3, 40, 47, 52, 59); s.mel(19, 2, 71, 0.74f); s.mel(21, 1, 68, 0.68f);
        s.chord(22, 3, 45, 52, 57, 60); s.mel(22, 3, 64, 0.68f);
        // Refrain: "This, this is Christ the King" (C major -> G -> Am -> E)
        s.chord(25, 3, 48, 55, 60, 64); s.mel(25, 3, 79, 0.82f);
        s.chord(28, 3, 43, 50, 55, 59); s.mel(28, 1.5, 79, 0.80f); s.mel(29.5, 0.5, 77, 0.72f); s.mel(30, 1, 76, 0.74f);
        s.chord(31, 3, 41, 48, 53, 57); s.mel(31, 2, 74, 0.76f); s.mel(33, 1, 71, 0.70f);
        s.chord(34, 3, 43, 50, 55, 59); s.mel(34, 1.5, 67, 0.72f); s.mel(35.5, 0.5, 69, 0.66f); s.mel(36, 1, 71, 0.70f);
        s.chord(37, 3, 45, 52, 57, 60); s.mel(37, 1.5, 72, 0.74f); s.mel(38.5, 0.5, 71, 0.68f); s.mel(39, 1, 69, 0.70f);
        s.chord(40, 3, 40, 47, 52, 56); s.mel(40, 1.5, 68, 0.70f); s.mel(41.5, 0.5, 66, 0.64f); s.mel(42, 1, 68, 0.68f);
        s.chord(43, 6, 45, 52, 57, 61); s.mel(43, 6, 69, 0.76f); // Warm Picardy third!
        return s.build("What Child Is This", 74.0);
    }

    // 4. In the Bleak Midwinter (Gustav Holst - Cranham, F Major, 4/4, 62 BPM)
    private static CarolScore buildInTheBleakMidwinter() {
        ScoreBuilder s = new ScoreBuilder();
        s.chord(0, 4, 41, 48, 53, 57); s.mel(0, 1.5, 69, 0.74f); s.mel(1.5, 0.5, 70, 0.66f); s.mel(2, 1, 72, 0.76f); s.mel(3, 1, 69, 0.70f);
        s.chord(4, 4, 45, 50, 53, 57); s.mel(4, 2, 67, 0.72f); s.mel(6, 2, 65, 0.70f);
        s.chord(8, 4, 46, 53, 58, 62); s.mel(8, 1.5, 67, 0.72f); s.mel(9.5, 0.5, 69, 0.66f); s.mel(10, 1, 67, 0.70f); s.mel(11, 1, 62, 0.64f);
        s.chord(12, 4, 48, 55, 58, 64); s.mel(12, 4, 67, 0.72f);

        s.chord(16, 4, 41, 48, 53, 57); s.mel(16, 1.5, 69, 0.74f); s.mel(17.5, 0.5, 70, 0.66f); s.mel(18, 1, 72, 0.76f); s.mel(19, 1, 69, 0.70f);
        s.chord(20, 4, 45, 52, 57, 60); s.mel(20, 2, 67, 0.72f); s.mel(22, 2, 65, 0.70f);
        s.chord(24, 4, 43, 50, 55, 58); s.mel(24, 1, 67, 0.72f); s.mel(25, 1, 67, 0.70f); s.mel(26, 1.5, 69, 0.74f); s.mel(27.5, 0.5, 67, 0.66f);
        s.chord(28, 4, 41, 48, 53, 57); s.mel(28, 4, 65, 0.74f);

        s.chord(32, 4, 46, 53, 58, 62); s.mel(32, 1.5, 70, 0.78f); s.mel(33.5, 0.5, 69, 0.70f); s.mel(34, 1, 70, 0.76f); s.mel(35, 1, 74, 0.80f);
        s.chord(36, 4, 45, 53, 57, 60); s.mel(36, 2, 72, 0.76f); s.mel(38, 2, 69, 0.72f);
        s.chord(40, 4, 41, 48, 53, 57); s.mel(40, 1.5, 69, 0.74f); s.mel(41.5, 0.5, 70, 0.68f); s.mel(42, 1, 72, 0.76f); s.mel(43, 1, 69, 0.70f);
        s.chord(44, 4, 43, 50, 55, 58); s.mel(44, 2, 67, 0.72f); s.mel(46, 1, 65, 0.68f); s.mel(47, 1, 67, 0.70f);
        s.chord(48, 6, 41, 48, 53, 57); s.mel(48, 6, 65, 0.76f);
        return s.build("In the Bleak Midwinter", 62.0);
    }

    // 5. Carol of the Bells — Dreamy Slow Fireside Lullaby (G minor, 3/4, 88 BPM)
    private static CarolScore buildCarolOfTheBellsCalm() {
        ScoreBuilder s = new ScoreBuilder();
        int[] bassProgression = {43, 43, 41, 41, 39, 39, 38, 38, 43, 41, 39, 38, 43, 43};
        for (int bar = 0; bar < bassProgression.length; bar++) {
            double b = bar * 3.0;
            int bass = bassProgression[bar];
            s.chord(b, 3.0, bass, bass + 7, bass + 12, bass + 15);
            if (bar < 8) {
                // Iconic 4-note ostinato motif Bb - A - Bb - G
                s.mel(b, 1.0, 70, 0.72f);
                s.mel(b + 1.0, 0.5, 69, 0.64f);
                s.mel(b + 1.5, 0.5, 70, 0.68f);
                s.mel(b + 2.0, 1.0, 67, 0.70f);
            } else if (bar < 12) {
                // Higher crystalline D - C - D - Bb motif
                s.mel(b, 1.0, 74, 0.78f);
                s.mel(b + 1.0, 0.5, 72, 0.68f);
                s.mel(b + 1.5, 0.5, 74, 0.72f);
                s.mel(b + 2.0, 1.0, 70, 0.74f);
            } else {
                s.mel(b, 1.0, 70, 0.68f);
                s.mel(b + 1.0, 0.5, 69, 0.60f);
                s.mel(b + 1.5, 0.5, 70, 0.62f);
                s.mel(b + 2.0, 2.5, 67, 0.72f);
            }
        }
        return s.build("Carol of the Bells (Calm)", 86.0);
    }

    // 6. The First Noel (D Major, 3/4, 72 BPM)
    private static CarolScore buildTheFirstNoel() {
        ScoreBuilder s = new ScoreBuilder();
        s.mel(0, 0.5, 66, 0.64f); s.mel(0.5, 0.5, 64, 0.62f);
        s.chord(1, 3, 50, 57, 62, 66); s.mel(1, 2, 62, 0.74f); s.mel(3, 0.5, 64, 0.66f); s.mel(3.5, 0.5, 66, 0.68f);
        s.chord(4, 3, 45, 52, 57, 61); s.mel(4, 2, 67, 0.74f); s.mel(6, 0.5, 69, 0.70f); s.mel(6.5, 0.5, 71, 0.72f);
        s.chord(7, 3, 47, 54, 59, 62); s.mel(7, 1, 74, 0.78f); s.mel(8, 1, 73, 0.74f); s.mel(9, 1, 71, 0.72f);
        s.chord(10, 3, 43, 50, 55, 59); s.mel(10, 2, 69, 0.74f); s.mel(12, 0.5, 71, 0.70f); s.mel(12.5, 0.5, 73, 0.72f);
        s.chord(13, 3, 50, 57, 62, 66); s.mel(13, 1, 74, 0.80f); s.mel(14, 1, 73, 0.74f); s.mel(15, 1, 71, 0.72f);
        s.chord(16, 3, 43, 50, 55, 59); s.mel(16, 1, 69, 0.72f); s.mel(17, 1, 71, 0.74f); s.mel(18, 1, 73, 0.76f);
        s.chord(19, 3, 45, 52, 57, 61); s.mel(19, 1, 74, 0.78f); s.mel(20, 1, 69, 0.72f); s.mel(21, 1, 67, 0.70f);
        s.chord(22, 5, 50, 57, 62, 66); s.mel(22, 5, 66, 0.76f);
        return s.build("The First Noel", 72.0);
    }

    // 7. Auld Lang Syne (F Major, slow nostalgic 4/4 lounge piano, 64 BPM)
    private static CarolScore buildAuldLangSyne() {
        ScoreBuilder s = new ScoreBuilder();
        s.mel(0, 1, 60, 0.64f);
        s.chord(1, 4, 41, 48, 53, 57); s.mel(1, 1.5, 65, 0.74f); s.mel(2.5, 0.5, 65, 0.66f); s.mel(3, 1, 65, 0.72f); s.mel(4, 1, 69, 0.76f);
        s.chord(5, 4, 48, 55, 58, 64); s.mel(5, 1.5, 67, 0.74f); s.mel(6.5, 0.5, 65, 0.68f); s.mel(7, 1, 67, 0.72f); s.mel(8, 1, 69, 0.74f);
        s.chord(9, 4, 41, 48, 53, 60); s.mel(9, 1.5, 65, 0.72f); s.mel(10.5, 0.5, 65, 0.68f); s.mel(11, 1, 69, 0.76f); s.mel(12, 1, 72, 0.78f);
        s.chord(13, 4, 46, 53, 58, 62); s.mel(13, 3, 74, 0.80f); s.mel(16, 1, 74, 0.74f);
        s.chord(17, 4, 41, 48, 53, 57); s.mel(17, 1.5, 72, 0.78f); s.mel(18.5, 0.5, 69, 0.70f); s.mel(19, 1, 69, 0.72f); s.mel(20, 1, 65, 0.70f);
        s.chord(21, 4, 48, 55, 58, 64); s.mel(21, 1.5, 67, 0.74f); s.mel(22.5, 0.5, 65, 0.68f); s.mel(23, 1, 67, 0.72f); s.mel(24, 0.5, 69, 0.70f); s.mel(24.5, 0.5, 67, 0.68f);
        s.chord(25, 4, 46, 53, 58, 62); s.mel(25, 1.5, 65, 0.72f); s.mel(26.5, 0.5, 62, 0.66f); s.mel(27, 1, 62, 0.68f); s.mel(28, 1, 60, 0.66f);
        s.chord(29, 6, 41, 48, 53, 57); s.mel(29, 6, 65, 0.76f);
        return s.build("Auld Lang Syne", 64.0);
    }

    // 8. We Wish You a Merry Christmas (G Major, gentle 3/4 lullaby tempo, 76 BPM)
    private static CarolScore buildWeWishYouAMerryChristmas() {
        ScoreBuilder s = new ScoreBuilder();
        s.mel(0, 1, 62, 0.66f);
        s.chord(1, 3, 43, 50, 55, 59); s.mel(1, 1, 67, 0.74f); s.mel(2, 0.5, 67, 0.68f); s.mel(2.5, 0.5, 69, 0.70f); s.mel(3, 0.5, 67, 0.68f); s.mel(3.5, 0.5, 66, 0.66f);
        s.chord(4, 3, 48, 55, 60, 64); s.mel(4, 1, 64, 0.72f); s.mel(5, 1, 64, 0.70f); s.mel(6, 1, 64, 0.70f);
        s.chord(7, 3, 45, 52, 57, 61); s.mel(7, 1, 69, 0.76f); s.mel(8, 0.5, 69, 0.70f); s.mel(8.5, 0.5, 71, 0.72f); s.mel(9, 0.5, 69, 0.70f); s.mel(9.5, 0.5, 67, 0.68f);
        s.chord(10, 3, 50, 57, 62, 66); s.mel(10, 1, 66, 0.72f); s.mel(11, 1, 62, 0.68f); s.mel(12, 1, 62, 0.68f);
        s.chord(13, 3, 47, 54, 59, 63); s.mel(13, 1, 71, 0.78f); s.mel(14, 0.5, 71, 0.72f); s.mel(14.5, 0.5, 72, 0.74f); s.mel(15, 0.5, 71, 0.72f); s.mel(15.5, 0.5, 69, 0.70f);
        s.chord(16, 3, 40, 47, 52, 55); s.mel(16, 1, 67, 0.74f); s.mel(17, 1, 64, 0.70f); s.mel(18, 0.5, 62, 0.66f); s.mel(18.5, 0.5, 62, 0.66f);
        s.chord(19, 3, 48, 55, 60, 64); s.mel(19, 1, 64, 0.72f); s.mel(20, 1, 69, 0.76f); s.mel(21, 1, 66, 0.72f);
        s.chord(22, 5, 43, 50, 55, 59); s.mel(22, 5, 67, 0.78f);
        return s.build("We Wish You a Merry Christmas", 76.0);
    }
}
