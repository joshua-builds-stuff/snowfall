#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>

namespace snow {
namespace sleigh {
constexpr double tau=6.283185307179586;
inline double ease(double v) {
    v=std::clamp(v,0.,1.);
    return v*v*(3-2*v);
}
struct Point { double x,y; };

// Measure the route in logical pixels. Each deer reaches the loop and
// banks before the sleigh does. Both ends of the loop have a level tangent.
struct Route {
    double width,height,center,radius;
    int trick;
    double length() const { return width+tau*radius; }
    double roll(double d) const {
        return trick==1 ? tau*ease(.5+(d/width-center)/.24) : 0.;
    }
    Point at(double d) const {
        double x=d,dy=0;
        if(radius>0 && d>width*center) {
            double theta=std::min(tau,(d-width*center)/radius);
            x+=radius*(std::sin(theta)-theta);
            dy=radius*(std::cos(theta)-1);
        }
        double base=height*(.22+.052*std::sin(8*x/width));
        if(radius>0) base=std::max(base,2*radius+49.);
        if(trick==1) dy-=std::min(48.,height*.045)*(1-std::cos(roll(d)));
        return {x-100,base+dy};
    }
};

// Orthographic projection in the moving sleigh's local frame. The two
// runners and each pair of legs have separate coordinates along the roll axis.
struct Frame {
    Point p;
    double dx,dy,c,s,size;
    Frame(const Route& route,double d,double scale) {
        p=route.at(d);
        auto a=route.at(d-.5), b=route.at(d+.5);
        double pitch=std::atan2(b.y-a.y,b.x-a.x),roll=route.roll(d);
        dx=std::cos(pitch);dy=std::sin(pitch);
        c=std::cos(roll);s=std::sin(roll);
        size=scale*(1+.14*s);
        p.x*=scale;p.y*=scale;
    }
    Point operator()(double x,double y,double z=0) const {
        double v=y*c-z*s;
        return {p.x+size*(dx*x-dy*v),p.y+size*(dy*x+dx*v)};
    }
};

template<class Surface>
void presents(Surface& canvas,const Route& route,double flight,double scale,double seed) {
    constexpr std::uint32_t wrap[]={0xe1274c,0x018961,0x6860d7,0x007bb2,0xefab27,0xc21848};
    for(int i=0;i<6;++i) {
        double launch=route.center+(i-2.5)*.049,age=(flight-launch)*18;
        if(age<0 || age>=2.65) continue;
        auto from=route.at(launch*route.width);
        double alpha=ease((2.65-age)/.65),angle=age*(i%2?-1:1)*(1.6+.3*i);
        double x=from.x-13+age*(route.width/18*.45-19+6*std::sin(7*seed+i));
        double y=from.y-8-(60+10*(i%3))*age+65*age*age;
        double c=std::cos(angle),s=std::sin(angle);
        auto stripe=[&](double u,double v,double a,double b,double thickness,std::uint32_t color){
            canvas.line((x+c*u-s*v)*scale,(y+s*u+c*v)*scale,(x+c*a-s*b)*scale,
                        (y+s*a+c*b)*scale,thickness*scale,color,alpha);
        };
        auto ribbon=i%2?0xffdc68u:0xfff6e4u;
        // Square parcels with separate lids, crossed ribbon and a bow.
        for(int j=-4;j<=4;j+=2) stripe(-5,j,5,j,2.4,wrap[i]);
        stripe(-5,-4,5,-4,3.1,wrap[i]);
        stripe(-5,0,5,0,1.5,ribbon);
        stripe(0,-5,0,5,1.8,ribbon);
        for(int side:{-1,1}) {
            stripe(0,-5,side*3,-8,1.3,ribbon);
            stripe(side*3,-8,side*3,-5,1.2,ribbon);
            stripe(side*3,-5,0,-5,1.2,ribbon);
        }
        for(int k=1;k<=5;++k) {
            double t=age-k*.055;
            if(t<=0) continue;
            canvas.dot((x+5*std::sin(i+k+age*4))*scale,
                       (y+(t-age)*(65*(t+age)-60-10*(i%3)))*scale,
                       scale,0xffda70,alpha*(.9-.14*k));
        }
    }
}

template<class Surface>
void comet(Surface& canvas,const Route& route,double d,double scale,double time,double power) {
    // Overlap shrinking puffs with hotter cores, then shed cooling embers.
    for(int i=48;i>=0;--i) {
        double u=i/48.,q=(1-u)*power;
        auto p=route.at(d-(23+205*u*power));
        double flicker=std::sin(u*19-time*9)+.6*std::sin(u*31-time*14);
        double x=p.x*scale,y=(p.y+8+(2+8*u)*flicker)*scale;
        canvas.dot(x,y,(4+9*q)*scale,0xff441b,.34*q,12*scale);
        canvas.dot(x,y,(1+5*q)*scale,0xff8f19,.82*q,4*scale);
        canvas.dot(x,y,(.5+3*q)*scale,0xffed98,q*q,1.7*scale);
    }
    for(int i=0;i<34;++i) {
        double age=std::fmod(i*.618034+time*(.64+.05*(i%5)),1.);
        auto p=route.at(d-21-age*224*power);
        canvas.dot(p.x*scale,(p.y+7+age*(28*std::sin(83.*i)+10*age))*scale,
                   scale*(1.7-age),i%2?0xffbc32:0xfff7d6,power*(1-age));
    }
}
} // namespace sleigh

template<class Surface>
void drawSleigh(Surface& canvas,double flight,double scale,double time,int trick,double seed) {
    if(flight<=0 || flight>=1 || scale<=0) return;
    using sleigh::Frame;
    using sleigh::Point;
    using sleigh::ease;
    using Ink=std::uint32_t;
    constexpr Ink red=0xc12037,gold=0xffce71,deer=0x97502e,fur=0xfff6e4;
    double w=canvas.w/scale,h=canvas.h/scale;
    double radius=trick==4 ? std::min({w*.15,h*.105,118.}) : 0.;
    sleigh::Route route{w+200,h,.4+.2*seed,radius,trick};
    double d=flight*route.length();
    Frame body(route,d,scale);
    auto line=[&](Point a,Point b,double thickness,Ink color){
        canvas.line(a.x,a.y,b.x,b.y,thickness*scale,color);
    };
    auto spot=[&](Point p,double r,Ink color){
        canvas.dot(p.x,p.y,r*scale,color);
    };
    if(trick==2) {
        double power=ease((.32-std::abs(flight-route.center))/.1);
        if(power>0) sleigh::comet(canvas,route,d,scale,time+seed,power);
    }
    if(trick==3) sleigh::presents(canvas,route,flight,scale,seed);

    // The stardust follows the route, even at the top of the loop.
    for(int k=0;k<16;++k) {
        auto p=route.at(d-27-4*k);
        double x=p.x*scale,y=(p.y+10+4*std::sin(k+time*3))*scale;
        double light=.84-k*.05;
        canvas.dot(x,y,scale,gold,light);
        if(k%5==0) {
            double r=(2+std::sin(time*5+k))*scale;
            canvas.line(x-r,y,x+r,y,scale,fur,light);
            canvas.line(x,y-r,x,y+r,scale,fur,light);
        }
    }
    // The near and far rails exchange depth as the sleigh turns over.
    auto runner=[&](double z,Ink color){
        line(body(-19,15,z),body(18,15,z),2,color);
        line(body(18,15,z),body(23,11,z),2,color);
        line(body(-10,8,z),body(-12,15,z),2,color);
        line(body(12,8,z),body(10,15,z),2,color);
    };
    double side=body.c>=0?1.:-1.;
    runner(-side*7,0xac6525);
    line(body(-13,3,-7),body(13,3,-7),12,0x85172b);
    line(body(-13,3,7),body(13,3,7),12,0x85172b);
    spot(body(-14,-4),10,0x286345);
    line(body(-17,-13),body(-10,-12),2,gold);
    line(body(0,-1),body(2,-9),15,red);
    spot(body(4,-18),6,0xf3b68b);
    spot(body(6,-14),5.6,fur);
    spot(body(9,-17),1.7,0xf19868);
    line(body(-2,-22),body(7,-23),6,red);
    line(body(-2,-22),body(-10,-18+std::sin(time*6)),4,red);
    spot(body(-10,-18+std::sin(time*6)),2.5,fur);
    line(body(-2,-20),body(10,-21),2.5,fur);
    spot(body(7,-18,side*3),1,0x422d28);
    line(body(0,-8),body(10,-6),4,red);
    spot(body(11,-6),2.5,fur);
    auto hull=[&](double u,double v){return body(u,v,side*6);};
    line(hull(-15,3),hull(13,3),14,red);
    line(hull(-23,-6),hull(-18,4),6,red);
    line(hull(15,3),hull(20,-4),5,red);
    line(hull(-20,0),hull(17,0),2,gold);
    runner(side*7,gold);

    Point rein=body(11,-6);
    for(int i=1;i<=10;++i) {
        Frame f(route,d+11+6*i,scale);
        auto end=f(0,-6-5*std::pow(i/10.,2));
        line(rein,end,1,gold);
        rein=end;
    }
    for(int i=0;i<2;++i) {
        Frame f(route,d+39+i*31,scale);
        double bob=-5-i*3+2*std::sin(time*5+i);
        auto pt=[&](double x,double y,double z=0.){return f(x,y+bob,z);};
        for(int leg:{-1,1}) {
            for(int pair:{-1,1}) {
                double reach=leg*(7+pair*4*std::sin(time*7+i));
                auto knee=pt(reach,6,pair*3),hoof=pt(reach-3,10,pair*4);
                line(pt(leg*5,1,pair*2),knee,2,deer);
                line(knee,hoof,1.7,deer);
                spot(hoof,1.1,0x3a2920);
            }
        }
        line(pt(-4,0),pt(4,0),10,deer);
        spot(pt(-9,-2),1.8,fur);
        line(pt(5,0),pt(9,-9),5,deer);
        line(pt(5,-3),pt(9,-1),1.6,red);
        spot(pt(8,-1),1.4,gold);
        line(pt(9,-10),pt(13,-10),7,deer);
        line(pt(9,-11),pt(5,-18),1.5,0x583224);
        line(pt(7,-14),pt(2,-15),1.4,0x583224);
        line(pt(10,-12),pt(11,-17),1.3,0x583224);
        spot(pt(12,-11),1,fur);
        auto nose=pt(16,-10);
        if(i) canvas.dot(nose.x,nose.y,4*scale,0xff4337,.35,6*scale);
        spot(nose,1.8,i?0xff4242:0x412f2a);
    }
}
} // namespace snow
