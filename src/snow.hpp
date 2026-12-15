#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <random>
#include <vector>
#include "modes.hpp"
#include "weather.hpp"

namespace snow {
using Id = std::uintptr_t;
struct Rect { double x, y, right, bottom; };
struct Window { Id id; Rect r; bool maximized = false; };
struct Ledge { Id id; double left, right, y, origin; };
struct Layout { bool hidden = false; std::vector<Ledge> ledges; };
// Coordinates are top-left based. Windows arrive in front-to-back order.
// Clip a roof against all nearer windows, including ones spanning displays.
inline Layout layout(Rect screen, Rect work, const std::vector<Window>& windows, double scale) {
    Layout out;
    std::vector<Rect> above;
    for (auto win : windows) {
        auto r = win.r;
        if (r.right <= screen.x || r.x >= screen.right || r.bottom <= screen.y || r.y >= screen.bottom) continue;
        if (!win.maximized && r.x <= screen.x+1 && r.right >= screen.right-1 &&
            r.y <= screen.y+1 && r.bottom >= screen.bottom-1) {
            out.hidden = true;
            out.ledges.clear();
            break;
        }
        if (r.y > work.y+8*scale && r.y < work.bottom-15*scale &&
            r.right-r.x >= 90*scale && r.bottom-r.y >= 48*scale) {
            std::vector<Ledge> parts{{win.id,std::max(work.x,r.x+6*scale),
                                     std::min(work.right,r.right-6*scale),r.y,r.x}};
            for (auto q : above) {
                if (q.y > r.y || q.bottom < r.y-8*scale) continue;
                std::vector<Ledge> rest;
                for (auto p : parts) {
                    if (q.right <= p.left || q.x >= p.right) { rest.push_back(p); continue; }
                    auto l=p, h=p;
                    l.right=q.x; h.left=q.right;
                    if (l.right-l.left >= 12*scale) rest.push_back(l);
                    if (h.right-h.left >= 12*scale) rest.push_back(h);
                }
                parts.swap(rest);
                if (parts.empty()) break;
            }
            for (auto p : parts) if (p.right-p.left >= 12*scale) {
                p.left-=work.x; p.right-=work.x; p.y-=work.y; p.origin-=work.x;
                out.ledges.push_back(p);
            }
        }
        above.push_back(r);
    }
    return out;
}

struct Bank { Id id; double age; };
struct Storm {
    double width, height, scale, time=0, age=0, windPhase, visit;
    double trickSeed=0, paradeAt=0, paradeX=.5;
    int trick=0, scene=0;
    std::mt19937 generator;
    // Top and side strips only. This avoids another full-screen bitmap.
    mutable std::vector<std::uint32_t> needles;
    mutable int needleW=0, needleH=0;
    mutable double needleScale=0;
    mutable std::vector<float> groundWave;
    mutable int groundW=0;
    mutable double groundScale=0, groundPhase=0;
    std::vector<Flake> flakes;
    std::vector<Ledge> roofs;
    std::vector<Bank> banks;
    double random() { return generator() / 4294967296.; }
    Storm(double w, double h, double s, unsigned seed) :
        width(w), height(h), scale(s), generator(seed) {
        windPhase=random()*6.28;
        planFlight(10+random()*6);
        planParade(5+random()*4);
    }
    void resize(double w, double h, double s) {
        if (width>0 && height>0) {
            double sx=w/width, sy=h/height;
            for (auto& f:flakes) {
                f.x*=sx;
                if (f.x<0 || f.x>=w) f.x=0;
                f.y*=sy;
            }
        }
        width=w; height=h; scale=s;
        needles.clear(); needleW=needleH=0; needleScale=0;
        groundWave.clear(); groundW=0; groundScale=groundPhase=0;
    }
    void setRoofs(const std::vector<Ledge>& incoming) {
        roofs=incoming;
        std::vector<Bank> next;
        for (auto p:roofs) {
            if (std::any_of(next.begin(),next.end(),[&](auto b){return b.id==p.id;})) continue;
            next.push_back({p.id,roofAge(p.id)});
        }
        banks.swap(next);
    }
    double roofAge(Id id) const {
        for (auto b:banks) if (b.id==id) return b.age;
        return 0;
    }
    void clear() { age=0; for(auto& b:banks) b.age=0; }
    // Pick once per entrance. Randomness in draw() would make a character
    // change mid-flight, or flicker on displays with different frame rates.
    void planFlight(double when) {
        visit=when;
        trickSeed=random();
        trick=1+(trick+int(3*random()))%4;
    }
    void sendSleigh() { planFlight(time); }
    void planParade(double when) {
        paradeAt=when;
        paradeX=.23+.54*random();
        scene=(scene+1+int(random()*2))%3;
    }
    void paradeNow() { planParade(time); }
    static constexpr double paradeDuration=12;
    double paradeTime() const { return time-paradeAt; }
    double flight() const { return (time-visit)/18.; }
    void step(double seconds, Options opt) {
        double dt=std::clamp(seconds,0.,.1);
        time+=dt;
        if (time>visit+18) planFlight(time+40+65*random());
        if (paradeTime()>paradeDuration) planParade(time+24+42*random());
        double factor=snowDensity(opt.intensity);
        age=std::min(150.,age+dt*factor);
        for (auto& b:banks) b.age=std::min(100.,b.age+dt*factor);
        stepWeather(*this,dt,opt.intensity,opt.ledges,opt.potato);
    }
    static double bankWave(double u, double phase) {
        return .66+.15*std::sin(u*.024+phase)+.115*std::cos(u*.011-phase)
            +.05*std::sin(u*.077+phase)+.025*std::cos(u*.145);
    }
    double depth(double x, double elapsed, bool roof, double phase) const {
        double cap=roof?6*scale:std::min(height*.02,30*scale);
        double fullness=1-std::exp(-elapsed/(roof?22:36));
        return cap*fullness*bankWave(x/scale,phase);
    }
};
}
