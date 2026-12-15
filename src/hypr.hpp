#pragma once
#include "snow.hpp"
#include <json.hpp>
#include <cstdlib>
#include <string>
#include <climits>

namespace hypr {
using Json=nlohmann::json;
struct Snapshot { Json monitors, clients; };

inline bool sameSpace(const Json& a,const Json& b) {
    if(!a.is_object() || !b.is_object()) return false;
    for(const char* key:{"id","address","name"}) {
        auto ia=a.find(key), ib=b.find(key);
        if(ia!=a.end() && ib!=b.end() && !ia->is_null() && !ib->is_null())
            return *ia==*ib;
    }
    return false;
}

inline bool flag(const Json& o,const char* key,bool fallback) {
    auto it=o.find(key);
    if(it==o.end()) return fallback;
    if(it->is_boolean()) return it->get<bool>();
    if(it->is_number_integer()) return it->get<std::int64_t>()!=0;
    return fallback;
}

inline bool isFullscreen(const Json& c) {
    auto it=c.find("fullscreen");
    if(it==c.end()) return false;
    if(it->is_boolean()) return it->get<bool>();
    if(it->is_number_integer()) return (it->get<std::int64_t>()&2)!=0;
    return false;
}

// Hyprland gives logical positions. The layer's configured size already
// excludes reserved space, so only the top and left offsets are needed.
inline snow::Layout layout(const Snapshot& data,const std::string& output,int width,int height) {
    if(!data.monitors.is_array()) return {};
    for(const auto& m:data.monitors) {
        if(!m.is_object()) continue;
        auto itName=m.find("name");
        if(itName==m.end() || !itName->is_string() || *itName!=output) continue;
        auto itId=m.find("id");
        auto itX=m.find("x"), itY=m.find("y");
        if(itId==m.end() || itId->is_null() ||
           itX==m.end() || !itX->is_number() ||
           itY==m.end() || !itY->is_number()) continue;
        double rx=0, ry=0;
        if(auto itRes=m.find("reserved"); itRes!=m.end() && itRes->is_array() && itRes->size()>=2 &&
           (*itRes)[0].is_number() && (*itRes)[1].is_number()) {
            rx=(*itRes)[0].get<double>();
            ry=(*itRes)[1].get<double>();
        }
        double x=itX->get<double>()+rx, y=itY->get<double>()+ry;
        snow::Rect area{x,y,x+width,y+height};
        if(!data.clients.is_array()) return {};
        std::vector<const Json*> visible;
        for(const auto& c:data.clients) {
            if(!c.is_object()) continue;
            if(!flag(c,"mapped",true) || flag(c,"hidden",false) || !flag(c,"visible",true)) continue;
            auto itMon=c.find("monitor");
            if(itMon==c.end() || itMon->is_null()) continue;
            const Json* owner=nullptr;
            for(const auto& mon:data.monitors) {
                if(!mon.is_object()) continue;
                auto mid=mon.find("id");
                if(mid!=mon.end() && !mid->is_null() && *mid==*itMon) { owner=&mon; break; }
            }
            if(!owner) continue;
            if(!flag(c,"pinned",false)) {
                auto ws=c.find("workspace");
                if(ws==c.end()) continue;
                auto active=owner->find("activeWorkspace");
                auto special=owner->find("specialWorkspace");
                bool onActive=active!=owner->end() && sameSpace(*ws,*active);
                bool onSpecial=special!=owner->end() && sameSpace(*ws,*special);
                if(!onActive && !onSpecial) continue;
            }
            // Fullscreen is bit 2 (or bool true). Maximized and tiled windows may fill the work area.
            if(owner==&m && isFullscreen(c)) return {true,{}};
            visible.push_back(&c);
        }
        auto rank=[](const Json* c) {
            bool floating=flag(*c,"floating",false);
            int focus=INT_MAX;
            if(auto it=c->find("focusHistoryID"); it!=c->end() && it->is_number_integer()) {
                int v=it->get<int>();
                if(v>=0) focus=v;
            }
            return std::make_pair(!floating,focus);
        };
        std::stable_sort(visible.begin(),visible.end(),[&](auto a,auto b){return rank(a)<rank(b);});
        std::vector<snow::Window> windows;
        for(auto c:visible) {
            auto itAt=c->find("at"), itSize=c->find("size");
            if(itAt==c->end() || itSize==c->end() ||
               !itAt->is_array() || !itSize->is_array() ||
               itAt->size()<2 || itSize->size()<2 ||
               !(*itAt)[0].is_number() || !(*itAt)[1].is_number() ||
               !(*itSize)[0].is_number() || !(*itSize)[1].is_number()) continue;
            double l=(*itAt)[0].get<double>(), t=(*itAt)[1].get<double>();
            double cw=(*itSize)[0].get<double>(), ch=(*itSize)[1].get<double>();
            snow::Id id=0;
            if(auto itAddr=c->find("address"); itAddr!=c->end() && itAddr->is_string()) {
                const auto& s=itAddr->get_ref<const std::string&>();
                char* end=nullptr;
                auto parsed=std::strtoull(s.c_str(),&end,16);
                if(end!=s.c_str() && *end=='\0') id=snow::Id(parsed);
            }
            windows.push_back({id,{l,t,l+cw,t+ch},true});
        }
        return snow::layout(area,area,windows,1.);
    }
    return {};
}
}
