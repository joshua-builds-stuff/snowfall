#pragma once
#include "snow.hpp"
#include <cstring>

namespace snow {
// Both native compositors accept premultiplied BGRA. Keep the overlay
// transparent outside the shapes, including around antialiased edges.
using Color=std::uint32_t;
inline Color blendColor(Color a,Color b,double t) {
    auto channel=[&](int shift) {
        return unsigned(((a>>shift)&255)*(1-t)+((b>>shift)&255)*t+.5);
    };
    return (channel(16)<<16)|(channel(8)<<8)|channel(0);
}

struct Bulb { Color color; double power; };

// The index runs up the left strand, across the top and down the right.
// Crossfade the last second of each six-second pattern into the next.
inline Bulb christmasLight(int index,int sideCount,int topCount,double time) {
    constexpr Color festive[]={0xff3356,0xffc239,0x22ed94,0x51bfff,0xff608c,0xffdd75};
    constexpr Color frost[]={0x52caff,0xd8fbff,0x9b83ff,0x4af7dc};
    double t=std::fmod(time,24.);
    double distance=std::abs(index-sideCount-(topCount-1)*.5);
    auto pulse=[](double cycles) {
        double peak=.5+.5*std::cos(6.283185307179586*cycles);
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
    fade=fade*fade*(3-2*fade);
    Bulb b=pattern((scene+1)%4);
    return {blendColor(a.color,b.color,fade),a.power+(b.power-a.power)*fade};
}

struct Canvas {
    int w,h;
    Color* pixels;
    void clear() { std::memset(pixels,0,size_t(w)*h*4); }
    void put(int x,int y,Color rgb,double opacity) {
        if (x<0||y<0||x>=w||y>=h||opacity<=0) return;
        unsigned alpha=unsigned(std::min(1.,opacity)*255+.5);
        Color& p=pixels[size_t(y)*w+x];
        auto mix=[&](unsigned c,unsigned old){return (c*alpha+old*(255-alpha)+127)/255;};
        p=(mix(255,p>>24)<<24)|(mix(rgb>>16,(p>>16)&255)<<16)|
          (mix((rgb>>8)&255,(p>>8)&255)<<8)|mix(rgb&255,p&255);
    }
    void oval(double x,double y,double rx,double ry,Color c,double a=1,double blur=.7) {
        double edge=std::min(rx,ry);
        for(int j=int(y-ry-blur); j<=y+ry+blur; ++j)
            for(int i=int(x-rx-blur); i<=x+rx+blur; ++i) {
                double u=(i+.5-x)/rx,v=(j+.5-y)/ry;
                double cover=.5+(1-std::sqrt(u*u+v*v))*edge/blur;
                put(i,j,c,a*std::clamp(cover,0.,1.));
            }
    }
    void dot(double x,double y,double r,Color c,double a=1,double blur=.8) {
        oval(x,y,r,r,c,a,blur);
    }
    void line(double x,double y,double X,double Y,double thickness,Color c,double a=1) {
        double dx=X-x,dy=Y-y,l=dx*dx+dy*dy;
        double r=thickness*.5;
        for(int j=int(std::min(y,Y)-r-1);j<=std::max(y,Y)+r+1;++j)
            for(int i=int(std::min(x,X)-r-1);i<=std::max(x,X)+r+1;++i) {
                double u=i+.5-x,v=j+.5-y;
                double t=l?std::clamp((u*dx+v*dy)/l,0.,1.):0;
                u-=t*dx; v-=t*dy;
                put(i,j,c,a*std::clamp(.5+r-std::sqrt(u*u+v*v),0.,1.));
            }
    }
    void garland(double s,double time,bool show) {
        // Local coordinates run along the edge (u) and into the screen (v).
        // Fit whole swags and evenly spaced bulbs to each display.
        enum Edge { Top, Left, Right };
        int sideCount=std::max(0,int(std::round((h/s-20)/24)));
        int topCount=std::max(0,int(std::round((w/s-12)/24)));
        for(Edge edge:{Top,Left,Right}) {
            bool top=edge==Top;
            double len=(top?w:h)/s;
            int swags=std::max(1,int(std::round(len/210)));
            auto inset=[&](double u){
                double wave=std::sin(3.14159265*swags*u/len);
                return 5+(top?6:2.5)*wave*wave;
            };
            auto X=[&](double u,double v){return top?u*s:edge==Left?v*s:w-v*s;};
            auto Y=[&](double u,double v){return (top?v:u)*s;};
            auto stroke=[&](double u,double v,double a,double b,double weight,Color c){
                line(X(u,v),Y(u,v),X(a,b),Y(a,b),weight*s,c);
            };
            for(double u=0;u<len;u+=2) {
                double v=inset(u),r=5+2*std::sin(3.7*u);
                stroke(u,v,u+2,inset(u+2),3,0x173831);
                stroke(u,v,u+r,v+r,1.6,0x20594a);
                stroke(u,v,u+r*1.4,v-r*.83,1.8,0x477e60);
                stroke(u,v,u+r,v+.43*r,1,0x80a67a);
            }
            // Leave space at the turns so adjacent strings never double up.
            double start=top?6:20, end=top?len-6:len;
            int count=top?topCount:sideCount;
            constexpr Color bulbs[]={0xff6962,0xffd275,0x83e0c7,0xffe7a2};
            for(int i=0;i<count;++i) {
                double u=start+(i+.5)*(end-start)/count,v=inset(u)+6;
                double x=X(u,v),y=Y(u,v);
                stroke(u,v-5,u,v,2,0x203831);
                double rx=(top?2.6:3.6)*s,ry=(top?3.6:2.6)*s;
                if(!show) {
                    Color c=bulbs[(i+int(edge))%4];
                    dot(x,y,6*s,c,.23+.06*std::sin(time*1.4+i+int(edge)),10*s);
                    oval(x,y,rx,ry,c);
                    dot(x-.5*s,y-s,1.2*s,0xfff7e0);
                    continue;
                }
                int index=edge==Left?sideCount-1-i:sideCount+i+(top?0:topCount);
                auto bulb=christmasLight(index,sideCount,topCount,time);
                double p=bulb.power;
                dot(x,y,(4+3*p)*s,bulb.color,.07+.63*p,10*s);
                oval(x,y,rx,ry,blendColor(0x201321,bulb.color,.42+.58*p));
                dot(x-.5*s,y-s,(.75+.95*p)*s,0xfffbe6,.35+.65*p);
                if(p>.8) {
                    double glint=(p-.8)*5;
                    line(x-5*s,y,x+5*s,y,s,0xfff8ce,.65*glint);
                    line(x,y-6*s,x,y+6*s,s,0xfff8ce,.8*glint);
                }
            }
        }
    }
    void santa(double x,double y,double s,double t) {
        constexpr Color red=0xb42134, gold=0xffce71, deer=0x874531, fur=0xfff6e4;
        auto stroke=[&](double u,double v,double a,double b,double d,Color c){
            line(x+s*u,y+s*v,x+s*a,y+s*b,s*d,c);
        };
        auto shape=[&](double u,double v,double a,double b,Color c){
            oval(x+s*u,y+s*v,a*s,b*s,c);
        };
        for(int k=0;k<12;k++) dot(x-(29+5*k)*s,y+(11+4*std::sin(k+t*3))*s,s,gold,.8-k*.06);
        stroke(-19,15,18,15,2,gold); stroke(18,15,23,11,2,gold);
        stroke(-10,10,-12,15,2,gold); stroke(12,10,10,15,2,gold);
        shape(-14,-3,10,11,0x41744f); shape(2,-6,10,13,red);
        shape(4,-18,6,6,0xf3b68b); shape(6,-14,6,6,fur);
        stroke(-2,-22,7,-23,6,red); stroke(-2,-22,-9,-18,4,red);
        shape(-10,-17,2.5,2.5,fur); stroke(-2,-20,10,-21,2.5,fur);
        shape(8,-18,1,1,0x422d28);
        stroke(-19,2,15,2,16,red); stroke(-23,-6,-18,4,6,red);
        stroke(15,3,20,-4,5,red); stroke(-20,0,17,0,2,gold);
        stroke(12,-7,73,-10,1,gold);
        for(int i=0;i<2;i++) {
            double a=39+i*31,b=-5-i*3+2*std::sin(t*5+i),kick=4*std::sin(t*7+i);
            shape(a,b,9,5,deer); stroke(a+5,b,a+9,b-9,5,deer);
            shape(a+11,b-10,5,3.5,deer);
            stroke(a+9,b-11,a+5,b-18,1.5,0x583224);
            stroke(a+7,b-14,a+2,b-15,1.4,0x583224);
            stroke(a+10,b-12,a+11,b-17,1.3,0x583224);
            shape(a+12,b-11,1,.9,fur);
            shape(a+16,b-10,1.8,1.6,i?0xff4242:0x412f2a);
            shape(a-9,b-2,2,1.7,fur);
            for (int d:{-1,1}) {
                stroke(a+5*d,b+2,a+11*d+kick,b+8,2,deer);
                stroke(a+4*d,b+2,a+6*d-kick,b+10,1.8,deer);
            }
        }
    }
    void draw(const Storm& state,Options opt) {
        clear();
        double s=state.scale;
        if(opt.greenery) garland(s,state.time,opt.lightShow);
        double f=state.flight();
        if(opt.sleigh && f>=0 && f<=1)
            santa(-100*s+(w+200*s)*f,h*.22+std::sin(8*f)*h*.052,s,state.time);
        for(auto p:state.flakes) {
            double radius=(.7+1.85*p.z*p.z)*s;
            dot(p.x,p.y,radius,0xf7fcff,.4+.52*p.z,(.9+p.z*p.z*1.3)*s);
        }
        auto drawBank=[&](double left,double right,double base,double age,bool roof,double phase,double origin) {
            if(age<=0) return;
            for(int x=int(left);x<right;++x) {
                double d=state.depth(x-origin,age,roof,phase);
                if(roof) d*=std::clamp(std::min(x-left,right-x)/(6*s),0.,1.);
                int y0=int(base);
                for(int k=0;k<d;++k) {
                    double alpha=std::min(1.,d-k);
                    put(x,y0-1-k,k+2*s>d?0xfaffff:k<d*.26?0xbcd9eb:0xe2f1fa,alpha*.94);
                }
            }
        };
        drawBank(0,w,h,state.age,false,state.windPhase,0);
        if(opt.ledges) for(auto p:state.roofs)
            drawBank(p.left,p.right,p.y,state.roofAge(p.id),true,double(p.id%347),p.origin);
    }
};
}
