#include "../src/hypr.hpp"
#include <cassert>
#include <cstdio>
int main(){
    using namespace hypr;
    Snapshot data{Json::parse(R"([{"name":"eDP-1","id":4,"x":-1280,"y":0,"reserved":[0,30,0,0],"activeWorkspace":{"id":3}},
        {"name":"DP-1","id":5,"x":0,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"address":"desk"}}])"),
        Json::parse(R"([{"monitor":4,"workspace":{"id":3},"address":"0xff","at":[-1200,160],"size":[800,400]},
        {"monitor":4,"workspace":{"id":2},"fullscreen":2},{"monitor":5,"workspace":{"address":"desk"},"fullscreen":2}])")};
    auto a=layout(data,"eDP-1",1280,690);
    assert(!a.hidden && a.ledges.size()==1 && a.ledges[0].left==86 && a.ledges[0].y==130);
    assert(layout(data,"DP-1",1920,1080).hidden);
    auto& c=data.clients[0];
    c["at"]={-1280,30}; c["size"]={1280,690}; c["fullscreen"]=1;
    assert(!layout(data,"eDP-1",1280,690).hidden);
    c["fullscreen"]=2;
    assert(layout(data,"eDP-1",1280,690).hidden);
    c["hidden"]=true;
    assert(!layout(data,"eDP-1",1280,690).hidden);
    puts("PASS Hyprland output, workspace, panel, ledge, maximized and fullscreen handling");
}
