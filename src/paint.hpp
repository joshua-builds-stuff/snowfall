#pragma once
#include "snow.hpp"
#include <cstring>
#include "lights.hpp"
#include "sleigh.hpp"
#include "parade.hpp"

namespace snow {
// Both native compositors accept premultiplied BGRA. Keep the overlay
// transparent outside the shapes, including around antialiased edges.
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
        // Reject the transparent square corners before computing coverage.
        const double outer=r+blur*.5, inner=std::max(0.,r-blur*.5);
        for(int j=std::max(0,int(y-outer)); j<h && j<=y+outer; ++j) {
            double v=j+.5-y;
            for(int i=std::max(0,int(x-outer)); i<w && i<=x+outer; ++i) {
                double u=i+.5-x, d2=u*u+v*v;
                if(d2<outer*outer)
                    put(i,j,c,a*(d2<inner*inner?1.:std::min(1.,(outer-std::sqrt(d2))/blur)));
            }
        }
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
    void garland(double s,double time,int mode,bool greeneryOnly,bool potato) {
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
            if(greeneryOnly) for(double u=0;u<len;u+=2) {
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
                if(greeneryOnly) { stroke(u,v-5,u,v,2,0x203831); continue; }
                double rx=(top?2.6:3.6)*s,ry=(top?3.6:2.6)*s;
                if(mode==1) {
                    Color c=bulbs[(i+int(edge))%4];
                    dot(x,y,(potato?4:6)*s,c,.23+.06*std::sin(time*1.4+i+int(edge)),(potato?4:10)*s);
                    oval(x,y,rx,ry,c);
                    dot(x-.5*s,y-s,1.2*s,0xfff7e0);
                    continue;
                }
                int index=edge==Left?sideCount-1-i:sideCount+i+(top?0:topCount);
                auto bulb=christmasLight(index,sideCount,topCount,time,mode);
                double p=bulb.power;
                dot(x,y,(potato?3+2*p:4+3*p)*s,bulb.color,.07+.63*p,(potato?4:10)*s);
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
    void draw(const Storm& state,Options opt) {
        clear();
        double s=state.scale;
        if(opt.greenery) {
            auto& cache=state.needles;
            const int strip=int(std::ceil(22*s))+2, rows=std::min(h,strip), cols=std::min(w/2,strip);
            const size_t count=size_t(w)*rows+size_t(h-rows)*cols*2;
            bool build=cache.size()!=count;
            if(build) {
                garland(s,0,0,true,false);
                cache.resize(count);
            }
            size_t at=0;
            auto transfer=[&](Color* row,size_t n) {
                if(build) std::memcpy(cache.data()+at,row,n*sizeof(Color));
                else std::memcpy(row,cache.data()+at,n*sizeof(Color));
                at+=n;
            };
            transfer(pixels,size_t(w)*rows);
            for(int y=rows;y<h;++y) {
                transfer(pixels+size_t(y)*w,cols);
                transfer(pixels+size_t(y+1)*w-cols,cols);
            }
            garland(s,state.time,opt.lights,false,opt.potato);
        }
        double f=state.flight();
        if(opt.sleigh && f>=0 && f<=1)
            drawSleigh(*this,f,s,state.time,opt.tricks?state.trick:0,state.trickSeed);
        drawWeather(*this,state,opt.intensity);
        if(opt.characters && state.paradeTime()>=0 && state.paradeTime()<Storm::paradeDuration)
            drawParade(*this,state);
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
