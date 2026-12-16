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
    static void blend(Color& p,unsigned r,unsigned g,unsigned b,unsigned alpha) {
        if(alpha==0) return;
        if(alpha==255) { p=0xFF000000u|(r<<16)|(g<<8)|b; return; }
        if(p==0) {
            p=(alpha<<24)|(((r*alpha+127)/255)<<16)|
              (((g*alpha+127)/255)<<8)|((b*alpha+127)/255);
            return;
        }
        unsigned inv=255-alpha;
        auto mix=[&](unsigned c,unsigned old){return (c*alpha+old*inv+127)/255;};
        p=(mix(255,p>>24)<<24)|(mix(r,(p>>16)&255)<<16)|
          (mix(g,(p>>8)&255)<<8)|mix(b,p&255);
    }
    void put(int x,int y,Color rgb,double opacity) {
        if(x<0||y<0||x>=w||y>=h||opacity<=0) return;
        unsigned alpha=unsigned(std::min(1.,opacity)*255+.5);
        if(alpha==0) return;
        blend(pixels[size_t(y)*w+x],(rgb>>16)&255,(rgb>>8)&255,rgb&255,alpha);
    }
    void oval(double x,double y,double rx,double ry,Color c,double a=1,double blur=.7) {
        if(rx<=0||ry<=0||blur<=0||a<=0) return;
        double edge=std::min(rx,ry);
        const int j0=std::max(0,int(std::floor(y-ry-blur)));
        const int j1=std::min(h,int(std::ceil(y+ry+blur))+1);
        const int i0=std::max(0,int(std::floor(x-rx-blur)));
        const int i1=std::min(w,int(std::ceil(x+rx+blur))+1);
        for(int j=j0; j<j1; ++j)
            for(int i=i0; i<i1; ++i) {
                double u=(i+.5-x)/rx,v=(j+.5-y)/ry;
                double cover=.5+(1-std::sqrt(u*u+v*v))*edge/blur;
                if(cover>0) put(i,j,c,a*std::min(1.,cover));
            }
    }
    void dot(double x,double y,double r,Color c,double a=1,double blur=.8) {
        // Reject the transparent square corners before computing coverage.
        const double outer=r+blur*.5, inner=std::max(0.,r-blur*.5);
        if(a<=0||outer<=0) return;
        const double outer2=outer*outer, inner2=inner*inner;
        const double inv_blur=blur>0?1./blur:0.;
        const unsigned cr=(c>>16)&255, cg=(c>>8)&255, cb=c&255;
        const unsigned innerAlpha=unsigned(std::min(1.,a)*255+.5);
        if(innerAlpha==0) return;
        const int j0=std::max(0,int(std::floor(y-outer)));
        const int j1=std::min(h,int(std::ceil(y+outer))+1);
        const int i0=std::max(0,int(std::floor(x-outer)));
        const int i1=std::min(w,int(std::ceil(x+outer))+1);
        for(int j=j0; j<j1; ++j) {
            double v=j+.5-y;
            Color* row=pixels+size_t(j)*w;
            for(int i=i0; i<i1; ++i) {
                double u=i+.5-x, d2=u*u+v*v;
                if(d2>=outer2) continue;
                unsigned alpha=d2<inner2?innerAlpha
                    :unsigned(std::min(1.,a*std::min(1.,(outer-std::sqrt(d2))*inv_blur))*255+.5);
                blend(row[i],cr,cg,cb,alpha);
            }
        }
    }
    void line(double x,double y,double X,double Y,double thickness,Color c,double a=1) {
        if(a<=0||thickness<=0) return;
        double dx=X-x,dy=Y-y,l=dx*dx+dy*dy;
        double inv_l=l?1./l:0.;
        double r=thickness*.5, max_r=r+.5, max_d2=max_r*max_r;
        const int j0=std::max(0,int(std::floor(std::min(y,Y)-r-1)));
        const int j1=std::min(h,int(std::ceil(std::max(y,Y)+r+1))+1);
        const int i0=std::max(0,int(std::floor(std::min(x,X)-r-1)));
        const int i1=std::min(w,int(std::ceil(std::max(x,X)+r+1))+1);
        for(int j=j0;j<j1;++j)
            for(int i=i0;i<i1;++i) {
                double u=i+.5-x,v=j+.5-y;
                double t=std::clamp((u*dx+v*dy)*inv_l,0.,1.);
                u-=t*dx; v-=t*dy;
                double d2=u*u+v*v;
                if(d2>=max_d2) continue;
                put(i,j,c,a*std::min(1.,max_r-std::sqrt(d2)));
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
            for(int i=0;i<count;++i) {
                double u=start+(i+.5)*(end-start)/count,v=inset(u)+6;
                double x=X(u,v),y=Y(u,v);
                if(greeneryOnly) { stroke(u,v-5,u,v,2,0x203831); continue; }
                double rx=(top?2.6:3.6)*s,ry=(top?3.6:2.6)*s;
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
            bool build=cache.size()!=count||state.needleW!=w||state.needleH!=h||state.needleScale!=s;
            if(build) {
                garland(s,0,0,true,false);
                cache.resize(count);
                state.needleW=w; state.needleH=h; state.needleScale=s;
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
            const double cap=roof?6*s:std::min(state.height*.02,30*s);
            const double fullness=1-std::exp(-age/(roof?22:36));
            const double scaleDepth=cap*fullness;
            const float* wave=nullptr;
            if(!roof) {
                if(state.groundW!=w||state.groundScale!=s||state.groundPhase!=phase||int(state.groundWave.size())!=w) {
                    state.groundWave.resize(w);
                    for(int i=0;i<w;++i) state.groundWave[i]=float(Storm::bankWave(i/s,phase));
                    state.groundW=w; state.groundScale=s; state.groundPhase=phase;
                }
                wave=state.groundWave.data();
            }
            const int x0=std::max(0,int(std::floor(left)));
            const int x1=std::min(w,int(std::ceil(right)));
            const int y0=int(base);
            for(int x=x0;x<x1;++x) {
                double d=scaleDepth*(wave?double(wave[x]):Storm::bankWave((x-origin)/s,phase));
                if(roof) d*=std::clamp(std::min(x-left,right-x)/(6*s),0.,1.);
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
