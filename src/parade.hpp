#pragma once
#include "snow.hpp"

namespace snow {
// Coordinates are measured from the snow under each performer's feet.
template<class Surface>
struct Performer {
    Surface& c;
    double x,y,s;
    using Ink=std::uint32_t;
    static constexpr Ink ink=0x14243c, white=0xfffcf4, ice=0xb5d9ea, gold=0xffbd45;
    void oval(double u,double v,double rx,double ry,Ink color,double opacity=1) {
        c.oval(x+s*u,y+s*v,s*rx,s*ry,color,opacity);
    }
    void line(double u,double v,double a,double b,double d,Ink color,double opacity=1) {
        c.line(x+u*s,y+v*s,x+a*s,y+b*s,s*d,color,opacity);
    }
    void dance(double beat,int kind) {
        // Kick on alternating beats. The supporting foot stays planted while
        // the opposite wing swings up, then the next dancer echoes the move.
        const bool snowman=kind==0;
        const Ink coat=snowman?ice:ink, scarf=kind==0?0xe53248:kind==1?0x16bdab:0xbc5799;
        const double swing=std::sin(beat),bounce=std::abs(swing),lean=4*swing;
        const double lift=std::max(0.,-std::cos(2*beat))*4, hip=-15-3*bounce-lift;
        double head=hip-(snowman?23:18), face=lean*1.25;
        oval(0,1,18-3*bounce,2.5,0x123755,.28);
        for(int d:{-1,1}) {
            double kick=std::max(0.,swing*d);
            oval(d*(7+7*kick),-2-9*kick-lift,6,3,snowman?ink:gold);
            double elbow=hip-6+d*8*swing;
            line(lean+8*d,hip-5,lean+18*d,elbow,snowman?2.6:7,snowman?0x733125:ink);
            line(lean+18*d,elbow,lean+21*d,elbow-5,snowman?2.4:5,snowman?0x733125:ink);
            if(snowman) {
                oval(lean+d*21,elbow-6,4,4.5,scarf);
                oval(lean+d*18,elbow-6,1.8,2.3,scarf);
                line(lean+d*18,elbow-2,lean+d*22,elbow,2.2,white);
            }
        }
        oval(lean,hip,15,15,coat);
        oval(lean-1,hip-1,snowman?13.7:10,snowman?14:13,white);
        if(snowman) for(int i=0;i<3;++i) oval(face,hip-5+5*i,1.6,1.6,ink);
        oval(face,head,13,12,coat);
        if(snowman) oval(face-.7,head-1,12.2,11,white);
        else for(int d:{-1,1}) oval(face+d*4,head+1,6,8,white);
        for(int d:{-1,1}) {
            oval(face+d*4,head-1,1.4,1.9,ink);
            oval(face+d*7,head+2,2.2,1.4,0xff9b91);
        }
        line(face-1,head+1,face+(snowman?6:1),head+2,3,0xff8b21);
        if(snowman) {
            for(int i=-2;i<=2;++i) oval(face+2*i,head+6-.45*i*i,.85,.85,ink);
            line(face-13,head-9,face+13,head-9,4,ink);
            line(face,head-14,face+swing*2,head-18,15,ink);
            line(face-7,head-13,face+7,head-13,3,scarf);
            oval(face+7,head-14,2.2,2.2,gold);
        } else {
            oval(face,head-9,11,7,scarf);
            line(face-11,head-8,face+11,head-8,4,white);
            oval(face-3*swing,head-16,3.6,3.6,white);
        }
        line(face-10,head+10,face+9,head+10,5,scarf);
        line(face-7,head+10,face-17,head+13+4*std::cos(beat),4.5,scarf);
        line(face-7,head+8,face-7,head+12,2,gold);
    }

    void bandit(double t) {
        // A masked plum raccoon gallops away with a present. The tail follows
        // the hips with a delay while the parcel bobs against its paws.
        const double a=t*13, hop=6*std::abs(std::sin(a));
        constexpr Ink plum=0x653c89,lavender=0xbc91d3;
        oval(0,1,23,3,ink,.24);
        for(int i=8;i>=0;--i)
            oval(-10-3.6*i,-14-hop-1.3*i+3*std::sin(a-.36*i),6,5+.4*i,(i/2)%2?plum:lavender);
        for(int d:{-1,1}) {
            double stride=d*std::sin(a);
            line(-5*d,-14-hop,-8*d+stride*11,-3-hop-3*std::max(0.,d*std::cos(a)),6,ink);
        }
        oval(-3,-16-hop,14,11,plum);
        oval(3,-14-hop,8,7,lavender);
        double h=-32-hop;
        for(int d:{-1,1}) {
            oval(3+d*10,h-8,5,6,plum);
            oval(3+d*10,h-8,3,3,0xf4acac);
        }
        oval(3,h,15,12,lavender);
        for(int d:{-1,1}) {
            oval(5+d*6,h,7,5,ink);
            oval(6+d*6,h-1,2,2.4,white);
            oval(7+d*6,h-1,1,1.4,ink);
        }
        oval(6,h+5,7,4,white); oval(8,h+3,3,2,ink);
        line(-8,h+9,11,h+9,4,0x28d5bc);
        double box=-14-hop+2*std::sin(2*a);
        for(int i=0;i<14;++i) line(12,box-6+i,28,box-6+i,1.6,0xe02949);
        line(20,box-7,20,box+7,3,gold);line(12,box,28,box,2,gold);
        for(int d:{-1,1}) oval(20+d*3,box-8,3.5,2.4,gold);
        line(4,box+1,13,box+3,6,plum); oval(14,box+3,3,3,ink);
    }
};

template<class Surface>
void drawParade(Surface& canvas,const Storm& state) {
    const double t=state.paradeTime(),w=state.width;
    const double scale=std::min({state.scale*1.45,w/210.,state.height/125.});
    const double base=state.height-2*scale;
    auto actor=[&](double x,double size) {
        double bank=state.depth(x,state.age,false,state.windPhase);
        return Performer<Surface>{canvas,x,base-.8*bank,scale*size};
    };
    if(state.scene==2) {
        double p=t/Storm::paradeDuration;
        // Slow down for a furtive pause in the middle of the dash.
        double x=(p+.14*std::sin(6.283185*p))*(w+140*scale)-70*scale;
        actor(x,1).bandit(t);
        actor(x-102*scale,.88).dance(10*t,1);
        return;
    }
    double e=std::clamp(std::min(t,Storm::paradeDuration-t)/1.4,0.,1.);
    e=e*e*(3-2*e);
    double center=std::clamp(w*state.paradeX,96*scale,w-96*scale);
    double beat=t*6.9;
    for(int i=-1;i<=1;++i) {
        double x=center+i*58*scale+scale*9*std::sin(beat*.5);
        auto a=actor(x,i==0?1.:.85);
        a.y+=76*scale*(1-e);
        a.dance(beat+(state.scene?i*1.2:0),i==0?0:i<0?1:2);
    }
}
}
