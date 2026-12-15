#pragma once
#include "../src/lights.hpp"
#include <cassert>

static void checkLights() {
    using snow::Bulb;
    using snow::christmasLight;
    auto matches=[](Bulb a,Bulb b) {
        return a.color==b.color && std::abs(a.power-b.power)<1e-8;
    };
    // The new modes keep each bulb within a gentle per-frame change, even
    // during the tour's crossfades. Sample both corners and the full loop.
    for(int mode=1;mode<=10;++mode) {
        bool changes=false;
        for(int i=0;i<160;++i) {
            auto at=[&](double t){return christmasLight(i,40,80,t,mode);};
            Bulb prev=at(0);
            int frames=(mode==10?72:10)*30;
            for(int frame=1;frame<=frames;++frame) {
                Bulb next=at(frame/30.);
                assert(next.color<=0xffffff && next.power>=0 && next.power<=1);
                assert(std::abs(next.power-prev.power)<.2);
                for(int shift:{0,8,16}) {
                    int a=(prev.color>>shift)&255,b=(next.color>>shift)&255;
                    assert(std::abs(a-b)<40);
                }
                if(!matches(prev,next)) changes=true;
                prev=next;
            }
            if(mode==10) assert(matches(prev,at(0)));
        }
        assert(changes==(mode!=2));
    }
    // The tour visits every standalone pattern at full strength once.
    constexpr int order[]={6,3,7,9,2,5,4,8,1};
    for(int k=0;k<9;++k) {
        for(int i:{0,40,79,119,159}) {
            assert(matches(christmasLight(i,40,80,8*k+3.,10),
                           christmasLight(i,40,80,5.,order[k])));
        }
    }
    for(int i=0;i<160;++i) {
        assert(matches(christmasLight(i,40,80,1.7),christmasLight(i,40,80,1.7,0)));
        for(int mode:{5,9}) {
            assert(matches(christmasLight(i,40,80,3.5,mode),
                           christmasLight(159-i,40,80,3.5,mode)));
        }
        for(int t=8;t<=72;t+=8) {
            Bulb before=christmasLight(i,40,80,t-1e-10,10);
            Bulb after=christmasLight(i,40,80,t,10);
            assert(std::abs(before.power-after.power)<1e-8);
        }
    }
    for(int i:{39,119}) {
        // A rainbow moves ten bulbs per second through each turn.
        assert(matches(christmasLight(i,40,80,1.25,6),christmasLight(i+1,40,80,1.35,6)));
    }
}
