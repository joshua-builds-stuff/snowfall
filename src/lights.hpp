#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>

namespace snow {
using Color=std::uint32_t;
inline Color blendColor(Color a,Color b,double t) {
    auto channel=[&](int shift) {
        return unsigned(((a>>shift)&255)*(1-t)+((b>>shift)&255)*t+.5);
    };
    return (channel(16)<<16)|(channel(8)<<8)|channel(0);
}

struct Bulb { Color color; double power; };

namespace lights {
inline double wave(double cycles) {
    return .5+.5*std::cos(6.283185307179586*cycles);
}

inline Bulb dissolve(Bulb a,Bulb b,double fade) {
    fade=fade*fade*(3-2*fade);
    return {blendColor(a.color,b.color,fade),a.power+(b.power-a.power)*fade};
}

// Crossfade the last second of each six-second pattern into the next.
inline Bulb classic(int index,double distance,double time) {
    constexpr Color festive[]={0xff3356,0xffc239,0x22ed94,0x51bfff,0xff608c,0xffdd75};
    constexpr Color frost[]={0x52caff,0xd8fbff,0x9b83ff,0x4af7dc};
    double t=std::fmod(time,24.);
    auto pulse=[](double cycles) {
        double peak=wave(cycles);
        return peak*peak;
    };
    auto pattern=[&](int scene)->Bulb {
        switch(scene) {
            case 0: // A multicolored chase around both corners.
                return {festive[index%6],pulse(index/10.-t*1.25)};
            case 1: // Pairs of red and green bulbs trade beats.
                return {(index/2)%2?0x1af595u:0xff2445u,pulse((index/2)*.5-t)};
            case 2: // Icy waves split at the center and cascade down the sides.
                return {frost[index%4],pulse(distance/15.-t)};
            default: { // Scattered golden sparks, staggered along the strand.
                double spark=pulse(index*.381966+t*(.75+.125*(index%5)));
                return {index%3?0xffb331u:0xffebafu,spark*spark};
            }
        }
    };
    int scene=int(t/6);
    Bulb a=pattern(scene);
    double fade=t-6*scene-5;
    if(fade<=0) return a;
    return dissolve(a,pattern((scene+1)%4),fade);
}

// i runs continuously up the left edge, over the top and down the right.
// d measures from the top center for patterns that travel down both sides.
inline Bulb scene(int mode,int i,double d,double t) {
    switch(mode) {
        case 1: { // Gentle twinkle
            constexpr Color pastel[]={0xff6962,0xffd275,0x83e0c7,0xffe7a2};
            return {pastel[i%4],.48+.16*wave(i*.381966+t*.22)};
        }
        case 2: // Warm white
            return {0xffdc98,.74};
        case 3: { // Candy cane: rolling stripes with a white leading edge.
            double stripe=wave(i/9.-t*.6);
            double red=std::clamp((stripe-.25)*2.,0.,1.);
            return {blendColor(0xfff6de,0xff1039,red),.6+.36*stripe};
        }
        case 4: { // Aurora: curtains of violet and jade move past one another.
            double fold=wave(i/41.-t*.12+.22*wave(i/17.+t*.08));
            Color tint=blendColor(0x9270ff,0x29ffc1,fold);
            double shimmer=wave(i/13.+t*.32);
            return {blendColor(tint,0xbafffa,.4*shimmer),.29+.42*fold+.28*shimmer};
        }
        case 5: { // Snow cascade: a white crest trails off into deep blue.
            double phase=d/21.-t*.68;
            double crest=wave(phase);
            crest*=crest;
            double tail=wave(phase+.18);
            return {blendColor(0x5298ff,0xeaffff,crest),.12+.68*crest*crest+.2*tail};
        }
        case 6: { // Rainbow chase: move the palette and its bright spots together.
            constexpr Color spectrum[]={0xff285a,0xff962a,0xffea60,0x44f885,0x37d7ff,0x847aff,0xff65e3};
            double p=i/5.-t*2.;
            p-=7*std::floor(p/7);
            int k=int(p)%7;
            return {blendColor(spectrum[k],spectrum[(k+1)%7],p-std::floor(p)),.45+.55*wave(p)};
        }
        case 7: { // Fireplace: groups of embers flare at different speeds.
            double ember=.48*wave(i*.072-t*.47)+.31*wave(i*.31+t*.81)+.21*wave(i*.81-t*1.19);
            return {blendColor(0xff3510,0xffd165,ember),.18+.81*ember};
        }
        case 8: { // Star sparkle: stagger white glints over a gold strand.
            double star=wave(i*.381966+t*(.28+.053*(i%5)));
            star*=star;
            star*=star;
            star*=star;
            return {blendColor(0xffb343,0xfffbee,star),.21+.79*star};
        }
        case 9: { // Christmas bells: two peals echo outwards in red and gold.
            double beat=d/32.-t*.42;
            auto chime=[](double phase) {
                double v=wave(phase);
                v*=v;
                return v*v*v;
            };
            double first=chime(beat),second=chime(beat+.31);
            return {blendColor(0xf21f45,0xffdf79,first),.21+.78*first+.51*second};
        }
        default: return classic(i,d,t);
    }
}
} // namespace lights

inline Bulb christmasLight(int index,int sideCount,int topCount,double time,int mode=0) {
    double distance=std::abs(index-sideCount-(topCount-1)*.5);
    if(mode!=10) return lights::scene(mode,index,distance,time);

    // Grand tour. Give each scene a two-second lead-in during the previous
    // scene's exit, including the last-to-first transition at 72 seconds.
    constexpr int order[]={6,3,7,9,2,5,4,8,1};
    double t=std::fmod(std::max(0.,time),72.);
    int k=int(t/8);
    double local=t-8*k;
    Bulb a=lights::scene(order[k],index,distance,local+2);
    if(local<=6) return a;
    Bulb b=lights::scene(order[(k+1)%9],index,distance,local-6);
    return lights::dissolve(a,b,(local-6)*.5);
}
} // namespace snow
