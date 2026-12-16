package app.shuv.snowfall.tv;

/**
 * Complete GPU-primitive simulation for Snowfall Google TV:
 * - All 8 Snowfall Rune weather physics modes (incl. mode 7 INSANE whiteout) + Off
 * - All 16 Christmas Light Show modes (incl. Cyberfrost, Peppermint, Fire & Ice, Rave, Meteor, Grand Tour)
 * - Santa & reindeer team (Rudolph's glowing bulb nose!) + all 6 sleigh tricks
 * - Dancing winter characters (penguins, top-hat snowman, gift-carrying raccoon)
 * - Fireplace rising glowing embers when hearth scenes are active
 */
public final class SnowSimulation {

    public static final double TAU = Math.PI * 2.0;
    public static final double PARADE_DURATION = 12.0;

    private static final double[] DENSITY = {
        0.46, 1.0, 1.85, 2.6, 0.72, 1.45, 1.32, 5.4, 0.0
    };

    private static final int[] FESTIVE = {
        0xff3356, 0xffc239, 0x22ed94, 0x51bfff, 0xff608c, 0xffdd75
    };
    private static final int[] FROST = {
        0x52caff, 0xd8fbff, 0x9b83ff, 0x4af7dc
    };
    private static final int[] PASTEL = {
        0xff6962, 0xffd275, 0x83e0c7, 0xffe7a2
    };
    private static final int[] SPECTRUM = {
        0xff285a, 0xff962a, 0xffea60, 0x44f885, 0x37d7ff, 0x847aff, 0xff65e3
    };
    private static final int[] PEPPERMINT = {
        0xff143c, 0xfff8ee, 0x26f7a3
    };
    private static final int[] RAVE = {
        0xff1e56, 0x00ffa3, 0xffe600, 0x00d9ff, 0xb84dff, 0xff6b00
    };
    private static final int[] TOUR_ORDER = {
        6, 3, 11, 7, 13, 9, 12, 2, 5, 15, 4, 8, 14, 1
    };

    // Exact camera-projected [u, v] coordinates of the 50 bulb sockets on our Cycles 3D Yule Room garlands & Christmas tree!
    private static final float[][] YULE_3D_BULBS = {
        // 24 Mantel 3D pine garland bulbs
        {0.10499f, 0.34240f}, {0.12589f, 0.36407f}, {0.14688f, 0.38584f}, {0.16872f, 0.38584f},
        {0.19127f, 0.36407f}, {0.21371f, 0.34240f}, {0.23545f, 0.34240f}, {0.25665f, 0.36407f},
        {0.27794f, 0.38584f}, {0.29978f, 0.38584f}, {0.32202f, 0.36407f}, {0.34417f, 0.34240f},
        {0.36591f, 0.34240f}, {0.38740f, 0.36407f}, {0.40899f, 0.38584f}, {0.43083f, 0.38584f},
        {0.45278f, 0.36407f}, {0.47463f, 0.34240f}, {0.49638f, 0.34240f}, {0.51816f, 0.36407f},
        {0.54004f, 0.38584f}, {0.56189f, 0.38584f}, {0.58354f, 0.36407f}, {0.60509f, 0.34240f},
        // 14 Window-header 3D pine garland bulbs
        {0.64835f, 0.09991f}, {0.67249f, 0.10994f}, {0.69680f, 0.12250f}, {0.72095f, 0.12811f},
        {0.74469f, 0.12250f}, {0.76808f, 0.10994f}, {0.79149f, 0.09991f}, {0.81535f, 0.09991f},
        {0.83977f, 0.10994f}, {0.86442f, 0.12250f}, {0.88873f, 0.12811f}, {0.91232f, 0.12250f},
        {0.93536f, 0.10994f}, {0.95849f, 0.09991f},
        // 12 Left 3D Christmas Tree bough bulbs
        {0.02360f, 0.36094f}, {0.02803f, 0.44873f}, {0.04760f, 0.53693f}, {0.01978f, 0.54024f},
        {0.05022f, 0.62784f}, {0.07129f, 0.71066f}, {0.03762f, 0.72654f}, {0.07237f, 0.80666f},
        {0.01938f, 0.83089f}, {0.09468f, 0.88219f}, {0.05571f, 0.91546f}, {0.09449f, 0.96500f}
    };

    // Exact camera-projected [u, v] coordinates of the 32 bulb sockets on Scene 1's 3D Bay Window garland!
    private static final float[][] BAY_3D_BULBS = {
        {0.02559f, 0.03445f}, {0.05620f, 0.05186f}, {0.08681f, 0.07121f}, {0.11741f, 0.07529f},
        {0.14802f, 0.06049f}, {0.17863f, 0.03995f}, {0.20923f, 0.03194f}, {0.23984f, 0.04357f},
        {0.27045f, 0.06451f}, {0.30105f, 0.07614f}, {0.33166f, 0.06813f}, {0.36227f, 0.04759f},
        {0.39288f, 0.03279f}, {0.42348f, 0.03687f}, {0.45409f, 0.05622f}, {0.48470f, 0.07363f},
        {0.51530f, 0.07363f}, {0.54591f, 0.05622f}, {0.57652f, 0.03687f}, {0.60712f, 0.03279f},
        {0.63773f, 0.04759f}, {0.66834f, 0.06813f}, {0.69895f, 0.07614f}, {0.72955f, 0.06451f},
        {0.76016f, 0.04357f}, {0.79077f, 0.03194f}, {0.82137f, 0.03995f}, {0.85198f, 0.06049f},
        {0.88259f, 0.07529f}, {0.91319f, 0.07121f}, {0.94380f, 0.05186f}, {0.97441f, 0.03445f}
    };

    // SplitMix64 RNG
    private long rngState;

    public double width;
    public double height;
    public double time;
    public double age = 28.0;
    public double windPhase;

    public double visit;
    public int trick;
    public double trickSeed;

    public double paradeAt;
    public double paradeX = 0.5;
    public int paradeScene;

    // SoA snowflake arrays for zero GC pressure on Android TV
    private static final int MAX_FLAKES = 8500;
    private int flakeCount;
    private final double[] fx = new double[MAX_FLAKES];
    private final double[] fy = new double[MAX_FLAKES];
    private final double[] fz = new double[MAX_FLAKES];
    private final double[] fPhase = new double[MAX_FLAKES];
    private final double[] fSpeed = new double[MAX_FLAKES];
    private final double[] fVx = new double[MAX_FLAKES];
    private final double[] fVy = new double[MAX_FLAKES];

    // Hearth ember particles
    private static final int MAX_EMBERS = 64;
    private final double[] ex = new double[MAX_EMBERS];
    private final double[] ey = new double[MAX_EMBERS];
    private final double[] eLife = new double[MAX_EMBERS];
    private final double[] eSpeed = new double[MAX_EMBERS];
    private final double[] ePhase = new double[MAX_EMBERS];

    // Scratch bulb struct (r, g, b, power)
    private final float[] bulbScratch = new float[4];
    private final double[] outdoorRect = new double[4];
    // Light evaluation can run on different GL threads for the app and the dream.
    // Keep a separate blend buffer for each layer of the Grand tour.
    private static final ThreadLocal<float[]> TOUR_BLEND = ThreadLocal.withInitial(() -> new float[4]);
    private static final ThreadLocal<float[]> COLOR_BLEND = ThreadLocal.withInitial(() -> new float[4]);

    public SnowSimulation(double width, double height, long seed) {
        this.rngState = seed ^ 0x9e3779b97f4a7c15L;
        this.width = Math.max(1.0, width);
        this.height = Math.max(1.0, height);
        this.windPhase = nextF64() * TAU;
        for (int i = 0; i < MAX_EMBERS; i++) {
            ex[i] = nextF64();
            ey[i] = nextF64();
            eLife[i] = nextF64();
            eSpeed[i] = 0.25 + 0.55 * nextF64();
            ePhase[i] = nextF64() * TAU;
        }
        planFlight(8.0 + nextF64() * 5.0);
        planParade(4.0 + nextF64() * 4.0);
    }

    private long nextU64() {
        rngState += 0x9e3779b97f4a7c15L;
        long z = rngState;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    private double nextF64() {
        return (nextU64() >>> 11) * (1.0 / (1L << 53));
    }

    public void resize(double w, double h) {
        double nw = Math.max(1.0, w);
        double nh = Math.max(1.0, h);
        if (Math.abs(width - nw) < 0.5 && Math.abs(height - nh) < 0.5) return;
        double sx = nw / width;
        double sy = nh / height;
        width = nw;
        height = nh;
        for (int i = 0; i < flakeCount; i++) {
            fx[i] = mod(fx[i] * sx, nw);
            fy[i] = clamp(fy[i] * sy, -4.0, nh);
        }
    }

    public void clearDrifts() {
        age = 0.0;
    }

    public void sendSleighNow() {
        planFlight(time);
    }

    public void startPartyNow() {
        planParade(time);
    }

    private void planFlight(double when) {
        visit = when;
        trickSeed = nextF64();
        trick = 1 + ((trick + (int) (5.0 * nextF64())) % 6);
    }

    private void planParade(double when) {
        paradeAt = when;
        paradeX = 0.24 + 0.52 * nextF64();
        paradeScene = (paradeScene + 1 + (int) (2.0 * nextF64())) % 3;
    }

    public double flightProgress() {
        return (time - visit) / 18.0;
    }

    public double groundAmplitude(double regionH) {
        return Math.min(regionH * 0.032, 26.0) * (1.0 - Math.exp(-age / 32.0));
    }

    public double groundDepth(double x, double regionH) {
        double p = windPhase;
        return groundAmplitude(regionH) * (
            0.66
                + 0.15 * Math.sin(x * 0.024 + p)
                + 0.115 * Math.cos(x * 0.011 - p)
                + 0.05 * Math.sin(x * 0.077 + p)
                + 0.025 * Math.cos(x * 0.145)
        );
    }

    /**
     * Outdoor snow viewport for the active scene: [left, top, right, bottom].
     * Scene 0 (Yule Log Hearth): right-side cabin window pane.
     * Scene 1 (Cabin Window & Hearth): panoramic picture window above the sill.
     * Scene 2 & 3 (Aurora Cabin / Midnight Skyline): full screen.
     */
    public void getOutdoorRect(int scene, double[] out4) {
        if (scene == 0) {
            out4[0] = width * 0.640;
            out4[1] = height * 0.132;
            out4[2] = width * 0.932;
            out4[3] = height * 0.752;
        } else if (scene == 1) {
            out4[0] = width * 0.035;
            out4[1] = height * 0.042;
            out4[2] = width * 0.965;
            out4[3] = height * 0.905;
        } else {
            out4[0] = 0.0;
            out4[1] = 0.0;
            out4[2] = width;
            out4[3] = height;
        }
    }

    public int activeFlakeCount() {
        return flakeCount;
    }

    public void step(double dtSeconds, SnowfallPrefs.State opt) {
        double dt = clamp(dtSeconds, 0.0, 0.1);
        time += dt;

        if (time > visit + 18.0) {
            planFlight(time + 34.0 + 52.0 * nextF64());
        }
        if (time > paradeAt + PARADE_DURATION) {
            planParade(time + 22.0 + 36.0 * nextF64());
        }

        // Step hearth embers
        if (opt.hasFireplace() && opt.fireLevel > 0) {
            double rate = 0.35 + 0.25 * opt.fireLevel;
            for (int i = 0; i < MAX_EMBERS; i++) {
                eLife[i] += dt * eSpeed[i] * rate;
                if (eLife[i] >= 1.0) {
                    eLife[i] -= Math.floor(eLife[i]);
                    ex[i] = nextF64();
                    ePhase[i] = nextF64() * TAU;
                }
            }
        }

        int intensity = opt.weather;
        if (intensity >= 8) {
            flakeCount = 0;
            return;
        }

        double[] rect = outdoorRect;
        getOutdoorRect(opt.scene, rect);
        double rw = Math.max(40.0, rect[2] - rect[0]);
        double rh = Math.max(40.0, rect[3] - rect[1]);

        double factor = DENSITY[clampInt(intensity, 0, DENSITY.length - 1)];
        age = Math.min(150.0, age + dt * factor);

        int maxCap = intensity == 7 ? 3200 : 2200;
        // Bound the per-frame cost on Chromecast and TV GPUs.
        int target = (int) clamp(rw * rh * factor / 1350.0, 24.0, maxCap);
        if (opt.potato) {
            target = Math.max(16, Math.min(intensity == 7 ? 650 : 360, target / 3));
        }

        while (flakeCount < target) {
            int idx = flakeCount++;
            double z = nextF64();
            double spd = (20.0 + z * 56.0) * (0.8 + 0.4 * nextF64());
            fx[idx] = nextF64() * rw;
            fy[idx] = nextF64() * rh;
            fz[idx] = z;
            fPhase[idx] = nextF64() * TAU;
            fSpeed[idx] = spd;
            fVx[idx] = 0.0;
            fVy[idx] = spd;
        }
        if (flakeCount > target) {
            flakeCount = target;
        }

        double breeze = 9.0
            + 13.0 * Math.sin(time * 0.23 + windPhase)
            + 5.0 * Math.sin(time * 0.61);
        double gust = 0.5 + 0.5 * Math.sin(time * 2.15 + windPhase + 0.9 * Math.sin(0.73 * time));
        double squall = 0.5 + 0.5 * Math.sin(time * 1.31 + windPhase + 0.7 * Math.sin(0.48 * time));
        double cellWidth = rw / (2.0 * Math.max(1.0, Math.round(rw / (2.0 * rh))));
        double cellHeight = rh / Math.max(1.0, Math.round(rh / cellWidth));
        double shake = 0.5 + 0.5 * Math.cos(0.81 * time + windPhase);
        double spin = Math.min(190.0, 0.9 * Math.min(cellWidth, cellHeight)) * (0.3 + 0.7 * shake * shake);

        for (int i = 0; i < flakeCount; i++) {
            double z = fz[i];
            double ph = fPhase[i];
            double sway = Math.sin(time * (0.7 + 0.5 * z) + ph);
            double vx = breeze * (0.6 + 0.7 * z) + sway * (9.0 + z * 10.0);
            double vy = fSpeed[i] * (1.0 + 0.08 * Math.sin(time * 1.4 + ph));

            switch (intensity) {
                case 3: { // Blizzard
                    double band = 0.5 + 0.5 * Math.sin(fy[i] / 105.0 - time * 1.9 + windPhase);
                    vx += (100.0 + 245.0 * squall + 95.0 * band) * (0.42 + 0.72 * z);
                    vy *= 1.45 + 0.75 * band;
                    break;
                }
                case 4: { // Powder puff
                    vx = 0.7 * vx + 14.0 * sway;
                    vy *= 0.58 + 0.14 * Math.cos(time * 1.6 + ph);
                    break;
                }
                case 5: { // Diamond dust
                    vx *= 0.62;
                    vy *= 0.47;
                    break;
                }
                case 6: { // Snow globe
                    double u = Math.PI * fx[i] / cellWidth + windPhase + 0.4 * Math.sin(time * 0.6);
                    double v = Math.PI * Math.max(0.0, fy[i]) / cellHeight;
                    double current = spin * (0.72 + 0.43 * z);
                    vx = 0.42 * vx + current * Math.sin(u) * Math.cos(v);
                    vy = 0.55 * vy - current * (cellHeight / cellWidth) * Math.cos(u) * Math.sin(v);
                    break;
                }
                case 7: { // INSANE whiteout!
                    double band1 = 0.5 + 0.5 * Math.sin(fy[i] / 85.0 - time * 2.8 + windPhase);
                    double band2 = 0.5 + 0.5 * Math.cos(fy[i] / 42.0 + time * 3.7 - windPhase * 1.3);
                    double eddy = Math.sin(fx[i] * 0.013 + time * 2.9 + ph);
                    vx += (260.0 + 520.0 * gust + 210.0 * band1 + 110.0 * band2) * (0.48 + 0.92 * z);
                    vy = vy * (2.05 + 1.15 * band1) + 45.0 * eddy * (0.3 + z);
                    break;
                }
                default:
                    break;
            }

            fVx[i] = vx;
            fVy[i] = vy;
            fx[i] = mod(fx[i] + dt * vx, rw);
            fy[i] += dt * vy;

            if (fy[i] > rh) {
                fx[i] = nextF64() * rw;
                fy[i] = nextF64() < 0.22 ? nextF64() * rh : -4.0;
            }
        }
    }

    /**
     * Evaluates one of the 16 Christmas Light Show modes into out4 = [r, g, b, power].
     */
    public static void christmasLight(int index, int sideCount, int topCount, double time, int mode, float[] out4) {
        double distance = Math.abs(index - sideCount - (topCount - 1.0) * 0.5);
        lightScene(mode, index, distance, time, out4);
    }

    private static double wave(double cycles) {
        return 0.5 + 0.5 * Math.cos(TAU * cycles);
    }

    private static void setHex(int hex, float power, float[] out4) {
        out4[0] = ((hex >> 16) & 255) / 255f;
        out4[1] = ((hex >> 8) & 255) / 255f;
        out4[2] = (hex & 255) / 255f;
        out4[3] = clampF(power, 0f, 1f);
    }

    private static void lerpHex(int hexA, int hexB, float t, float power, float[] out4) {
        float u = clampF(t, 0f, 1f);
        float ar = ((hexA >> 16) & 255) / 255f;
        float ag = ((hexA >> 8) & 255) / 255f;
        float ab = (hexA & 255) / 255f;
        float br = ((hexB >> 16) & 255) / 255f;
        float bg = ((hexB >> 8) & 255) / 255f;
        float bb = (hexB & 255) / 255f;
        out4[0] = ar + (br - ar) * u;
        out4[1] = ag + (bg - ag) * u;
        out4[2] = ab + (bb - ab) * u;
        out4[3] = clampF(power, 0f, 1f);
    }

    private static void dissolve(float[] a, float[] b, double fade, float[] out4) {
        double c = clamp(fade, 0.0, 1.0);
        float f = (float) (c * c * (3.0 - 2.0 * c));
        out4[0] = a[0] + (b[0] - a[0]) * f;
        out4[1] = a[1] + (b[1] - a[1]) * f;
        out4[2] = a[2] + (b[2] - a[2]) * f;
        out4[3] = a[3] + (b[3] - a[3]) * f;
    }

    private static void classicPattern(int scene, int index, double distance, double t, float[] out4) {
        switch (scene) {
            case 0: {
                double p = wave(index / 10.0 - t * 1.25);
                setHex(FESTIVE[modInt(index, 6)], (float) (p * p), out4);
                break;
            }
            case 1: {
                double p = wave((index / 2) * 0.5 - t);
                int hex = ((index / 2) % 2 != 0) ? 0x1af595 : 0xff2445;
                setHex(hex, (float) (p * p), out4);
                break;
            }
            case 2: {
                double p = wave(distance / 15.0 - t);
                setHex(FROST[modInt(index, 4)], (float) (p * p), out4);
                break;
            }
            default: {
                double p = wave(index * 0.381966 + t * (0.75 + 0.125 * (index % 5)));
                float spark = (float) (p * p);
                setHex((index % 3 != 0) ? 0xffb331 : 0xffebaf, spark * spark, out4);
                break;
            }
        }
    }

    public static void lightScene(int mode, int index, double distance, double t, float[] out4) {
        switch (mode) {
            case 1: { // Gentle twinkle
                double w = wave(index * 0.381966 + t * 0.22);
                setHex(PASTEL[modInt(index, 4)], (float) (0.48 + 0.16 * w), out4);
                break;
            }
            case 2: { // Warm white
                setHex(0xffdc98, 0.74f, out4);
                break;
            }
            case 3: { // Candy cane
                double stripe = wave(index / 9.0 - t * 0.6);
                float red = (float) clamp((stripe - 0.25) * 2.0, 0.0, 1.0);
                lerpHex(0xfff6de, 0xff1039, red, (float) (0.6 + 0.36 * stripe), out4);
                break;
            }
            case 4: { // Aurora
                double fold = wave(index / 41.0 - t * 0.12 + 0.22 * wave(index / 17.0 + t * 0.08));
                double shimmer = wave(index / 13.0 + t * 0.32);
                lerpHex(0x9270ff, 0x29ffc1, (float) fold, 1f, out4);
                float sr = (0xbafffa >> 16 & 255) / 255f;
                float sg = (0xbafffa >> 8 & 255) / 255f;
                float sb = (0xbafffa & 255) / 255f;
                float sm = (float) (0.4 * shimmer);
                out4[0] += (sr - out4[0]) * sm;
                out4[1] += (sg - out4[1]) * sm;
                out4[2] += (sb - out4[2]) * sm;
                out4[3] = clampF((float) (0.29 + 0.42 * fold + 0.28 * shimmer), 0f, 1f);
                break;
            }
            case 5: { // Snow cascade
                double phase = distance / 21.0 - t * 0.68;
                double crest = wave(phase);
                crest *= crest;
                double tail = wave(phase + 0.18);
                lerpHex(0x5298ff, 0xeaffff, (float) crest, (float) (0.12 + 0.68 * crest * crest + 0.2 * tail), out4);
                break;
            }
            case 6: { // Rainbow chase
                double p = mod(index / 5.0 - t * 2.0, 7.0);
                int k = modInt((int) Math.floor(p), 7);
                float f = (float) (p - Math.floor(p));
                lerpHex(SPECTRUM[k], SPECTRUM[(k + 1) % 7], f, (float) (0.45 + 0.55 * wave(p)), out4);
                break;
            }
            case 7: { // Fireplace
                double ember = 0.48 * wave(index * 0.072 - t * 0.47)
                    + 0.31 * wave(index * 0.31 + t * 0.81)
                    + 0.21 * wave(index * 0.81 - t * 1.19);
                lerpHex(0xff3510, 0xffd165, (float) ember, (float) (0.18 + 0.81 * ember), out4);
                break;
            }
            case 8: { // Star sparkle
                double star = wave(index * 0.381966 + t * (0.28 + 0.053 * (index % 5)));
                star *= star;
                star *= star;
                star *= star;
                lerpHex(0xffb343, 0xfffbee, (float) star, (float) (0.21 + 0.79 * star), out4);
                break;
            }
            case 9: { // Christmas bells
                double beat = distance / 32.0 - t * 0.42;
                double v1 = wave(beat);
                v1 *= v1;
                double first = v1 * v1 * v1;
                double v2 = wave(beat + 0.31);
                v2 *= v2;
                double second = v2 * v2 * v2;
                lerpHex(0xf21f45, 0xffdf79, (float) first, (float) (0.21 + 0.78 * first + 0.51 * second), out4);
                break;
            }
            case 10: { // Grand tour
                double tt = mod(Math.max(0.0, t), 84.0);
                int k = (int) (tt / 6.0);
                double local = tt - 6.0 * k;
                lightScene(TOUR_ORDER[k % TOUR_ORDER.length], index, distance, local + 2.0, out4);
                if (local <= 4.0) return;
                float[] b = TOUR_BLEND.get();
                lightScene(TOUR_ORDER[(k + 1) % TOUR_ORDER.length], index, distance, local - 4.0, b);
                dissolve(out4, b, (local - 4.0) * 0.5, out4);
                break;
            }
            case 11: { // Cyberfrost
                double pulse = wave(index / 12.0 - t * 1.15);
                double sub = wave(index / 5.0 + t * 0.45);
                float glint = (float) (sub * sub * sub);
                lerpHex(0x00f0ff, 0xff2a9d, (float) pulse, 1f, out4);
                float wg = glint * 0.65f;
                out4[0] += (0.91f - out4[0]) * wg;
                out4[1] += (0.985f - out4[1]) * wg;
                out4[2] += (1.0f - out4[2]) * wg;
                out4[3] = clampF((float) (0.35 + 0.45 * pulse + 0.2 * glint), 0f, 1f);
                break;
            }
            case 12: { // Peppermint swirl
                double p = mod(index / 3.0 - t * 1.4, 3.0);
                int k = modInt((int) Math.floor(p), 3);
                float f = (float) (p - Math.floor(p));
                float sf = f * f * (3f - 2f * f);
                double glint = wave(index * 0.381966 + t * 0.85);
                lerpHex(PEPPERMINT[k], PEPPERMINT[(k + 1) % 3], sf, (float) (0.48 + 0.52 * glint * glint), out4);
                break;
            }
            case 13: { // Fire & ice
                double w1 = wave(distance / 18.0 - t * 0.72);
                double w2 = wave(distance / 14.0 + t * 0.54);
                float[] fire = out4;
                float[] ice = COLOR_BLEND.get();
                lerpHex(0xff3b14, 0xffcc44, (float) w1, 1f, fire);
                lerpHex(0x1e78ff, 0x9cf6ff, (float) w2, 1f, ice);
                float mixT = (float) wave(index / 16.0 + t * 0.28);
                float clash = (float) Math.sqrt(w1 * w2);
                out4[0] = fire[0] + (ice[0] - fire[0]) * mixT;
                out4[1] = fire[1] + (ice[1] - fire[1]) * mixT;
                out4[2] = fire[2] + (ice[2] - fire[2]) * mixT;
                float cw = clash * 0.35f;
                out4[0] += (1f - out4[0]) * cw;
                out4[1] += (1f - out4[1]) * cw;
                out4[2] += (1f - out4[2]) * cw;
                out4[3] = clampF(0.28f + 0.72f * clash, 0f, 1f);
                break;
            }
            case 14: { // Holiday rave
                double phase = mod(t * 0.8 + index / 7.0, 6.0);
                int k = modInt((int) Math.floor(phase), 6);
                float f = (float) (phase - Math.floor(phase));
                float sf = f * f * (3f - 2f * f);
                double beat = wave(t * 1.15 - index * 0.08);
                float kick = (float) (beat * beat * beat);
                lerpHex(RAVE[k], RAVE[(k + 1) % 6], sf, 0.25f + 0.75f * kick, out4);
                float kw = kick * 0.35f;
                out4[0] += (1f - out4[0]) * kw;
                out4[1] += (1f - out4[1]) * kw;
                out4[2] += (1f - out4[2]) * kw;
                break;
            }
            case 15: { // Meteor shower
                double pos = mod(index / 28.0 - t * 0.55, 1.0);
                double rise = clamp(pos / 0.16, 0.0, 1.0);
                double sr = rise * rise * (3.0 - 2.0 * rise);
                double decay = Math.max(0.0, pos - 0.16);
                double tail = sr * Math.exp(-decay * 5.5);
                double head = sr * Math.exp(-decay * 12.0);
                lerpHex(0x7a5cff, 0x4ecbff, (float) (tail * 0.85), (float) (0.12 + 0.88 * tail), out4);
                float hr = (0xfff7d6 >> 16 & 255) / 255f;
                float hg = (0xfff7d6 >> 8 & 255) / 255f;
                float hb = (0xfff7d6 & 255) / 255f;
                float hf = (float) head;
                out4[0] += (hr - out4[0]) * hf;
                out4[1] += (hg - out4[1]) * hf;
                out4[2] += (hb - out4[2]) * hf;
                break;
            }
            default: { // Classic show
                double tt = mod(t, 24.0);
                int scene = (int) (tt / 6.0);
                classicPattern(scene, index, distance, tt, out4);
                double fade = tt - 6.0 * scene - 5.0;
                if (fade > 0.0) {
                    float[] b = COLOR_BLEND.get();
                    classicPattern((scene + 1) % 4, index, distance, tt, b);
                    dissolve(out4, b, fade, out4);
                }
                break;
            }
        }
    }

    /**
     * Emits dynamic frame primitives:
     * 1) Outdoor snowflakes + Santa + winter parade inside the scene's outdoor viewport
     * 2) Mantel / border evergreen bulbs
     * 3) Rising hearth ember sparks when fireplace is active
     */
    public void emitOutdoorPrimitives(PrimBuffer out, SnowfallPrefs.State opt) {
        double[] rect = outdoorRect;
        getOutdoorRect(opt.scene, rect);
        double ox = rect[0];
        double oy = rect[1];
        double rw = Math.max(40.0, rect[2] - rect[0]);
        double rh = Math.max(40.0, rect[3] - rect[1]);

        // 1. Santa + tricks
        double flight = flightProgress();
        if (opt.sleigh && flight > 0.0 && flight < 1.0) {
            emitSantaAndTricks(out, ox, oy, rw, rh, flight, opt.tricks ? trick : 0);
        }

        // 2. Winter parade characters
        double pt = time - paradeAt;
        if (opt.characters && pt >= 0.0 && pt < PARADE_DURATION) {
            emitParade(out, ox, oy, rw, rh, pt);
        }

        // 3. Weather flakes
        if (opt.weather < 8) {
            if (opt.weather == 7 && !opt.potato) emitMist(out, ox, oy, rw, rh);
            emitWeather(out, ox, oy, opt.weather, opt.potato);
        }
    }

    public void emitForegroundPrimitives(PrimBuffer out, SnowfallPrefs.State opt) {
        // Rising fireplace ember sparks
        if (opt.hasFireplace() && opt.fireLevel > 0) {
            emitHearthEmbers(out, opt.scene, opt.fireLevel);
        }

        // Evergreen bough bulbs (3D raytraced garlands in scenes 0 & 1; screen border in scenes 2 & 3)
        if (opt.garland) {
            if (opt.scene == 0) {
                emitProjected3DBulbs(out, YULE_3D_BULBS, opt.lights, opt.potato);
            } else if (opt.scene == 1) {
                emitProjected3DBulbs(out, BAY_3D_BULBS, opt.lights, opt.potato);
            } else {
                emitBorderBulbs(out, opt.lights, opt.potato);
            }
        }
    }

    private void emitProjected3DBulbs(PrimBuffer out, float[][] uvs, int mode, boolean potato) {
        int total = uvs.length;
        for (int i = 0; i < total; i++) {
            float bx = (float) (uvs[i][0] * width);
            float by = (float) (uvs[i][1] * height);
            christmasLight(i, 0, total, time, mode, bulbScratch);
            float power = bulbScratch[3];
            float halo = potato ? (8f + 8f * power) : (17f + 17f * power);
            out.bulb(bx, by, 3.0f, 4.2f, halo, power, bulbScratch[0], bulbScratch[1], bulbScratch[2], 0.14f + 0.76f * power);
        }
    }

    private void emitHearthEmbers(PrimBuffer out, int scene, int fireLevel) {
        // Rising incandescent sparks floating above the flames into the dark brick flue!
        double fx0, fx1, fyBase, fyTop;
        if (scene == 0) {
            fx0 = width * 0.295;
            fx1 = width * 0.445;
            fyBase = height * 0.720;
            fyTop = height * 0.485;
        } else {
            fx0 = width * 0.055;
            fx1 = width * 0.215;
            fyBase = height * 0.855;
            fyTop = height * 0.685;
        }
        int count = 8 + fireLevel * 8;
        for (int i = 0; i < count && i < MAX_EMBERS; i++) {
            double life = eLife[i];
            double u = ex[i];
            double swirl = Math.sin(life * 8.5 + ePhase[i]) * (5.0 + 11.0 * life);
            float x = (float) (fx0 + u * (fx1 - fx0) + swirl);
            float y = (float) (fyBase - life * (fyBase - fyTop));
            float fade = (float) ((1.0 - life) * Math.min(1.0, life * 5.0));
            float r = (float) (0.7 + 1.0 * (1.0 - life));
            int col = (i % 2 == 0) ? 0xfff6c4 : 0xffbe58;
            out.oval(x, y, r, r, col, fade * 0.90f, 0.75f);
        }
    }

    public static void emitStaticGarlandForScene(PrimBuffer out, double w, double h, int scene) {
        final int C_STEM = 0x173831;
        final int C_DARK = 0x20594a;
        final int C_MID = 0x477e60;
        final int C_LIGHT = 0x80a67a;
        final int C_SOCKET = 0x203831;

        if (scene == 0 || scene == 1) {
            // Scenes 0 & 1 already feature real 3D Cycles-raytraced pine garlands with pinecones,
            // holly berries & velvet bows baked into yule_base.webp / bay_base.webp!
            return;
        }

        // Scenes 1, 2, 3: Top, Left, Right border evergreen garland
        int sideCount = Math.max(0, (int) Math.round((h - 20.0) / 24.0));
        int topCount = Math.max(0, (int) Math.round((w - 12.0) / 24.0));

        for (int edge = 0; edge < 3; edge++) {
            boolean top = edge == 0;
            double len = top ? w : h;
            double swags = Math.max(1.0, Math.round(len / 210.0));
            for (double u = 0.0; u < len; u += 2.2) {
                double w1 = Math.sin(Math.PI * swags * u / len);
                double w2 = Math.sin(Math.PI * swags * (u + 2.2) / len);
                double v1 = 5.0 + (top ? 6.0 : 2.5) * w1 * w1;
                double v2 = 5.0 + (top ? 6.0 : 2.5) * w2 * w2;
                double r = 5.0 + 2.0 * Math.sin(3.7 * u);
                emitEdgeCapsule(out, edge, w, u, v1, u + 2.2, v2, 3.0f, C_STEM);
                emitEdgeCapsule(out, edge, w, u, v1, u + r, v1 + r, 1.6f, C_DARK);
                emitEdgeCapsule(out, edge, w, u, v1, u + r * 1.4, v1 - r * 0.83, 1.8f, C_MID);
                emitEdgeCapsule(out, edge, w, u, v1, u + r, v1 + 0.43 * r, 1.0f, C_LIGHT);
            }
            double start = top ? 6.0 : 20.0;
            double end = top ? len - 6.0 : len;
            int count = top ? topCount : sideCount;
            for (int i = 0; i < count; i++) {
                double bu = start + (i + 0.5) * (end - start) / count;
                double wave = Math.sin(Math.PI * swags * bu / len);
                double bv = 5.0 + (top ? 6.0 : 2.5) * wave * wave + 6.0;
                emitEdgeCapsule(out, edge, w, bu, bv - 5.0, bu, bv, 2.0f, C_SOCKET);
            }
        }
    }

    private static void emitEdgeCapsule(
        PrimBuffer out, int edge, double w,
        double u1, double v1, double u2, double v2, float weight, int color
    ) {
        float x1 = (float) (edge == 0 ? u1 : (edge == 1 ? v1 : w - v1));
        float y1 = (float) (edge == 0 ? v1 : u1);
        float x2 = (float) (edge == 0 ? u2 : (edge == 1 ? v2 : w - v2));
        float y2 = (float) (edge == 0 ? v2 : u2);
        out.capsule(x1, y1, x2, y2, weight, color, 1f);
    }

    private void emitMantelAndWindowBulbs(PrimBuffer out, int mode, boolean potato) {
        double mLeft = width * 0.038;
        double mRight = width * 0.605;
        double mY = height * 0.272;
        double mLen = mRight - mLeft;
        int mCount = Math.max(8, (int) Math.round(mLen / 22.0));

        double wLeft = width * 0.648;
        double wRight = width * 0.962;
        double wY = height * 0.108;
        double wLen = wRight - wLeft;
        int wCount = Math.max(5, (int) Math.round(wLen / 24.0));

        int total = mCount + wCount;
        for (int i = 0; i < mCount; i++) {
            double u = (i + 0.5) * mLen / mCount;
            double wave = Math.sin(Math.PI * 4.0 * u / mLen);
            float bx = (float) (mLeft + u);
            float by = (float) (mY + 13.0 * wave * wave + 6.5);
            christmasLight(i, 0, total, time, mode, bulbScratch);
            float power = bulbScratch[3];
            float halo = potato ? (7f + 7f * power) : (15f + 15f * power);
            out.bulb(bx, by, 2.9f, 3.9f, halo, power, bulbScratch[0], bulbScratch[1], bulbScratch[2], 0.12f + 0.74f * power);
        }
        for (int i = 0; i < wCount; i++) {
            double u = (i + 0.5) * wLen / wCount;
            double wave = Math.sin(Math.PI * 2.0 * u / wLen);
            float bx = (float) (wLeft + u);
            float by = (float) (wY + 8.0 * wave * wave + 6.0);
            christmasLight(mCount + i, 0, total, time, mode, bulbScratch);
            float power = bulbScratch[3];
            float halo = potato ? (6f + 6f * power) : (13f + 13f * power);
            out.bulb(bx, by, 2.6f, 3.5f, halo, power, bulbScratch[0], bulbScratch[1], bulbScratch[2], 0.10f + 0.70f * power);
        }
    }

    private void emitBorderBulbs(PrimBuffer out, int mode, boolean potato) {
        int sideCount = Math.max(0, (int) Math.round((height - 20.0) / 24.0));
        int topCount = Math.max(0, (int) Math.round((width - 12.0) / 24.0));

        for (int edge = 0; edge < 3; edge++) {
            boolean top = edge == 0;
            double len = top ? width : height;
            double swags = Math.max(1.0, Math.round(len / 210.0));
            double start = top ? 6.0 : 20.0;
            double end = top ? len - 6.0 : len;
            int count = top ? topCount : sideCount;
            float rx = top ? 2.7f : 3.7f;
            float ry = top ? 3.7f : 2.7f;

            for (int i = 0; i < count; i++) {
                double u = start + (i + 0.5) * (end - start) / count;
                double wave = Math.sin(Math.PI * swags * u / len);
                double v = 5.0 + (top ? 6.0 : 2.5) * wave * wave + 6.0;
                float x = (float) (top ? u : (edge == 1 ? v : width - v));
                float y = (float) (top ? v : u);
                int index = (edge == 1)
                    ? (sideCount - 1 - i)
                    : (sideCount + i + (top ? 0 : topCount));

                christmasLight(index, sideCount, topCount, time, mode, bulbScratch);
                float power = bulbScratch[3];
                float halo = potato ? (6f + 6f * power) : (14f + 14f * power);
                float glow = 0.10f + 0.72f * power;
                out.bulb(x, y, rx, ry, halo, power, bulbScratch[0], bulbScratch[1], bulbScratch[2], glow);
            }
        }
    }

    // Keep mist separate from falling flakes so it never blinks out on landing.
    private void emitMist(PrimBuffer out, double ox, double oy, double rw, double rh) {
        int count = (int) clamp(rw * rh / 40_000.0, 5.0, 48.0);
        for (int i = 0; i < count; i++) {
            double z = mod(i * 0.618034, 1.0);
            double phase = i * 2.4 + windPhase;
            double x = mod(i * 743.0 + time * (170.0 + 240.0 * z), rw + 320.0) - 160.0;
            double y = rh * (mod(i * 0.381966 + 0.2, 1.0) + 0.05 * Math.sin(phase + time * 0.7));
            float r = (float) (34.0 + z * 30.0);
            out.oval((float) (ox + x), (float) (oy + y), r * 1.45f, r * 0.72f,
                    0xeef7ff, (float) (0.085 + 0.065 * z), r * 0.9f);
        }
    }

    private void emitWeather(PrimBuffer out, double ox, double oy, int intensity, boolean potato) {
        for (int i = 0; i < flakeCount; i++) {
            float x = (float) (ox + fx[i]);
            float y = (float) (oy + fy[i]);
            double z = fz[i];
            float zf = (float) z;
            double ph = fPhase[i];

            switch (intensity) {
                case 3: { // Blizzard
                    double shutter = 0.009 + 0.014 * z;
                    float dx = (float) (fVx[i] * shutter);
                    float dy = (float) (fVy[i] * shutter);
                    out.capsule(x - dx, y - dy, x, y, (float) (0.65 + 1.25 * z), 0xcbeaff, (float) (0.19 + 0.35 * z));
                    float r = (float) (0.55 + 1.15 * z * z);
                    out.oval(x, y, r, r, 0xf8fdff, (float) (0.42 + 0.46 * z), 1.1f);
                    break;
                }
                case 4: { // Powder puff
                    float r = (float) (1.1 + 3.6 * z * z);
                    double ang = ph + time * (0.6 + z * 0.4);
                    float dx = 0.44f * r * (float) Math.cos(ang);
                    float dy = 0.44f * r * (float) Math.sin(ang);
                    out.oval(x, y, r, r, 0xcbe5ff, (float) (0.18 + 0.27 * z), 1.65f * r);
                    out.oval(x + dx, y + dy, 0.65f * r, 0.65f * r, 0xffffff, (float) (0.38 + 0.40 * z), r);
                    out.oval(x - dx, y - dy, 0.80f * r, 0.80f * r, 0xf7fcff, (float) (0.32 + 0.38 * z), 1.1f * r);
                    break;
                }
                case 5: { // Diamond dust
                    double glint = 0.5 + 0.5 * Math.cos(time * (1.65 + z * 1.7) + ph * 3.0);
                    glint *= glint;
                    glint *= glint;
                    glint *= glint;
                    int ice = ph < 1.2 ? 0xffe7b7 : 0xbbe8ff;
                    float r = (float) (0.65 + 0.68 * z + glint);
                    out.oval(x, y, r, r, ice, (float) (0.32 + 0.25 * z + 0.38 * glint), 1.2f);
                    double reach = glint * z * z;
                    if (reach > 0.08) {
                        float rad = (float) (1.0 + 7.0 * reach);
                        for (int k = 0; k < 3; k++) {
                            double a = ph + 0.36 * time + k * (Math.PI / 3.0);
                            float dx = rad * (float) Math.cos(a);
                            float dy = rad * (float) Math.sin(a);
                            out.capsule(x - dx, y - dy, x + dx, y + dy, 1.0f, ice, (float) (0.85 * reach));
                        }
                        out.oval(x, y, 1.1f, 1.1f, 0xffffff, (float) glint, 0.8f);
                    }
                    break;
                }
                case 6: { // Snow globe
                    float r = (float) (0.75 + 2.0 * z * z);
                    float dx = (float) (fVx[i] * 0.021);
                    float dy = (float) (fVy[i] * 0.021);
                    out.capsule(x - dx, y - dy, x, y, 1.3f * r, 0x9adcff, (float) (0.17 + 0.25 * z));
                    out.oval(x, y, r, r, 0xf9fdff, (float) (0.52 + 0.44 * z), potato ? 0.9f : (1.0f + zf));
                    break;
                }
                case 7: { // INSANE whiteout!
                    double shutter = 0.015 + 0.022 * z;
                    float dx = (float) (fVx[i] * shutter);
                    float dy = (float) (fVy[i] * shutter);
                    out.capsule(x - dx, y - dy, x, y, (float) (0.85 + 1.85 * z), 0xdaf0ff, (float) (0.28 + 0.48 * z));
                    float r = (float) (0.75 + 1.65 * z * z);
                    out.oval(x, y, r, r, 0xffffff, (float) (0.55 + 0.45 * z), 1.4f);
                    break;
                }
                default: {
                    if (!potato && z > 0.78) {
                        // Close foreground flake: delicate rotating 6-arm ice crystal!
                        float radius = (float) (2.4 + 2.2 * (z - 0.78) / 0.22);
                        float rot = (float) (ph + time * (0.35 + 0.45 * (i % 3)));
                        out.crystalFlake(x, y, radius, rot, 0xf8fcff, (float) (0.58 + 0.34 * z));
                    } else {
                        float radius = (float) (0.7 + 1.85 * z * z);
                        float blur = (float) (0.9 + z * z * 1.4);
                        out.oval(x, y, radius, radius, 0xf7fcff, (float) (0.4 + 0.52 * z), blur);
                    }
                    break;
                }
            }
        }
    }

    // =========================================================================
    // Santa, Reindeer & All 6 Sleigh Stunts
    // =========================================================================
    private void emitSantaAndTricks(
        PrimBuffer out, double ox, double oy, double rw, double rh, double flight, int activeTrick
    ) {
        double sScale = clamp(rw / 860.0, 0.52, 1.0);
        double routeW = rw / sScale + 200.0;
        double routeH = rh / sScale;
        double center = 0.4 + 0.2 * trickSeed;
        double radius = activeTrick == 4 ? Math.min(Math.min(routeW * 0.15, routeH * 0.105), 118.0) : 0.0;
        double rollTurns = activeTrick == 1 ? 1.0 : (activeTrick == 5 ? 2.0 : 0.0);
        double waveBoost = activeTrick == 5 ? 1.0 : 0.0;

        double d = flight * (routeW + TAU * radius);

        if (activeTrick == 2) {
            emitCometTrail(out, ox, oy, sScale, routeW, routeH, center, radius, rollTurns, waveBoost, d, flight);
        } else if (activeTrick == 3) {
            emitPresents(out, ox, oy, sScale, routeW, routeH, center, radius, rollTurns, waveBoost, flight);
        } else if (activeTrick == 5) {
            emitRainbowTrail(out, ox, oy, sScale, routeW, routeH, center, radius, rollTurns, waveBoost, d, flight);
        } else if (activeTrick == 6) {
            emitPresents(out, ox, oy, sScale, routeW, routeH, center, radius, rollTurns, waveBoost, flight);
            emitFireworks(out, ox, oy, sScale, routeW, routeH, center, radius, rollTurns, waveBoost, flight);
        }

        emitSantaSleigh(out, ox, oy, sScale, routeW, routeH, center, radius, rollTurns, waveBoost, d);
    }

    private static double routeRoll(double d, double routeW, double center, double rollTurns) {
        if (rollTurns <= 0.0) return 0.0;
        return rollTurns * TAU * ease(0.5 + (d / routeW - center) / 0.28);
    }

    private static void routeAt(
        double d, double routeW, double routeH, double center, double radius,
        double rollTurns, double waveBoost, double[] xy
    ) {
        double x = d;
        double dy = 0.0;
        if (radius > 0.0) {
            double angle = clamp((d - routeW * center) / radius, 0.0, TAU);
            x += radius * (Math.sin(angle) - angle);
            dy = radius * (Math.cos(angle) - 1.0);
        }
        double amp = 0.052 + 0.036 * waveBoost;
        double freq = 8.0 + 4.0 * waveBoost;
        double y = routeH * (0.22 + amp * Math.sin(freq * x / routeW));
        if (radius > 0.0) {
            y = Math.max(y, 2.0 * radius + 49.0);
        }
        double roll = routeRoll(d, routeW, center, rollTurns);
        y -= Math.min(routeH * 0.045, 48.0) * (1.0 - Math.cos(roll));
        xy[0] = x - 100.0;
        xy[1] = y + dy;
    }

    private static final class Frame3D {
        double x, y, dx, dy, sinR, cosR, size, ox, oy, scale;

        void init(
            double d, double ox, double oy, double scale,
            double routeW, double routeH, double center, double radius,
            double rollTurns, double waveBoost, double[] tmp
        ) {
            this.ox = ox;
            this.oy = oy;
            this.scale = scale;
            routeAt(d, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
            this.x = tmp[0];
            this.y = tmp[1];
            routeAt(d - 0.5, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
            double ax = tmp[0], ay = tmp[1];
            routeAt(d + 0.5, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
            double cx = tmp[0], cy = tmp[1];
            double ang = Math.atan2(cy - ay, cx - ax);
            this.dx = Math.cos(ang);
            this.dy = Math.sin(ang);
            double roll = routeRoll(d, routeW, center, rollTurns);
            this.sinR = Math.sin(roll);
            this.cosR = Math.cos(roll);
            this.size = 1.0 + 0.14 * sinR;
        }

        float px(double u, double v, double z) {
            double vr = cosR * v - sinR * z;
            return (float) (ox + scale * (x + size * (dx * u - dy * vr)));
        }

        float py(double u, double v, double z) {
            double vr = cosR * v - sinR * z;
            return (float) (oy + scale * (y + size * (dy * u + dx * vr)));
        }
    }

    private void emitCometTrail(
        PrimBuffer out, double ox, double oy, double sc,
        double routeW, double routeH, double center, double radius,
        double rollTurns, double waveBoost, double d, double flight
    ) {
        double power = ease((0.32 - Math.abs(flight - center)) / 0.10);
        if (power <= 0.0) return;
        double[] pt = new double[2];
        float scf = (float) sc;
        for (int i = 44; i >= 0; i--) {
            double u = i / 44.0;
            float q = (float) ((1.0 - u) * power);
            routeAt(d - 23.0 - 205.0 * u * power, routeW, routeH, center, radius, rollTurns, waveBoost, pt);
            double flicker = Math.sin(19.0 * u - 9.0 * time) + 0.6 * Math.sin(31.0 * u - 14.0 * time);
            float x = (float) (ox + sc * pt[0]);
            float y = (float) (oy + sc * (pt[1] + 8.0 + (2.0 + 8.0 * u) * flicker));
            out.oval(x, y, (4f + 9f * q) * scf, (4f + 9f * q) * scf, 0xff441b, 0.34f * q, 10f * scf);
            out.oval(x, y, (1f + 5f * q) * scf, (1f + 5f * q) * scf, 0xff8f19, 0.82f * q, 3.8f * scf);
            out.oval(x, y, (0.5f + 3f * q) * scf, (0.5f + 3f * q) * scf, 0xffed98, q * q, 1.6f * scf);
        }
        for (int i = 0; i < 30; i++) {
            double ageP = mod(i * 0.618034 + time * (0.64 + 0.05 * (i % 5)), 1.0);
            routeAt(d - 21.0 - ageP * 224.0 * power, routeW, routeH, center, radius, rollTurns, waveBoost, pt);
            float x = (float) (ox + sc * pt[0]);
            float y = (float) (oy + sc * (pt[1] + 7.0 + ageP * (28.0 * Math.sin(83.0 * i) + 10.0 * ageP)));
            float r = (float) ((1.7 - ageP) * sc);
            out.oval(x, y, r, r, (i % 2 == 1) ? 0xffbc32 : 0xfff7d6, (float) (power * (1.0 - ageP)), 0.8f);
        }
    }

    private void emitRainbowTrail(
        PrimBuffer out, double ox, double oy, double sc,
        double routeW, double routeH, double center, double radius,
        double rollTurns, double waveBoost, double d, double flight
    ) {
        final int[] BANDS = {0xff2a55, 0xff8c1a, 0xffe838, 0x26f784, 0x24d4ff, 0x7b61ff, 0xff5ce1};
        double power = ease((0.36 - Math.abs(flight - center)) / 0.12);
        if (power <= 0.0) return;
        double[] pt = new double[2];
        float scf = (float) sc;
        for (int i = 36; i >= 0; i--) {
            double u = i / 36.0;
            float q = (float) ((1.0 - u) * power);
            routeAt(d - 22.0 - 230.0 * u * power, routeW, routeH, center, radius, rollTurns, waveBoost, pt);
            double waveY = 6.0 * Math.sin(12.0 * u - 7.0 * time);
            float x = (float) (ox + sc * pt[0]);
            for (int b = 0; b < BANDS.length; b++) {
                double off = (b - 3.0) * (3.2 + 2.4 * u);
                float y = (float) (oy + sc * (pt[1] + 5.0 + off + waveY));
                out.oval(x, y, (2.6f + 3.2f * q) * scf, (1.9f + 1.8f * q) * scf, BANDS[b], 0.46f * q, 3.0f * scf);
            }
        }
    }

    private void emitPresents(
        PrimBuffer out, double ox, double oy, double sc,
        double routeW, double routeH, double center, double radius,
        double rollTurns, double waveBoost, double flight
    ) {
        final int[] COLORS = {0xe1274c, 0x018961, 0x6860d7, 0x007bb2, 0xefab27, 0xc21848};
        double[] pt = new double[2];
        float scf = (float) sc;
        for (int i = 0; i < COLORS.length; i++) {
            double launch = center + (i - 2.5) * 0.049;
            double ageP = (flight - launch) * 18.0;
            if (ageP < 0.0 || ageP >= 2.65) continue;
            routeAt(launch * routeW, routeW, routeH, center, radius, rollTurns, waveBoost, pt);
            double x = pt[0] - 13.0 + ageP * (routeW / 40.0 - 19.0 + 6.0 * Math.sin(7.0 * trickSeed + i));
            double y = pt[1] - 8.0 - (60 + 10 * (i % 3)) * ageP + 65.0 * ageP * ageP;
            double dir = (i % 2 == 0) ? 1.0 : -1.0;
            double ang = ageP * dir * (1.6 + 0.3 * i);
            double s = Math.sin(ang), c = Math.cos(ang);
            float alpha = (float) ease((2.65 - ageP) / 0.65);

            for (int j = -4; j <= 4; j += 2) {
                float x1 = (float) (ox + sc * (x + c * -5.0 - s * j));
                float y1 = (float) (oy + sc * (y + s * -5.0 + c * j));
                float x2 = (float) (ox + sc * (x + c * 5.0 - s * j));
                float y2 = (float) (oy + sc * (y + s * 5.0 + c * j));
                out.capsule(x1, y1, x2, y2, 2.5f * scf, COLORS[i], alpha);
            }
            int rib = (i % 2 == 1) ? 0xffdc68 : 0xfff6e4;
            out.capsule(
                (float) (ox + sc * (x - c * 5.0)), (float) (oy + sc * (y - s * 5.0)),
                (float) (ox + sc * (x + c * 5.0)), (float) (oy + sc * (y + s * 5.0)),
                1.6f * scf, rib, alpha
            );
            out.capsule(
                (float) (ox + sc * (x + s * 5.0)), (float) (oy + sc * (y - c * 5.0)),
                (float) (ox + sc * (x - s * 5.0)), (float) (oy + sc * (y + c * 5.0)),
                1.8f * scf, rib, alpha
            );
        }
    }

    private void emitFireworks(
        PrimBuffer out, double ox, double oy, double sc,
        double routeW, double routeH, double center, double radius,
        double rollTurns, double waveBoost, double flight
    ) {
        final int[] COLORS = {0xff2e63, 0x08d9d6, 0xffde59, 0x9b5de5, 0x52ff7f};
        double[] pt = new double[2];
        float scf = (float) sc;
        for (int burst = 0; burst < 4; burst++) {
            double launch = center - 0.14 + burst * 0.095;
            double ageP = (flight - launch) * 14.0;
            if (ageP < 0.0 || ageP >= 2.2) continue;
            routeAt(launch * routeW, routeW, routeH, center, radius, rollTurns, waveBoost, pt);
            double cx = pt[0] - 28.0 + 18.0 * Math.sin(trickSeed * 11.0 + burst);
            double cy = pt[1] - 24.0 - 26.0 * (burst % 2) - 18.0 * ageP + 14.0 * ageP * ageP;
            double rad = 8.0 + 46.0 * ease(ageP / 1.4);
            float fade = (float) ease((2.2 - ageP) / 0.8);
            int primary = COLORS[burst % COLORS.length];
            int secondary = COLORS[(burst + 2) % COLORS.length];

            for (int s = 0; s < 16; s++) {
                double ang = s * (TAU / 16.0) + trickSeed * 3.0 + burst * 0.4;
                double ca = Math.cos(ang), sa = Math.sin(ang);
                float px = (float) (ox + sc * (cx + ca * rad));
                float py = (float) (oy + sc * (cy + sa * rad));
                float tx = (float) (ox + sc * (cx + ca * rad * 0.62));
                float ty = (float) (oy + sc * (cy + sa * rad * 0.62));
                out.capsule(tx, ty, px, py, 1.8f * scf, (s % 2 == 0) ? primary : secondary, fade * 0.85f);
                out.oval(px, py, 2.2f * scf, 2.2f * scf, 0xfff9d6, fade, 2.0f * scf);
            }
        }
    }

    private void emitSantaSleigh(
        PrimBuffer out, double ox, double oy, double sc,
        double routeW, double routeH, double center, double radius,
        double rollTurns, double waveBoost, double d
    ) {
        final int RED = 0xb42134;
        final int GOLD = 0xffce71;
        final int DEER = 0x874531;
        final int FUR = 0xfff6e4;
        final int GREEN = 0x41744f;
        final int SKIN = 0xf3b68b;
        final int DARK = 0x422d28;
        final int ANTLER = 0x583224;

        double[] tmp = new double[2];
        float scf = (float) sc;
        Frame3D body = new Frame3D();
        body.init(d, ox, oy, sc, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
        double side = body.cosR >= 0.0 ? 1.0 : -1.0;

        // Gold stardust trail
        for (int k = 0; k < 16; k++) {
            routeAt(d - 28.0 - 5.2 * k, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
            float sx = (float) (ox + sc * tmp[0]);
            float sy = (float) (oy + sc * (tmp[1] + 11.0 + 4.5 * Math.sin(k * 0.8 + time * 3.2)));
            float a = Math.max(0.05f, 0.85f - k * 0.05f);
            out.oval(sx, sy, 3.5f * scf, 3.5f * scf, GOLD, a * 0.35f, 3.0f * scf);
            out.oval(sx, sy, 1.2f * scf, 1.2f * scf, 0xfff4c2, a, 0.8f);
        }

        // Far runner
        emitRunner(out, body, -side * 7.0, 0xac6525, scf);

        // Gift sack & Santa
        out.oval(body.px(-14, -3, 0), body.py(-14, -3, 0), 10f * scf, 11f * scf, GREEN, 1f, 0.75f);
        out.capsule(body.px(2, -3, 0), body.py(2, -3, 0), body.px(2, -9, 0), body.py(2, -9, 0), 20f * scf, RED, 1f);
        out.oval(body.px(4, -18, 0), body.py(4, -18, 0), 6f * scf, 6f * scf, SKIN, 1f, 0.75f);
        out.oval(body.px(6, -14, 0), body.py(6, -14, 0), 6f * scf, 6f * scf, FUR, 1f, 0.75f);
        out.capsule(body.px(-2, -22, 0), body.py(-2, -22, 0), body.px(7, -23, 0), body.py(7, -23, 0), 6f * scf, RED, 1f);
        out.capsule(body.px(-2, -22, 0), body.py(-2, -22, 0), body.px(-9, -18, 0), body.py(-9, -18, 0), 4f * scf, RED, 1f);
        out.oval(body.px(-10, -17, 0), body.py(-10, -17, 0), 2.5f * scf, 2.5f * scf, FUR, 1f, 0.75f);
        out.capsule(body.px(-2, -20, 0), body.py(-2, -20, 0), body.px(10, -21, 0), body.py(10, -21, 0), 2.5f * scf, FUR, 1f);
        out.oval(body.px(8, -18, 0), body.py(8, -18, 0), 1.1f * scf, 1.1f * scf, DARK, 1f, 0.75f);

        // Sleigh hull + gold trim + near runner
        double hz = side * 6.0;
        out.capsule(body.px(-19, 2, hz), body.py(-19, 2, hz), body.px(15, 2, hz), body.py(15, 2, hz), 16f * scf, RED, 1f);
        out.capsule(body.px(-23, -6, hz), body.py(-23, -6, hz), body.px(-18, 4, hz), body.py(-18, 4, hz), 6f * scf, RED, 1f);
        out.capsule(body.px(15, 3, hz), body.py(15, 3, hz), body.px(20, -4, hz), body.py(20, -4, hz), 5f * scf, RED, 1f);
        out.capsule(body.px(-20, 0, hz), body.py(-20, 0, hz), body.px(17, 0, hz), body.py(17, 0, hz), 2f * scf, GOLD, 1f);
        emitRunner(out, body, side * 7.0, GOLD, scf);

        // Golden reins
        float rx = body.px(11, -6, 0), ry = body.py(11, -6, 0);
        Frame3D stepF = new Frame3D();
        for (int i = 1; i <= 10; i++) {
            stepF.init(d + 11.0 + 6.0 * i, ox, oy, sc, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
            float nx = stepF.px(0, -6.0 - 0.05 * i * i, 0);
            float ny = stepF.py(0, -6.0 - 0.05 * i * i, 0);
            out.capsule(rx, ry, nx, ny, Math.max(1f, 1.1f * scf), GOLD, 1f);
            rx = nx;
            ry = ny;
        }

        // Reindeer pair (i == 1 is Rudolph in lead!)
        Frame3D deer = new Frame3D();
        for (int i = 0; i < 2; i++) {
            deer.init(d + 39.0 + i * 31.0, ox, oy, sc, routeW, routeH, center, radius, rollTurns, waveBoost, tmp);
            double b = -5.0 - i * 3.0 + 2.0 * Math.sin(time * 5.0 + i);
            for (int leg = -1; leg <= 1; leg += 2) {
                for (int pair = -1; pair <= 1; pair += 2) {
                    double reach = leg * (7.0 + pair * 4.0 * Math.sin(time * 7.0 + i));
                    float kx = deer.px(reach, 6.0 + b, pair * 3.0);
                    float ky = deer.py(reach, 6.0 + b, pair * 3.0);
                    float hx = deer.px(reach - 3.0, 10.0 + b, pair * 4.0);
                    float hy = deer.py(reach - 3.0, 10.0 + b, pair * 4.0);
                    out.capsule(deer.px(leg * 5.0, 1.0 + b, pair * 2.0), deer.py(leg * 5.0, 1.0 + b, pair * 2.0), kx, ky, 2f * scf, DEER, 1f);
                    out.capsule(kx, ky, hx, hy, 1.7f * scf, DEER, 1f);
                    out.oval(hx, hy, 1.1f * scf, 1.1f * scf, 0x3a2920, 1f, 0.75f);
                }
            }
            out.capsule(deer.px(-4, b, 0), deer.py(-4, b, 0), deer.px(4, b, 0), deer.py(4, b, 0), 10f * scf, DEER, 1f);
            out.oval(deer.px(-9, -2 + b, 0), deer.py(-9, -2 + b, 0), 2f * scf, 1.7f * scf, FUR, 1f, 0.75f);
            out.capsule(deer.px(5, b, 0), deer.py(5, b, 0), deer.px(9, -9 + b, 0), deer.py(9, -9 + b, 0), 5f * scf, DEER, 1f);
            out.capsule(deer.px(9.5, -10 + b, 0), deer.py(9.5, -10 + b, 0), deer.px(12.5, -10 + b, 0), deer.py(12.5, -10 + b, 0), 7f * scf, DEER, 1f);
            out.capsule(deer.px(9, -11 + b, 0), deer.py(9, -11 + b, 0), deer.px(5, -18 + b, 0), deer.py(5, -18 + b, 0), 1.5f * scf, ANTLER, 1f);
            out.capsule(deer.px(7, -14 + b, 0), deer.py(7, -14 + b, 0), deer.px(2, -15 + b, 0), deer.py(2, -15 + b, 0), 1.4f * scf, ANTLER, 1f);
            out.capsule(deer.px(10, -12 + b, 0), deer.py(10, -12 + b, 0), deer.px(11, -17 + b, 0), deer.py(11, -17 + b, 0), 1.3f * scf, ANTLER, 1f);
            out.oval(deer.px(12, -11 + b, 0), deer.py(12, -11 + b, 0), 1f * scf, 0.9f * scf, FUR, 1f, 0.75f);
            if (i == 1) {
                out.bulb(deer.px(16, -10 + b, 0), deer.py(16, -10 + b, 0), 2f * scf, 1.8f * scf, 11f * scf, 0.95f, 1f, 0.22f, 0.28f, 0.65f);
            } else {
                out.oval(deer.px(16, -10 + b, 0), deer.py(16, -10 + b, 0), 1.8f * scf, 1.6f * scf, 0x412f2a, 1f, 0.75f);
            }
        }
    }

    private static void emitRunner(PrimBuffer out, Frame3D body, double z, int color, float scf) {
        out.capsule(body.px(-19, 15, z), body.py(-19, 15, z), body.px(18, 15, z), body.py(18, 15, z), 2f * scf, color, 1f);
        out.capsule(body.px(18, 15, z), body.py(18, 15, z), body.px(23, 11, z), body.py(23, 11, z), 2f * scf, color, 1f);
        out.capsule(body.px(-10, 8, z), body.py(-10, 8, z), body.px(-12, 15, z), body.py(-12, 15, z), 2f * scf, color, 1f);
        out.capsule(body.px(12, 8, z), body.py(12, 8, z), body.px(10, 15, z), body.py(10, 15, z), 2f * scf, color, 1f);
    }

    // =========================================================================
    // Winter Character Dance Parade (Snowman, Penguins, Gift Raccoon)
    // =========================================================================
    private void emitParade(PrimBuffer out, double ox, double oy, double rw, double rh, double t) {
        double scale = Math.min(1.35, Math.min(rw / 210.0, rh / 125.0));
        double base = oy + rh - 2.0 * scale;

        if (paradeScene == 2) {
            double p = t / PARADE_DURATION;
            double lx = (p + 0.14 * Math.sin(TAU * p)) * (rw + 140.0 * scale) - 70.0 * scale;
            if (lx > -45.0 * scale && lx < rw + 45.0 * scale) {
                double gy = base - 0.8 * groundDepth(lx, rh);
                emitBanditRaccoon(out, ox + lx, gy, scale, t);
            }
            double px = lx - 102.0 * scale;
            if (px > -45.0 * scale && px < rw + 45.0 * scale) {
                double gy = base - 0.8 * groundDepth(px, rh);
                emitDancer(out, ox + px, gy, scale * 0.88, 10.0 * t, -1);
            }
        } else {
            double rise = ease(Math.min(t, PARADE_DURATION - t) / 1.4);
            double center = clamp(rw * paradeX, 96.0 * scale, Math.max(96.0 * scale, rw - 96.0 * scale));
            double beat = t * 6.9;
            for (int k = -1; k <= 1; k++) {
                double lx = center + scale * (k * 58.0 + 9.0 * Math.sin(beat * 0.5));
                double gy = base - 0.8 * groundDepth(lx, rh) + 76.0 * scale * (1.0 - rise);
                double sz = (k == 0) ? 1.0 : 0.85;
                double off = (paradeScene == 0) ? 0.0 : k * 1.2;
                emitDancer(out, ox + lx, gy, scale * sz, beat + off, k);
            }
        }
    }

    private static void actorOval(PrimBuffer out, double ax, double ay, double sc, double u, double v, double rx, double ry, int hex) {
        out.oval((float) (ax + u * sc), (float) (ay + v * sc), (float) (rx * sc), (float) (ry * sc), hex, 1f, 0.85f);
    }

    private static void actorStroke(PrimBuffer out, double ax, double ay, double sc, double u1, double v1, double u2, double v2, double w, int hex) {
        out.capsule(
            (float) (ax + u1 * sc), (float) (ay + v1 * sc),
            (float) (ax + u2 * sc), (float) (ay + v2 * sc),
            (float) (w * sc), hex, 1f
        );
    }

    private static void emitDancer(PrimBuffer out, double ax, double ay, double sc, double beat, int kind) {
        final int INK = 0x14243c;
        final int WHITE = 0xfffcf4;
        final int GOLD = 0xffbd45;

        boolean snowman = kind == 0;
        int coat = snowman ? 0xb5d9ea : INK;
        int scarf = (kind == 0) ? 0xe53248 : ((kind == -1) ? 0x16bdab : 0xbc5799);

        double swing = Math.sin(beat);
        double lean = 4.0 * swing;
        double lift = 4.0 * Math.max(0.0, -Math.cos(2.0 * beat));
        double hip = -15.0 - 3.0 * Math.abs(swing) - lift;
        double head = hip - (snowman ? 23.0 : 18.0);
        double face = lean * 1.25;

        for (int d = -1; d <= 1; d += 2) {
            double kick = Math.max(0.0, swing * d);
            actorOval(out, ax, ay, sc, d * (7.0 + 7.0 * kick), -2.0 - 9.0 * kick - lift, 6.0, 3.0, snowman ? INK : GOLD);
            double elbow = hip - 6.0 + d * 8.0 * swing;
            double armW = snowman ? 2.6 : 7.0;
            int armC = snowman ? 0x733125 : INK;
            actorStroke(out, ax, ay, sc, lean + 8.0 * d, hip - 5.0, lean + 18.0 * d, elbow, armW, armC);
            actorStroke(out, ax, ay, sc, lean + 18.0 * d, elbow, lean + 21.0 * d, elbow - 5.0, armW, armC);
            if (snowman) {
                actorOval(out, ax, ay, sc, lean + d * 21.0, elbow - 6.0, 4.0, 4.5, scarf);
                actorStroke(out, ax, ay, sc, lean + d * 18.0, elbow - 2.0, lean + d * 22.0, elbow, 2.2, WHITE);
            }
        }
        actorOval(out, ax, ay, sc, lean, hip, 15.0, 15.0, coat);
        actorOval(out, ax, ay, sc, lean - 1.0, hip - 1.0, snowman ? 13.7 : 10.0, 13.5, WHITE);
        actorOval(out, ax, ay, sc, face, head, 13.0, 12.0, coat);
        if (snowman) {
            for (int dy = -5; dy <= 5; dy += 5) {
                actorOval(out, ax, ay, sc, face, hip + dy, 1.6, 1.6, INK);
            }
            actorOval(out, ax, ay, sc, face - 0.7, head - 1.0, 12.2, 11.0, WHITE);
            for (int i = -2; i <= 2; i++) {
                actorOval(out, ax, ay, sc, face + 2.0 * i, head + 6.0 - 0.45 * i * i, 0.85, 0.85, INK);
            }
            actorStroke(out, ax, ay, sc, face - 13.0, head - 9.0, face + 13.0, head - 9.0, 4.0, INK);
            actorStroke(out, ax, ay, sc, face, head - 14.0, face + swing * 2.0, head - 18.0, 15.0, INK);
            actorStroke(out, ax, ay, sc, face - 7.0, head - 13.0, face + 7.0, head - 13.0, 3.0, scarf);
            actorOval(out, ax, ay, sc, face + 7.0, head - 14.0, 2.2, 2.2, GOLD);
        } else {
            actorOval(out, ax, ay, sc, face - 4.0, head + 1.0, 6.0, 8.0, WHITE);
            actorOval(out, ax, ay, sc, face + 4.0, head + 1.0, 6.0, 8.0, WHITE);
            actorOval(out, ax, ay, sc, face, head - 9.0, 11.0, 7.0, scarf);
            actorStroke(out, ax, ay, sc, face - 11.0, head - 8.0, face + 11.0, head - 8.0, 4.0, WHITE);
            actorOval(out, ax, ay, sc, face - 3.0 * swing, head - 16.0, 3.6, 3.6, WHITE);
        }
        for (int d = -1; d <= 1; d += 2) {
            actorOval(out, ax, ay, sc, face + d * 4.0, head - 1.0, 1.4, 1.9, INK);
            actorOval(out, ax, ay, sc, face + d * 7.0, head + 2.0, 2.2, 1.4, 0xff9b91);
        }
        actorStroke(out, ax, ay, sc, face - 1.0, head + 1.0, face + (snowman ? 6.0 : 1.0), head + 2.0, 3.0, 0xff8b21);
        actorStroke(out, ax, ay, sc, face - 10.0, head + 10.0, face + 9.0, head + 10.0, 5.0, scarf);
        actorStroke(out, ax, ay, sc, face - 7.0, head + 10.0, face - 17.0, head + 13.0 + 4.0 * Math.cos(beat), 4.5, scarf);
        actorStroke(out, ax, ay, sc, face - 7.0, head + 8.0, face - 7.0, head + 12.0, 2.0, GOLD);
    }

    private static void emitBanditRaccoon(PrimBuffer out, double ax, double ay, double sc, double t) {
        final int INK = 0x14243c;
        final int WHITE = 0xfffcf4;
        final int GOLD = 0xffbd45;
        final int PLUM = 0x653c89;
        final int LAVENDER = 0xbc91d3;

        double a = t * 13.0;
        double hop = 6.0 * Math.abs(Math.sin(a));
        for (int i = 8; i >= 0; i--) {
            int col = ((i / 2) % 2 == 1) ? PLUM : LAVENDER;
            actorOval(out, ax, ay, sc, -10.0 - 3.6 * i, -14.0 - hop - 1.3 * i + 3.0 * Math.sin(a - 0.36 * i), 6.0, 5.0 + 0.4 * i, col);
        }
        for (int d = -1; d <= 1; d += 2) {
            actorStroke(out, ax, ay, sc, -5.0 * d, -14.0 - hop, d * (-8.0 + Math.sin(a) * 11.0), -3.0 - hop - 3.0 * Math.max(0.0, d * Math.cos(a)), 6.0, INK);
        }
        actorOval(out, ax, ay, sc, -3.0, -16.0 - hop, 14.0, 11.0, PLUM);
        actorOval(out, ax, ay, sc, 3.0, -14.0 - hop, 8.0, 7.0, LAVENDER);
        double h = -32.0 - hop;
        for (double x : new double[]{-7.0, 13.0}) {
            actorOval(out, ax, ay, sc, x, h - 8.0, 5.0, 6.0, PLUM);
            actorOval(out, ax, ay, sc, x, h - 8.0, 3.0, 3.0, 0xf4acac);
        }
        actorOval(out, ax, ay, sc, 3.0, h, 15.0, 12.0, LAVENDER);
        for (double d : new double[]{-6.0, 6.0}) {
            actorOval(out, ax, ay, sc, 5.0 + d, h, 7.0, 5.0, INK);
            actorOval(out, ax, ay, sc, 6.0 + d, h - 1.0, 2.0, 2.4, WHITE);
            actorOval(out, ax, ay, sc, 7.0 + d, h - 1.0, 1.0, 1.4, INK);
        }
        actorOval(out, ax, ay, sc, 6.0, h + 5.0, 7.0, 4.0, WHITE);
        actorOval(out, ax, ay, sc, 8.0, h + 3.0, 3.0, 2.0, INK);
        actorStroke(out, ax, ay, sc, -8.0, h + 9.0, 11.0, h + 9.0, 4.0, 0x28d5bc);

        double gift = -14.0 - hop + 2.0 * Math.sin(2.0 * a);
        for (int y = -6; y <= 7; y += 2) {
            actorStroke(out, ax, ay, sc, 12.0, gift + y, 28.0, gift + y, 2.2, 0xe02949);
        }
        actorStroke(out, ax, ay, sc, 20.0, gift - 7.0, 20.0, gift + 7.0, 3.0, GOLD);
        actorStroke(out, ax, ay, sc, 12.0, gift, 28.0, gift, 2.0, GOLD);
        actorOval(out, ax, ay, sc, 17.0, gift - 8.0, 3.5, 2.4, GOLD);
        actorOval(out, ax, ay, sc, 23.0, gift - 8.0, 3.5, 2.4, GOLD);
        actorStroke(out, ax, ay, sc, 4.0, gift + 1.0, 13.0, gift + 3.0, 6.0, PLUM);
        actorOval(out, ax, ay, sc, 14.0, gift + 3.0, 3.0, 3.0, INK);
    }

    private static double ease(double t) {
        double c = clamp(t, 0.0, 1.0);
        return c * c * (3.0 - 2.0 * c);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clampF(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double mod(double a, double b) {
        double r = a % b;
        return r < 0.0 ? r + b : r;
    }

    private static int modInt(int a, int b) {
        int r = a % b;
        return r < 0 ? r + b : r;
    }
}
