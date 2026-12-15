#pragma once
#include "paint.hpp"
namespace snow {
inline void icon(Canvas c,bool mono=false) {
    c.clear();
    double s=c.w/64.;
    if(!mono) {
        c.dot(32*s,32*s,31*s,0x114a46);
        c.dot(32*s,32*s,28*s,0x19615b);
    }
    for(int k=0;k<6;k++) {
        double u=std::sin(k*3.14159265/3),v=std::cos(k*3.14159265/3);
        auto arm=[&](double a,double b,double x,double y) {
            c.line((32+a*u+b*v)*s,(32+a*v-b*u)*s,(32+x*u+y*v)*s,(32+x*v-y*u)*s,
                   s*(mono?4.7:3.7),0xffffff);
        };
        arm(0,0,mono?29:23,0); arm(12,0,18,7); arm(12,0,18,-7);
    }
    if(!mono) {
        c.dot(32*s,32*s,7*s,0xffde93);
        c.dot(32*s,32*s,5*s,0xd34043);
    }
}
}
