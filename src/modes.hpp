#pragma once
#include <string_view>

namespace snow {
struct Mode { const char* key; const char* label; };
inline constexpr Mode weatherModes[]={
    {"flurries","Flurries"}, {"steady","Steady snow"}, {"heavy","Heavy snow"},
    {"blizzard","Blizzard"}, {"powder","Powder puff"}, {"diamond","Diamond dust"},
    {"globe","Snow globe"}
};
inline constexpr Mode lightModes[]={
    {"classic","Classic show"}, {"twinkle","Gentle twinkle"}, {"warm","Warm white"},
    {"candy","Candy cane"}, {"aurora","Aurora"}, {"cascade","Snow cascade"},
    {"rainbow","Rainbow chase"}, {"fireplace","Fireplace"}, {"stars","Star sparkle"},
    {"bells","Christmas bells"}, {"tour","Grand tour"}
};
inline constexpr int weatherCount=sizeof(weatherModes)/sizeof(Mode);
inline constexpr int lightCount=sizeof(lightModes)/sizeof(Mode);

struct Options {
    int intensity=1;
    bool ledges=true, greenery=true, sleigh=true;
    int lights=0;
    bool tricks=true, characters=true, potato=false;
    int frameMs() const { return potato?83:33; }

    // Retain the original six bits for old installations. The higher bits
    // encode additional presets and opt-outs, so old saves need no migration.
    int pack() const {
        return (intensity&3) | (ledges?4:0) | (greenery?8:0) | (sleigh?16:0)
            | (lights<<5) | ((intensity&4)<<7) | (tricks?0:1024) | (characters?0:2048) | (potato?4096:0);
    }
    static Options unpack(int v) {
        if(v<0 || v>=8192) return {};
        int weather=(v&3)|((v>>7)&4), mode=(v>>5)&15;
        if(weather>=weatherCount || mode>=lightCount) return {};
        return {weather,bool(v&4),bool(v&8),bool(v&16),mode,!(v&1024),!(v&2048),bool(v&4096)};
    }
    void setLights(int mode) { lights=mode; greenery=true; }
    bool select(std::string_view key) {
        for(int i=0;i<weatherCount;++i)
            if(key==weatherModes[i].key) { intensity=i; return true; }
        for(int i=0;i<lightCount;++i)
            if(key==lightModes[i].key) { setLights(i); return true; }
        return false;
    }
};
}
