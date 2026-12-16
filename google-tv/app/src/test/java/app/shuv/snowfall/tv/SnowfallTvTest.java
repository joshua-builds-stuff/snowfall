package app.shuv.snowfall.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class SnowfallTvTest {

    @Test
    public void prefsPresetsAndSteppersRoundTripCleanly() {
        SnowfallPrefs prefs = new SnowfallPrefs();
        SnowfallPrefs.State d = prefs.get();
        assertEquals(0, d.scene); // Yule Log Hearth default
        assertTrue(d.hasFireplace());

        for (int i = 0; i < SnowfallPrefs.VIBE_PRESET_NAMES.length; i++) {
            SnowfallPrefs.State s = prefs.applyVibePreset(i);
            assertNotNull(SnowfallPrefs.SCENE_NAMES[s.scene]);
            assertNotNull(SnowfallPrefs.WEATHER_NAMES[s.weather]);
            assertNotNull(SnowfallPrefs.LIGHT_NAMES[s.lights]);
        }

        // Preset 4 is INSANE Whiteout!
        SnowfallPrefs.State insane = prefs.applyVibePreset(4);
        assertEquals(7, insane.weather);
        assertEquals("INSANE (Whiteout)", SnowfallPrefs.WEATHER_NAMES[insane.weather]);

        // Wrap-around stepping works in both directions
        for (int i = 0; i < 20; i++) {
            prefs.stepLights(1);
            prefs.stepWeather(-1);
            prefs.stepScene(1);
            prefs.stepMusicStyle(1);
            prefs.stepCarol(1);
        }
        SnowfallPrefs.State after = prefs.get();
        assertTrue(after.lights >= 0 && after.lights < 16);
        assertTrue(after.weather >= 0 && after.weather < 9);
        assertTrue(after.scene >= 0 && after.scene < 4);
    }

    @Test
    public void allSixteenLightShowsAreSmoothAndBounded() {
        float[] prev = new float[4];
        float[] next = new float[4];

        for (int mode = 0; mode < 16; mode++) {
            boolean anyChange = false;
            float peak = 0;
            for (int bulb = 0; bulb < 80; bulb += 7) {
                SnowSimulation.christmasLight(bulb, 20, 40, 0.0, mode, prev);
                int frames = (mode == 10) ? 84 * 30 : 8 * 30;
                for (int f = 1; f <= frames; f++) {
                    SnowSimulation.christmasLight(bulb, 20, 40, f / 30.0, mode, next);
                    for (int c = 0; c < 4; c++) {
                        assertFalse("NaN in light mode " + mode, Float.isNaN(next[c]));
                        assertTrue("Out of range in mode " + mode + ": " + next[c], next[c] >= 0f && next[c] <= 1f);
                    }
                    peak = Math.max(peak, next[3]);
                    // Smoothness check (no harsh single-frame jumps)
                    assertTrue("Power jump in mode " + mode, Math.abs(next[3] - prev[3]) < 0.25f);
                    if (Math.abs(next[3] - prev[3]) > 1e-5f || Math.abs(next[0] - prev[0]) > 1e-5f) {
                        anyChange = true;
                    }
                    System.arraycopy(next, 0, prev, 0, 4);
                }
            }
            if (mode == 15) assertTrue("Meteor heads need glint intensity", peak > 0.95f);
            if (mode != 2) {
                assertTrue("Expected animation in light mode " + mode, anyChange);
            }
        }
    }

    @Test
    public void mistBudgetIsBoundedAndPotatoSkipsIt() {
        SnowSimulation sim = new SnowSimulation(3840.0, 2160.0, 42L);
        PrimBuffer out = new PrimBuffer(4096);
        SnowfallPrefs prefs = new SnowfallPrefs();
        SnowfallPrefs.State full = prefs.applyVibePreset(4);
        sim.step(0.033, full);
        sim.emitOutdoorPrimitives(out, full);
        assertEquals(48 + sim.activeFlakeCount() * 2, out.count());
        out.clear();
        SnowfallPrefs.State potato = prefs.togglePotato();
        sim.step(0.033, potato);
        sim.emitOutdoorPrimitives(out, potato);
        assertEquals(sim.activeFlakeCount() * 2, out.count());
    }

    @Test
    public void simulationEmitsFinitePrimitivesAcrossScenesWeatherAndAllSixTricks() {
        SnowfallPrefs prefs = new SnowfallPrefs();
        SnowSimulation sim = new SnowSimulation(960.0, 540.0, 42L);
        PrimBuffer out = new PrimBuffer(4096);

        // Verify all 4 scenes & all 9 weather modes (incl. INSANE mode 7 and Off mode 8)
        for (int scene = 0; scene < 4; scene++) {
            for (int weather = 0; weather < 9; weather++) {
                SnowfallPrefs.State st = new SnowfallPrefs.State(
                    scene, 3, weather, (scene * 4 + weather) % 16,
                    true, true, true, true,
                    0, false, 0, 0, 3, 2, 2,
                    0L, 0L, 0L, 0L
                );
                sim.step(0.033, st);
                out.clear();
                sim.emitOutdoorPrimitives(out, st);
                sim.emitForegroundPrimitives(out, st);
                if (weather < 8) {
                    assertTrue("Expected primitives for scene=" + scene + " weather=" + weather, out.count() > 20);
                }
                assertAllFinite(out);
            }
            // Static garland check (Scenes 0 & 1 use Cycles 3D garlands; Scenes 2 & 3 use border capsules)
            out.clear();
            SnowSimulation.emitStaticGarlandForScene(out, 960.0, 540.0, scene);
            if (scene >= 2) {
                assertTrue(out.count() > 100);
            } else {
                assertEquals(0, out.count());
            }
            assertAllFinite(out);
        }

        // Verify INSANE mode produces more flakes than standard Blizzard
        SnowSimulation simBlizzard = new SnowSimulation(960.0, 540.0, 7L);
        SnowSimulation simInsane = new SnowSimulation(960.0, 540.0, 7L);
        SnowfallPrefs.State stBliz = prefs.applyVibePreset(0);
        stBliz = new SnowfallPrefs.State(2, 2, 3, 0, false, false, false, false, 0, false, 4, 0, 0, 0, 0, 0, 0, 0, 0);
        SnowfallPrefs.State stInsane = new SnowfallPrefs.State(2, 2, 7, 0, false, false, false, false, 0, false, 4, 0, 0, 0, 0, 0, 0, 0, 0);
        simBlizzard.step(0.05, stBliz);
        simInsane.step(0.05, stInsane);
        assertTrue(simInsane.activeFlakeCount() > simBlizzard.activeFlakeCount() * 1.5);

        // Verify all 6 Santa tricks produce distinct finite scenes
        sim.sendSleighNow();
        sim.time = sim.visit + 9.0;
        sim.trickSeed = 0.5;
        SnowfallPrefs.State sleighOnly = new SnowfallPrefs.State(
            2, 0, 8, 0, false, true, true, false, 0, false, 4, 0, 0, 0, 0, 0, 0, 0, 0
        );
        int[] counts = new int[7];
        for (int tr = 1; tr <= 6; tr++) {
            sim.trick = tr;
            out.clear();
            sim.emitOutdoorPrimitives(out, sleighOnly);
            assertTrue(out.count() > 30);
            assertAllFinite(out);
            counts[tr] = out.count();
        }
        // Comet, Rainbow, and Fireworks tricks emit extra trail/explosion primitives
        assertTrue(counts[2] > counts[1]);
        assertTrue(counts[5] > counts[1]);
        assertTrue(counts[6] > counts[3]);
    }

    @Test
    public void holidayAudioSynthesizesWarmStereoMusicAndFireplaceWithoutClipping() {
        SnowfallPrefs prefs = new SnowfallPrefs();
        HolidayAudioEngine engine = new HolidayAudioEngine(prefs);
        short[] pcm = new short[2048 * 2];

        // Test all 4 active music styles + fireplace crackle + wind
        for (int style = 0; style < 4; style++) {
            SnowfallPrefs.State opt = new SnowfallPrefs.State(
                0, 3, 7, 7, true, true, true, true,
                0, false, style, (style % 8) + 1, 4, 3, 2,
                0L, 0L, 0L, 0L
            );
            long energy = 0;
            long stereoDiff = 0;
            int peak = 0;
            for (int block = 0; block < 12; block++) {
                engine.synthesizeBlock(pcm, 2048, opt);
                for (int i = 0; i < 2048; i++) {
                    int l = pcm[i * 2];
                    int r = pcm[i * 2 + 1];
                    energy += (long) l * l + (long) r * r;
                    stereoDiff += Math.abs(l - r);
                    peak = Math.max(peak, Math.max(Math.abs(l), Math.abs(r)));
                }
            }
            assertTrue("Expected audible music/fireplace in style " + style, energy > 1_000_000L);
            assertTrue("Expected true stereo spread in style " + style, stereoDiff > 10_000L);
            assertTrue("Soft limiter must prevent harsh digital clipping", peak <= 30_500);
        }

        // Verify complete silence after fade-out when music, crackle, and wind are all Off
        SnowfallPrefs.State silentOpt = new SnowfallPrefs.State(
            3, 0, 8, 0, false, false, false, false,
            0, false, 4, 0, 0, 0, 0,
            0L, 0L, 0L, 0L
        );
        for (int block = 0; block < 20; block++) {
            engine.synthesizeBlock(pcm, 2048, silentOpt);
        }
        int silentPeak = 0;
        for (short s : pcm) {
            silentPeak = Math.max(silentPeak, Math.abs((int) s));
        }
        assertTrue("Expected near-zero silence when all audio off, got peak=" + silentPeak, silentPeak <= 2);
    }

    private static void assertAllFinite(PrimBuffer buf) {
        float[] raw = buf.rawArray();
        int limit = buf.count() * PrimBuffer.FLOATS_PER_PRIM;
        for (int i = 0; i < limit; i++) {
            assertFalse("Non-finite float at index " + i, Float.isNaN(raw[i]) || Float.isInfinite(raw[i]));
        }
    }
}
