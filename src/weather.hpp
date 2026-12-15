#pragma once
#include <algorithm>
#include <cmath>
#include <cstddef>

namespace snow {
struct Flake {
    double x, y, z, phase, speed;
    double vx=0, vy=0; // Logical pixels per second, also used for the shutter trails.
};

inline double snowDensity(int intensity) {
    constexpr double density[]={.46,1.,1.85,2.6,.72,1.45,1.32};
    return intensity>=0 && intensity<7 ? density[intensity] : 1.;
}

template<class StormType>
void stepWeather(StormType& state,double dt,int intensity,bool ledges,bool potato=false) {
    const double w=state.width,h=state.height,s=state.scale,t=state.time;
    auto& flakes=state.flakes;
    auto count=std::size_t(std::clamp(w*h/(s*s)*snowDensity(intensity)/3800.,20.,5500.));
    if(potato) count=std::clamp<std::size_t>(count/3,12,360);
    if(flakes.size()>count) flakes.resize(count);
    while(flakes.size()<count) {
        double z=state.random();
        flakes.push_back({state.random()*w,state.random()*h,z,state.random()*6.283,
                          (20+z*56)*(.8+.4*state.random())});
    }

    const double breeze=9+13*std::sin(t*.23+state.windPhase)+5*std::sin(t*.61);
    // A moving band of stronger wind sweeps down through the blizzard.
    const double squall=.5+.5*std::sin(t*1.31+state.windPhase+.7*std::sin(.48*t));
    // A snow globe has counter-rotating cells. Aspect correction gives the
    // two currents equal divergence with opposite signs, avoiding clumps.
    const double pi=3.141592653589793;
    // Even column counts keep the current continuous across the wrap seam.
    const double cellWidth=w/(2*std::max(1.,std::round(w/(2*h))));
    const double cellHeight=h/std::max(1.,std::round(h/cellWidth));
    const double shake=.5+.5*std::cos(.81*t+state.windPhase);
    const double spin=std::min(190*s,.9*std::min(cellWidth,cellHeight))*(.3+.7*shake*shake)/s;
    for(auto& f:flakes) {
        double last=f.y;
        double sway=std::sin(t*(.7+.5*f.z)+f.phase);
        double vx=breeze*(.6+.7*f.z)+sway*(9+f.z*10);
        double vy=f.speed*(1+.08*std::sin(t*1.4+f.phase));
        switch(intensity) {
        case 3: {
            double band=.5+.5*std::sin(f.y/(105*s)-t*1.9+state.windPhase);
            vx+=(100+245*squall+95*band)*(.42+.72*f.z);
            vy*=1.45+.75*band;
            break;
        }
        case 4:
            vx=.7*vx+14*sway;
            vy*=.58+.14*std::cos(t*1.6+f.phase);
            break;
        case 5:
            vx*=.62;
            vy*=.47;
            break;
        case 6: {
            double u=pi*f.x/cellWidth+state.windPhase+.4*std::sin(t*.6);
            double v=pi*std::max(0.,f.y)/cellHeight;
            double current=spin*(.72+.43*f.z);
            vx=.42*vx+current*std::sin(u)*std::cos(v);
            vy=.55*vy-current*(cellHeight/cellWidth)*std::cos(u)*std::sin(v);
            break;
        }
        }
        f.vx=vx; f.vy=vy;
        f.x+=dt*s*vx;
        if(f.x<0 || f.x>=w) f.x-=std::floor(f.x/w)*w;
        f.y+=dt*s*vy;
        bool landed=f.y>h;
        if(ledges && f.z<.75) for(const auto& p:state.roofs) {
            if(last<p.y && f.y>=p.y && f.x>=p.left && f.x<=p.right) { landed=true; break; }
        }
        if(landed) {
            // Interior births keep snow falling beneath wide windows.
            f.x=state.random()*w;
            f.y=state.random()<.22?state.random()*h:-4*s;
        }
    }
}

template<class Surface,class StormType>
void drawWeather(Surface& canvas,const StormType& state,int intensity) {
    const double s=state.scale,t=state.time;
    for(const auto& f:state.flakes) {
        double x=f.x,y=f.y,z=f.z;
        switch(intensity) {
        case 3: {
            // A short exposure keeps the direction readable at low frame rates.
            double shutter=(.009+.014*z)*s;
            double dx=f.vx*shutter,dy=f.vy*shutter;
            canvas.line(x-dx,y-dy,x,y,(.65+1.25*z)*s,0xcbeaff,.19+.35*z);
            canvas.dot(x,y,(.55+1.15*z*z)*s,0xf8fdff,.42+.46*z,1.1*s);
            break;
        }
        case 4: {
            // Loose clusters of snow tumble as they drift.
            double r=(1.1+3.6*z*z)*s;
            double angle=f.phase+t*(.6+z*.4);
            double dx=.44*r*std::cos(angle),dy=.44*r*std::sin(angle);
            canvas.dot(x,y,r,0xcbe5ff,.18+.27*z,1.65*r);
            canvas.dot(x+dx,y+dy,.65*r,0xffffff,.38+.4*z,r);
            canvas.dot(x-dx,y-dy,.8*r,0xf7fcff,.32+.38*z,1.1*r);
            break;
        }
        case 5: {
            // Individual crystals catch the light at different angles and rates.
            double glint=.5+.5*std::cos(t*(1.65+z*1.7)+f.phase*3);
            glint*=glint; glint*=glint; glint*=glint;
            auto ice=f.phase<1.2 ? 0xffe7b7u : 0xbbe8ffu;
            canvas.dot(x,y,(.65+.68*z+glint)*s,ice,.32+.25*z+.38*glint,1.2*s);
            double reach=glint*z*z;
            if(reach>.08) {
                double radius=(1+7*reach)*s;
                for(int i=0;i<3;++i) {
                    double a=f.phase+.36*t+i*1.047197551196598;
                    double dx=radius*std::cos(a),dy=radius*std::sin(a);
                    canvas.line(x-dx,y-dy,x+dx,y+dy,s,ice,.85*reach);
                }
                canvas.dot(x,y,1.1*s,0xffffff,glint,s);
            }
            break;
        }
        case 6: {
            double r=(.75+2*z*z)*s;
            canvas.line(x-f.vx*.021*s,y-f.vy*.021*s,x,y,1.3*r,0x9adcff,.17+.25*z);
            canvas.dot(x,y,r,0xf9fdff,.52+.44*z,(1+z)*s);
            break;
        }
        default:
            canvas.dot(x,y,(.7+1.85*z*z)*s,0xf7fcff,.4+.52*z,(.9+z*z*1.3)*s);
        }
    }
}
}
