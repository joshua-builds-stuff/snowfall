#pragma once
#include <cassert>

static void checkWeather() {
    using namespace snow;
    assert(snowDensity(0)==.46 && snowDensity(1)==1 && snowDensity(2)==1.85);
    assert(snowDensity(3)>snowDensity(2));
    constexpr int width=840,height=540;
    std::vector<Color> pixels(width*height);
    Canvas canvas{width,height,pixels.data()};
    Storm storm(width,height,1.25,71);
    storm.setRoofs({{9,40,790,160,40}});
    // Reuse the storm across changes so resizing and old velocities are exercised.
    for(int mode:{3,4,5,6,0,2,1}) {
        bool up=false,down=false,left=false,right=false;
        double fastest=0;
        for(int i=0;i<180;++i) {
            storm.time+=.05;
            stepWeather(storm,.05,mode,true);
            for(auto& f:storm.flakes) {
                assert(f.x>=0 && f.x<width && f.y>=-4*storm.scale && f.y<=height);
                up|=f.vy<0; down|=f.vy>0;
                left|=f.vx<0; right|=f.vx>0;
                fastest=std::max(fastest,f.vx);
            }
        }
        assert(down && right);
        if(mode==3) assert(fastest>300 && !up);
        if(mode==4 || mode==5) assert(!up && left && fastest<60);
        if(mode==6) assert(up && left);
        canvas.clear();
        drawWeather(canvas,storm,mode);
        std::size_t covered=0;
        for(Color pixel:pixels) {
            unsigned alpha=pixel>>24;
            assert((pixel&255)<=alpha && ((pixel>>8)&255)<=alpha && ((pixel>>16)&255)<=alpha);
            covered+=alpha>0;
        }
        assert(covered>0 && covered<pixels.size()/20);
    }

    // A large display cannot grow the particle budget without bound.
    Storm huge(16384,8192,1,47);
    stepWeather(huge,.1,3,false);
    assert(huge.flakes.size()==5500);

    // On a gusty frame a flake can cross more than one narrow surface.
    Storm tiny(9,18,2,11);
    for(int mode:{3,6}) for(int i=0;i<40;++i) {
        tiny.time+=.1;
        stepWeather(tiny,.1,mode,false);
        for(auto& f:tiny.flakes) assert(f.x>=0 && f.x<9 && f.y>=-8 && f.y<=18);
    }

    // A passing flake hits the ledge only when window snow is enabled.
    Storm ledge(300,200,1,19);
    ledge.setRoofs({{8,0,300,100,0}});
    stepWeather(ledge,0,3,true);
    ledge.flakes[0]={150,99,.3,0,50};
    Storm freeFall=ledge;
    stepWeather(ledge,.05,3,true);
    stepWeather(freeFall,.05,3,false);
    assert(freeFall.flakes[0].y>100 && ledge.flakes[0].y!=freeFall.flakes[0].y);
}
