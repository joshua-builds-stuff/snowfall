package app.shuv.snowfall.tv;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * All configurable settings for Snowfall Google TV (Yule Log, Winter Scenes, Lights, Tricks & Music).
 * Parity with Snowfall Rune (8 weather presets incl. Insane, 16 light presets, Santa + 6 stunts,
 * winter parade, potato mode, clock) plus Fireplace scenes, flame intensity, and Christmas audio.
 */
public final class SnowfallPrefs {

    public static final String PREFS_NAME = "snowfall_tv_prefs";

    public static final String[] SCENE_NAMES = {
        "Yule Log Hearth",
        "Cabin Window & Hearth",
        "Aurora Mountain Cabin",
        "Midnight Pine Skyline"
    };

    public static final String[] FIRE_LEVEL_NAMES = {
        "Glowing Embers",
        "Cozy Simmer",
        "Roaring Hearth",
        "Blazing Yule"
    };

    public static final String[] WEATHER_KEYS = {
        "flurries", "steady", "heavy", "blizzard",
        "powder", "diamond", "globe", "insane", "off"
    };

    public static final String[] WEATHER_NAMES = {
        "Flurries",
        "Steady snow",
        "Heavy snow",
        "Blizzard",
        "Powder puff",
        "Diamond dust",
        "Snow globe",
        "INSANE (Whiteout)",
        "Snow Off"
    };

    public static final String[] LIGHT_KEYS = {
        "classic", "twinkle", "warm", "candy",
        "aurora", "cascade", "rainbow", "fireplace",
        "stars", "bells", "tour", "cyber",
        "peppermint", "fireice", "rave", "meteor"
    };

    public static final String[] LIGHT_NAMES = {
        "Classic show",
        "Gentle twinkle",
        "Warm white",
        "Candy cane",
        "Aurora",
        "Snow cascade",
        "Rainbow chase",
        "Fireplace",
        "Star sparkle",
        "Christmas bells",
        "Grand tour",
        "Cyberfrost",
        "Peppermint swirl",
        "Fire & ice",
        "Holiday rave",
        "Meteor shower"
    };

    public static final String[] MUSIC_STYLE_NAMES = {
        "Felt Piano & Strings",
        "Celesta & Music Box",
        "Cozy Harp & Warm Pad",
        "Winter Aurora Drone",
        "Music Off"
    };

    public static final String[] CAROL_NAMES = {
        "All Carols (Medley)",
        "Silent Night",
        "O Christmas Tree",
        "What Child Is This",
        "In the Bleak Midwinter",
        "Carol of the Bells (Calm)",
        "The First Noel",
        "Auld Lang Syne",
        "We Wish You a Merry Christmas"
    };

    public static final String[] CRACKLE_NAMES = {
        "Off",
        "Gentle",
        "Cozy",
        "Rich Hearth"
    };

    public static final String[] WIND_NAMES = {
        "Off",
        "Subtle",
        "Follow Weather"
    };

    public static final String[] CLOCK_NAMES = {
        "12-hour",
        "24-hour",
        "Hidden"
    };

    public static final String[] VIBE_PRESET_NAMES = {
        "Classic Yule Log",
        "Fireside Cabin Window",
        "Northern Lights Magic",
        "Santa's Holiday Party",
        "INSANE Whiteout!"
    };

    public static final class State {
        public final int scene;          // 0..3
        public final int fireLevel;      // 0..3
        public final int weather;        // 0..8 (0..7 match Rune, 8 = off)
        public final int lights;         // 0..15
        public final boolean garland;
        public final boolean sleigh;
        public final boolean tricks;
        public final boolean characters;
        public final int clockMode;      // 0=12h, 1=24h, 2=off
        public final boolean potato;
        public final int musicStyle;     // 0..4 (4 = off)
        public final int carolSelection; // 0 = medley, 1..8 = specific carol
        public final int musicVolume;    // 0..5 (0..100% in 20% steps)
        public final int fireCrackle;    // 0..3
        public final int windAmbience;   // 0..2
        public final long clearSeq;
        public final long santaSeq;
        public final long partySeq;
        public final long skipTrackSeq;

        public State(
            int scene, int fireLevel, int weather, int lights,
            boolean garland, boolean sleigh, boolean tricks, boolean characters,
            int clockMode, boolean potato,
            int musicStyle, int carolSelection, int musicVolume,
            int fireCrackle, int windAmbience,
            long clearSeq, long santaSeq, long partySeq, long skipTrackSeq
        ) {
            this.scene = clamp(scene, 0, SCENE_NAMES.length - 1);
            this.fireLevel = clamp(fireLevel, 0, FIRE_LEVEL_NAMES.length - 1);
            this.weather = clamp(weather, 0, WEATHER_NAMES.length - 1);
            this.lights = clamp(lights, 0, LIGHT_NAMES.length - 1);
            this.garland = garland;
            this.sleigh = sleigh;
            this.tricks = tricks;
            this.characters = characters;
            this.clockMode = clamp(clockMode, 0, CLOCK_NAMES.length - 1);
            this.potato = potato;
            this.musicStyle = clamp(musicStyle, 0, MUSIC_STYLE_NAMES.length - 1);
            this.carolSelection = clamp(carolSelection, 0, CAROL_NAMES.length - 1);
            this.musicVolume = clamp(musicVolume, 0, 5);
            this.fireCrackle = clamp(fireCrackle, 0, CRACKLE_NAMES.length - 1);
            this.windAmbience = clamp(windAmbience, 0, WIND_NAMES.length - 1);
            this.clearSeq = clearSeq;
            this.santaSeq = santaSeq;
            this.partySeq = partySeq;
            this.skipTrackSeq = skipTrackSeq;
        }

        public static State defaults() {
            return new State(
                0, // Yule Log Hearth
                2, // Roaring Hearth
                1, // Steady snow
                0, // Classic show
                true,
                true,
                true,
                true,
                0, // 12-hour clock
                false,
                0, // Felt Piano & Strings
                0, // All Carols Medley
                3, // 60% music volume
                2, // Cozy fireplace crackle
                1, // Subtle winter wind
                0L, 0L, 0L, 0L
            );
        }

        public boolean hasFireplace() {
            return scene == 0 || scene == 1;
        }
    }

    private State state;
    private final SharedPreferences prefs;

    public SnowfallPrefs(Context context) {
        this.prefs = context != null
            ? context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            : null;
        this.state = loadFromPrefs();
    }

    public SnowfallPrefs() {
        this.prefs = null;
        this.state = State.defaults();
    }

    private State loadFromPrefs() {
        State d = State.defaults();
        if (prefs == null) return d;
        return new State(
            prefs.getInt("scene", d.scene),
            prefs.getInt("fireLevel", d.fireLevel),
            prefs.getInt("weather", d.weather),
            prefs.getInt("lights", d.lights),
            prefs.getBoolean("garland", d.garland),
            prefs.getBoolean("sleigh", d.sleigh),
            prefs.getBoolean("tricks", d.tricks),
            prefs.getBoolean("characters", d.characters),
            prefs.getInt("clockMode", d.clockMode),
            prefs.getBoolean("potato", d.potato),
            prefs.getInt("musicStyle", d.musicStyle),
            prefs.getInt("carolSelection", d.carolSelection),
            prefs.getInt("musicVolume", d.musicVolume),
            prefs.getInt("fireCrackle", d.fireCrackle),
            prefs.getInt("windAmbience", d.windAmbience),
            0L, 0L, 0L, 0L
        );
    }

    private synchronized void persist(State s) {
        this.state = s;
        if (prefs != null) {
            prefs.edit()
                .putInt("scene", s.scene)
                .putInt("fireLevel", s.fireLevel)
                .putInt("weather", s.weather)
                .putInt("lights", s.lights)
                .putBoolean("garland", s.garland)
                .putBoolean("sleigh", s.sleigh)
                .putBoolean("tricks", s.tricks)
                .putBoolean("characters", s.characters)
                .putInt("clockMode", s.clockMode)
                .putBoolean("potato", s.potato)
                .putInt("musicStyle", s.musicStyle)
                .putInt("carolSelection", s.carolSelection)
                .putInt("musicVolume", s.musicVolume)
                .putInt("fireCrackle", s.fireCrackle)
                .putInt("windAmbience", s.windAmbience)
                .apply();
        }
    }

    public synchronized State get() {
        return state;
    }

    public synchronized State stepScene(int delta) {
        State s = state;
        int next = wrap(s.scene + delta, SCENE_NAMES.length);
        // Automatically enable cozy fire crackle when switching to a hearth scene if it was off
        int crackle = s.fireCrackle;
        State u = new State(
            next, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, crackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepFireLevel(int delta) {
        State s = state;
        State u = new State(
            s.scene, wrap(s.fireLevel + delta, FIRE_LEVEL_NAMES.length), s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepWeather(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, wrap(s.weather + delta, WEATHER_NAMES.length), s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepLights(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, wrap(s.lights + delta, LIGHT_NAMES.length),
            true, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State toggleGarland() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            !s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State toggleSleigh() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, !s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State toggleTricks() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, !s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State toggleCharacters() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, !s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepClockMode(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            wrap(s.clockMode + delta, CLOCK_NAMES.length), s.potato,
            s.musicStyle, s.carolSelection, s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State togglePotato() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, !s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepMusicStyle(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato,
            wrap(s.musicStyle + delta, MUSIC_STYLE_NAMES.length),
            s.carolSelection, s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepCarol(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle,
            wrap(s.carolSelection + delta, CAROL_NAMES.length),
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepMusicVolume(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            clamp(s.musicVolume + delta, 0, 5),
            s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepFireCrackle(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, wrap(s.fireCrackle + delta, CRACKLE_NAMES.length), s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State stepWindAmbience(int delta) {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, wrap(s.windAmbience + delta, WIND_NAMES.length),
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State triggerClearDrifts() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq + 1, s.santaSeq, s.partySeq, s.skipTrackSeq
        );
        this.state = u;
        return u;
    }

    public synchronized State triggerSantaNow() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, true, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq + 1, s.partySeq, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State triggerPartyNow() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, true,
            s.clockMode, s.potato, s.musicStyle, s.carolSelection,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq + 1, s.skipTrackSeq
        );
        persist(u);
        return u;
    }

    public synchronized State triggerSkipTrack() {
        State s = state;
        State u = new State(
            s.scene, s.fireLevel, s.weather, s.lights,
            s.garland, s.sleigh, s.tricks, s.characters,
            s.clockMode, s.potato, s.musicStyle, 0,
            s.musicVolume, s.fireCrackle, s.windAmbience,
            s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq + 1
        );
        persist(u);
        return u;
    }

    public synchronized State applyVibePreset(int presetIndex) {
        State s = state;
        State u;
        switch (wrap(presetIndex, VIBE_PRESET_NAMES.length)) {
            case 0: // Classic Yule Log
                u = new State(
                    0, 2, 1, 7, true, true, true, true,
                    s.clockMode, false, 0, 0, Math.max(s.musicVolume, 3), 2, 1,
                    s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
                );
                break;
            case 1: // Fireside Cabin Window
                u = new State(
                    1, 2, 4, 2, true, true, true, true,
                    s.clockMode, false, 1, 0, Math.max(s.musicVolume, 3), 2, 1,
                    s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
                );
                break;
            case 2: // Northern Lights Magic
                u = new State(
                    2, 2, 5, 4, true, true, true, true,
                    s.clockMode, false, 2, 0, Math.max(s.musicVolume, 3), 0, 1,
                    s.clearSeq, s.santaSeq, s.partySeq, s.skipTrackSeq
                );
                break;
            case 3: // Santa's Holiday Party
                u = new State(
                    1, 3, 2, 10, true, true, true, true,
                    s.clockMode, false, 0, 0, Math.max(s.musicVolume, 3), 2, 1,
                    s.clearSeq, s.santaSeq + 1, s.partySeq + 1, s.skipTrackSeq
                );
                break;
            default: // INSANE Whiteout!
                u = new State(
                    2, 3, 7, 11, true, true, true, true,
                    s.clockMode, false, 0, 5, Math.max(s.musicVolume, 3), 0, 2,
                    s.clearSeq, s.santaSeq + 1, s.partySeq, s.skipTrackSeq
                );
                break;
        }
        persist(u);
        return u;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int wrap(int v, int count) {
        int m = v % count;
        return m < 0 ? m + count : m;
    }
}
