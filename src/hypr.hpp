#pragma once
#include "snow.hpp"
#include <json.hpp>
#include <string>
#include <climits>

namespace hypr {
using Json=nlohmann::json;
struct Snapshot { Json monitors, clients; };

inline bool sameSpace(const Json& a,const Json& b) {
    if(a.contains("id") && b.contains("id")) return a["id"]==b["id"];
    if(a.contains("address") && b.contains("address")) return a["address"]==b["address"];
    return a.contains("name") && b.contains("name") && a["name"]==b["name"];
}

// Hyprland gives logical positions. The layer's configured size already
// excludes reserved space, so only the top and left offsets are needed.
inline snow::Layout layout(const Snapshot& data,const std::string& output,int width,int height) {
    for(const auto& m:data.monitors) {
        if(m.at("name")!=output) continue;
        double x=m.at("x").get<double>()+m.at("reserved").at(0).get<double>();
        double y=m.at("y").get<double>()+m.at("reserved").at(1).get<double>();
        snow::Rect area{x,y,x+width,y+height};
        std::vector<const Json*> visible;
        for(const auto& c:data.clients) {
            if(!c.value("mapped",true)||c.value("hidden",false)||!c.value("visible",true)) continue;
            if(c.at("monitor")!=m.at("id")) continue;
            if(!c.value("pinned",false) && !sameSpace(c.at("workspace"),m.at("activeWorkspace")) &&
               !(m.contains("specialWorkspace") && sameSpace(c.at("workspace"),m.at("specialWorkspace")))) continue;
            // Fullscreen is bit 2. Maximized and tiled windows may fill the work area.
            if(c.value("fullscreen",0)&2) return {true,{}};
            visible.push_back(&c);
        }
        auto rank=[](const Json* c) {
            int focus=c->value("focusHistoryID",-1);
            return std::make_pair(!c->value("floating",false),focus<0?INT_MAX:focus);
        };
        std::stable_sort(visible.begin(),visible.end(),[&](auto a,auto b){return rank(a)<rank(b);});
        std::vector<snow::Window> windows;
        for(auto c:visible) {
            auto& at=c->at("at");
            auto& size=c->at("size");
            double l=at.at(0),t=at.at(1);
            auto id=std::stoull(c->at("address").get<std::string>(),nullptr,16);
            windows.push_back({id,{l,t,l+size.at(0).get<double>(),t+size.at(1).get<double>()},true});
        }
        return snow::layout(area,area,windows,1.);
    }
    return {};
}
}
