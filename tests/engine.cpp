#include "../src/paint.hpp"
#include <cassert>
#include <cstdio>
#include "weather.hpp"
#include "lights.hpp"
#include "sleigh.hpp"
using namespace snow;
static void checkGarland(int w,int h,double scale) {
    // No simulation steps, so the only painted pixels belong to the garland.
    Storm still(w,h,scale,7);
    std::vector<Color> pixels(w*h);
    Canvas canvas{w,h,pixels.data()};
    Options opt;
    opt.lights=1; // Check every bulb in the always-lit twinkle mode.
    canvas.draw(still,opt);
    auto checkEdge=[&](int length,auto sample){
        int lastLight=0;
        for(int u=0;u<length;++u) {
            bool green=false;
            for(int v=0;v<22*scale;++v) {
                Color p=sample(u,v);
                if((p>>24)<200) continue;
                unsigned red=(p>>16)&255, g=(p>>8)&255;
                if(g>red && g<180) green=true;
                if(red>230 || g>210) lastLight=u;
            }
            assert(green && u-lastLight<40*scale);
        }
    };
    checkEdge(w,[&](int u,int v){return pixels[v*w+u];});
    checkEdge(h,[&](int u,int v){return pixels[u*w+v];});
    checkEdge(h,[&](int u,int v){return pixels[u*w+w-1-v];});
    assert(!pixels[(h/2)*w+w/2] && !pixels[(h-1)*w+w/2]);
    opt.lights=0;
    canvas.draw(still,opt);
    auto first=pixels;
    still.time=.4;
    canvas.draw(still,opt);
    int left=0,top=0,right=0;
    for(int y=0;y<h;++y) for(int x=0;x<w;++x) {
        int i=y*w+x;
        if(first[i]==pixels[i]) continue;
        if(y<32*scale) ++top;
        else if(x<32*scale) ++left;
        else if(x>w-32*scale) ++right;
        else assert(false);
    }
    assert(left>100 && top>100 && right>100);
    opt.greenery=false;
    canvas.draw(still,opt);
    assert(std::all_of(pixels.begin(),pixels.end(),[](Color p){return p==0;}));
}

static void checkShow() {
    // 40 bulbs per side and 80 across the top, sampled at 30 fps.
    auto at=[](int i,double t){return christmasLight(i,40,80,t);};
    for(int i=0;i<160;++i) {
        double previous=at(i,0).power;
        for(int frame=1;frame<=720;++frame) {
            double p=at(i,frame/30.).power;
            assert(p>=0 && p<=1 && std::abs(p-previous)<.3);
            previous=p;
        }
        for(int t:{6,12,18,24}) {
            auto a=at(i,t-1e-6),b=at(i,t);
            assert(a.color==b.color && std::abs(a.power-b.power)<.0001);
        }
        assert(at(i,24).color==at(i,0).color && at(i,24).power==at(i,0).power);
    }
    // The chase keeps its spacing around corners. Opposing pairs trade beats.
    for(int i:{39,119}) assert(std::abs(at(i,1).power-at(i+1,1.08).power)<1e-8);
    assert(at(0,6).power>.99 && at(2,6).power<.01 && at(2,6.5).power>.99);
    for(int i=0;i<80;++i) assert(at(i,13.2).power==at(159-i,13.2).power);
}

int main() {
    checkShow();
    checkLights();
    checkSleigh();
    checkWeather();
    for(int mode=0;mode<lightCount;++mode) for(int snow=0;snow<weatherCount;++snow) {
        Options p;
        assert(p.select(lightModes[mode].key) && p.lights==mode);
        assert(p.select(weatherModes[snow].key) && p.intensity==snow);
        for(int bits=0;bits<64;++bits) {
            p.greenery=bits&1; p.ledges=bits&2; p.sleigh=bits&4;
            p.tricks=bits&8; p.characters=bits&16; p.potato=bits&32;
            auto read=Options::unpack(p.pack());
            assert(read.pack()==p.pack() && read.lights==mode && read.intensity==snow);
        }
    }
    assert(Options::unpack(-1).pack()==Options{}.pack());
    assert(Options::unpack(8192).pack()==Options{}.pack());
    Storm performance(1280,720,1,11);
    Options test;
    test.intensity=3;
    performance.step(.05,test);
    auto fullCount=performance.flakes.size();
    test.potato=true;
    performance.step(.05,test);
    assert(performance.flakes.size()<=fullCount/3 && test.frameMs()==83);
    performance.flakes.clear();
    performance.clear();
    std::vector<Color> art(1280*720);
    Canvas surface{1280,720,art.data()};
    surface.draw(performance,test);
    auto cached=art;
    surface.draw(performance,test);
    assert(art==cached && performance.needles.size()<art.size()/5);
    test.greenery=test.sleigh=false;
    for(int i=0;i<3;++i) {
        performance.paradeNow();
        performance.time+=5;
        performance.scene=i;
        surface.draw(performance,test);
        assert(std::count_if(art.begin(),art.end(),[](Color p){return p!=0;})>1000);
        test.characters=false;
        surface.draw(performance,test);
        assert(std::all_of(art.begin(),art.end(),[](Color p){return !p;}));
        test.characters=true;
    }
    for(int i=0;i<50;++i) {
        int last=performance.trick;
        performance.time=performance.visit+18.1;
        performance.step(.03,test);
        assert(performance.visit>=performance.time+40 && performance.visit<=performance.time+105);
        assert(performance.trick!=last && performance.trick>=1 && performance.trick<=4);
    }
    checkGarland(1920,1080,1);
    checkGarland(1080,1920,1.5);
    checkGarland(2560,1080,1.25);
    Rect left{-1920,0,0,1080}, right{0,0,2560,1440}, work{-1920,0,0,1040};
    Window full{1,right}, front{2,{-1000,50,-800,800}}, back{3,{-1400,200,220,800}};
    auto a=layout(left,work,{full,front,back},1);
    assert(!a.hidden && a.ledges.size()==3);
    assert(a.ledges[1].right==920 && a.ledges[2].left==1120 && a.ledges[2].right==1920);
    assert(layout(right,right,{full},1).hidden);
    full.maximized=true;
    assert(!layout(right,right,{full},1).hidden);
    assert(layout(left,work,{front,front},1).ledges.size()==1);
    assert(layout(right,right,{back},1).ledges.front().left==0);
    Storm storm(1920,1040,1,42);
    storm.setRoofs(a.ledges);
    Options opt;
    for(int i=0;i<2400;i++) storm.step(.05,opt);
    for(auto f:storm.flakes) assert(f.x>=0 && f.x<1920 && f.y<=1040 && f.y>=-4);
    for(int i=0;i<1920;i++) assert(storm.depth(i,storm.age,false,0)<=20.8);
    assert(storm.roofAge(3)>0);
    storm.setRoofs({{3,500,760,100,500}});
    assert(storm.roofAge(3)>0 && storm.roofAge(2)==0);
    storm.sendSleigh(); storm.step(.05,opt);
    std::vector<Color> pixels(1920*1040);
    Canvas canvas{1920,1040,pixels.data()}; canvas.draw(storm,opt);
    assert(pixels[1039*1920+40]!=0 && pixels[99*1920+600]!=0);
    int transparent=0;
    for(auto p:pixels) {
        unsigned alpha=p>>24;
        if(!alpha) ++transparent;
        assert((p&255)<=alpha && ((p>>8)&255)<=alpha && ((p>>16)&255)<=alpha);
    }
    assert(transparent>int(pixels.size()*.93));
    storm.clear(); assert(storm.age==0 && storm.roofAge(3)==0);
    for(int v=0;v<64;v++) if((v&3)!=3) {
        auto saved=Options::unpack(v);
        assert(saved.pack()==v && saved.lights==v/32);
    }

    // Storm::resize preserves simulation state, rescales flakes, and invalidates caches.
    {
        Storm rstorm(1000,500,1.,99);
        rstorm.setRoofs({{7,100,400,200,100}});
        Options ropt;
        for(int i=0;i<20;++i) rstorm.step(.05,ropt);
        std::vector<Color> rpx(1000*500);
        Canvas rc{1000,500,rpx.data()};
        rc.draw(rstorm,ropt);
        assert(!rstorm.needles.empty() && !rstorm.groundWave.empty());
        double oldAge=rstorm.age, oldBank=rstorm.roofAge(7), oldTime=rstorm.time,
               oldVisit=rstorm.visit, oldParade=rstorm.paradeAt;
        double fx=rstorm.flakes[0].x, fy=rstorm.flakes[0].y;
        rstorm.resize(2000,1000,2.);
        assert(rstorm.width==2000 && rstorm.height==1000 && rstorm.scale==2.);
        assert(rstorm.age==oldAge && rstorm.roofAge(7)==oldBank && rstorm.time==oldTime &&
               rstorm.visit==oldVisit && rstorm.paradeAt==oldParade);
        assert(rstorm.needles.empty() && rstorm.groundWave.empty() && rstorm.needleW==0 && rstorm.groundW==0);
        assert(std::abs(rstorm.flakes[0].x-fx*2.)<1e-9 && std::abs(rstorm.flakes[0].y-fy*2.)<1e-9);
        std::vector<Color> rpx2(2000*1000);
        Canvas rc2{2000,1000,rpx2.data()};
        rc2.draw(rstorm,ropt);
        assert(rstorm.needleW==2000 && rstorm.needleH==1000 && rstorm.needleScale==2.);
        assert(rstorm.groundW==2000 && rstorm.groundScale==2.);
    }

    // Canvas primitive edge cases and fast paths.
    {
        std::vector<Color> mini(20*20,0);
        Canvas mc{20,20,mini.data()};
        mc.put(0,0,0x123456,0.);
        assert(mini[0]==0);
        mc.put(0,0,0x123456,1.);
        assert(mini[0]==0xFF123456u);
        mc.put(1,0,0x804020,.5);
        assert((mini[1]>>24)==128 && (mini[1]&255)<=128 && ((mini[1]>>8)&255)<=128 && ((mini[1]>>16)&255)<=128);
        mc.oval(10,10,0,5,0xffffff);
        mc.oval(10,10,5,-1,0xffffff);
        mc.oval(10,10,5,5,0xffffff,1.,0.);
        mc.dot(10,10,-2,0xffffff,1.,.8);
        mc.dot(10,10,3,0xffffff,0.,.8);
        mc.oval(-2.4,-2.4,4,4,0xffffff);
        mc.dot(-1.7,-1.7,3,0xaabbcc,.7);
        mc.line(-3.5,-3.5,24.5,24.5,2.,0xddeeff,.8);
        for(auto p:mini) {
            unsigned alpha=p>>24;
            assert((p&255)<=alpha && ((p>>8)&255)<=alpha && ((p>>16)&255)<=alpha);
        }
    }

    puts("PASS: 11 light modes, 7 snow styles, sleigh tricks, parade, Potato mode, three-edge garland, multi-display clipping, full screen, occlusion, drifts, flight, alpha, preferences");
}
