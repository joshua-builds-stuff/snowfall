#pragma once
#include <array>
#include <cassert>

// Exercise the actual alpha compositor without a desktop or wall clock.
static void checkSleigh() {
    using namespace snow;
    constexpr int w=640,h=360;
    std::vector<Color> pixels(w*h+2);
    pixels.front()=pixels.back()=0x12345678;
    Canvas canvas{w,h,pixels.data()+1};
    auto frame=[&](int trick,double flight,double seed) {
        canvas.clear();
        drawSleigh(canvas,flight,1.,18*flight,trick,seed);
        assert(pixels.front()==0x12345678 && pixels.back()==pixels.front());
        int count=0;
        for(int i=0;i<w*h;++i) {
            Color p=canvas.pixels[i];
            unsigned alpha=p>>24;
            assert((p&255)<=alpha && ((p>>8)&255)<=alpha && ((p>>16)&255)<=alpha);
            if(alpha) ++count;
        }
        return count;
    };
    std::array<std::vector<Color>,5> scenes;
    for(int trick=0;trick<=4;++trick) {
        assert(frame(trick,.001,.5)==0 && frame(trick,.999,.5)==0);
        int size=frame(trick,.5,.5);
        assert(size>500 && size<w*h/9);
        scenes[trick]=pixels;
        for(int other=0;other<trick;++other) assert(pixels!=scenes[other]);
        frame(trick,.5,.5);
        assert(pixels==scenes[trick]);
        if(trick) {
            frame(trick,.5,.15);
            assert(pixels!=scenes[trick]);
        }
    }
    // Entry, apex and exit are one continuous path with no teleport.
    sleigh::Route loop{w+200,h,.5,38,4};
    double entry=loop.width*loop.center,arc=loop.radius*sleigh::tau;
    auto start=loop.at(entry),apex=loop.at(entry+arc*.5),end=loop.at(entry+arc);
    assert(std::abs(start.x-end.x)<1e-6 && std::abs(start.y-end.y)<1e-6);
    assert(std::abs(start.y-apex.y-2*loop.radius)<1e-6);
    for(double join:{entry,entry+arc}) {
        auto a=loop.at(join-.01),b=loop.at(join+.01);
        assert(std::abs(b.x-a.x-.02)<1e-5 && std::abs(b.y-a.y)<1e-5);
    }
}
