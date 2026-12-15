#include "../src/paint.hpp"
#include <cassert>
#include <cstdio>
using namespace snow;
static void checkGarland(int w,int h,double scale) {
    // No simulation steps, so the only painted pixels belong to the garland.
    Storm still(w,h,scale,7);
    std::vector<Color> pixels(w*h);
    Canvas canvas{w,h,pixels.data()};
    Options opt;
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
    opt.greenery=false;
    canvas.draw(still,opt);
    assert(std::all_of(pixels.begin(),pixels.end(),[](Color p){return p==0;}));
}

int main() {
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
    for(int v=0;v<32;v++) if((v&3)!=3) assert(Options::unpack(v).pack()==v);
    puts("PASS: three-edge garland, multi-display clipping, full screen, occlusion, drifts, flight, alpha, preferences");
}
