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

    // Boolean fullscreen (true / false)
    c["hidden"]=false;
    c["fullscreen"]=true;
    assert(layout(data,"eDP-1",1280,690).hidden);
    c["fullscreen"]=false;
    assert(!layout(data,"eDP-1",1280,690).hidden);

    // Malformed clients & monitors must never throw or break valid clients/fullscreen
    Snapshot noisy{Json::parse(R"([
        "not-an-object",
        {"name":"broken-mon"},
        {"name":"eDP-1","id":4,"x":-1280,"y":0,"reserved":[0,30,0,0],"activeWorkspace":{"id":3}},
        {"name":"DP-1","id":5,"x":0,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"address":"desk"}}
    ])"), Json::parse(R"([
        null,
        {"monitor":4,"workspace":{"id":3},"address":"not-hex","at":[-1200,160],"size":[800,400],"fullscreen":"bad","focusHistoryID":null,"floating":"nope"},
        {"monitor":4,"workspace":{"id":3},"address":"0x20"},
        {"monitor":4,"workspace":{"id":3},"address":"0x30","at":[-900],"size":[100,100]},
        {"monitor":4,"workspace":{"id":3},"address":"0x40","at":[-300,200],"size":[200,300],"fullscreen":false}
    ])")};
    auto nl=layout(noisy,"eDP-1",1280,690);
    assert(!nl.hidden && nl.ledges.size()==2);

    // Fullscreen client on target monitor still hides even when malformed peers precede it
    noisy.clients.push_back(Json::parse(R"({"monitor":4,"workspace":{"id":3},"fullscreen":true})"));
    assert(layout(noisy,"eDP-1",1280,690).hidden);

    // Cross-display occlusion: a floating window on DP-1 spanning onto eDP-1 clips eDP-1's ledge
    // without fullscreen on DP-1 hiding eDP-1.
    Snapshot cross{Json::parse(R"([
        {"name":"eDP-1","id":4,"x":-1280,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"id":3}},
        {"name":"DP-1","id":5,"x":0,"y":0,"reserved":[0,0,0,0],"activeWorkspace":{"id":7}}
    ])"), Json::parse(R"([
        {"monitor":5,"workspace":{"id":7},"address":"0xaa","at":[-400,100],"size":[600,400],"floating":true,"focusHistoryID":0,"fullscreen":2},
        {"monitor":4,"workspace":{"id":3},"address":"0xbb","at":[-1000,200],"size":[900,400],"floating":false,"focusHistoryID":1}
    ])")};
    auto cl=layout(cross,"eDP-1",1280,720);
    assert(!cl.hidden && cl.ledges.size()==2);
    assert(cl.ledges[0].left==886 && cl.ledges[0].right==1280);
    assert(cl.ledges[1].left==286 && cl.ledges[1].right==880);
    // Inactive workspace on DP-1 must NOT occlude eDP-1
    cross.clients[0]["workspace"]=Json::parse(R"({"id":99})");
    auto cl2=layout(cross,"eDP-1",1280,720);
    assert(!cl2.hidden && cl2.ledges.size()==1 && cl2.ledges[0].right==1174);

    puts("PASS Hyprland output, workspace, panel, ledge, maximized, fullscreen, malformed JSON, and cross-display occlusion");
}
