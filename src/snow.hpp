#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <random>
#include <vector>

namespace snow {
using Id = std::uintptr_t;
struct Rect { double x, y, right, bottom; };
struct Window { Id id; Rect r; bool maximized = false; };
struct Ledge { Id id; double left, right, y, origin; };
struct Layout { bool hidden = false; std::vector<Ledge> ledges; };
struct Options {
    int intensity = 1;
    bool ledges = true, greenery = true, sleigh = true;
    bool lightShow = true;
    // Store the opt-out so existing preferences get the show on upgrade.
    int pack() const {
        return intensity | (ledges?4:0) | (greenery?8:0) | (sleigh?16:0) | (lightShow?0:32);
    }
    static Options unpack(int v) {
        if (v < 0 || v > 63 || (v&3) == 3) return {};
        return {v&3, bool(v&4), bool(v&8), bool(v&16), !(v&32)};
    }
};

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

struct Flake { double x, y, z, phase, speed; };
struct Bank { Id id; double age; };
struct Storm {
    double width, height, scale, time=0, age=0, windPhase, visit;
    std::mt19937 generator;
    std::vector<Flake> flakes;
    std::vector<Ledge> roofs;
    std::vector<Bank> banks;
    double random() { return generator() / 4294967296.; }
    Storm(double w, double h, double s, unsigned seed) :
        width(w), height(h), scale(s), generator(seed) {
        windPhase=random()*6.28; visit=12+random()*8;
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
    void sendSleigh() { visit=time; }
    double flight() const { return (time-visit)/18.; }
    void step(double seconds, Options opt) {
        double dt=std::clamp(seconds,0.,.1);
        time+=dt;
        if (time>visit+18) visit=time+100+80*random();
        double factor=opt.intensity==0?.46:opt.intensity==1?1:1.85;
        age=std::min(150.,age+dt*factor);
        for (auto& b:banks) b.age=std::min(100.,b.age+dt*factor);
        auto count=std::size_t(std::clamp(width*height/(scale*scale)*factor/3800.,20.,5500.));
        if (flakes.size()>count) flakes.resize(count);
        while(flakes.size()<count) {
            double z=random();
            flakes.push_back({random()*width,random()*height,z,random()*6.283,(20+z*56)*(0.8+.4*random())});
        }
        double breeze=9+13*std::sin(time*.23+windPhase)+5*std::sin(time*.61);
        for (auto& f:flakes) {
            double last=f.y;
            f.x+=dt*scale*(breeze*(.6+.7*f.z)+std::sin(time*(.7+.5*f.z)+f.phase)*(9+f.z*10));
            if (f.x<0) f.x+=width;
            if (f.x>=width) f.x-=width;
            f.y+=dt*scale*f.speed*(1+.08*std::sin(time*1.4+f.phase));
            bool landed=f.y>height;
            if (opt.ledges && f.z<.75) for(auto p:roofs) {
                if (last<p.y && f.y>=p.y && f.x>=p.left && f.x<=p.right) { landed=true; break; }
            }
            if (landed) {
                // Interior births keep the space under wide windows snowing.
                f.x=random()*width; f.y=random()<.22?random()*height:-4*scale;
            }
        }
    }
    double depth(double x, double elapsed, bool roof, double phase) const {
        double u=x/scale;
        double cap=roof?6*scale:std::min(height*.02,30*scale);
        double fullness=1-std::exp(-elapsed/(roof?22:36));
        return cap*fullness*(.66+.15*std::sin(u*.024+phase)+.115*std::cos(u*.011-phase)
                            +.05*std::sin(u*.077+phase)+.025*std::cos(u*.145));
    }
};
}
