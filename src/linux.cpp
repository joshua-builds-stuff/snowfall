#include "paint.hpp"
#include "hypr.hpp"
#include "linux_updates.hpp"
#include <wayland-client.h>
#include "layer.h"
#include <algorithm>
#include <cerrno>
#include <chrono>
#include <csignal>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <memory>
#include <poll.h>
#include <sys/file.h>
#include <sys/mman.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <unistd.h>

using namespace std::chrono;
using Clock=steady_clock;
namespace {
wl_display* display;
wl_compositor* compositor;
wl_shm* shm;
zwlr_layer_shell_v1* shell;
volatile sig_atomic_t stopping=0;
bool paused=false;
snow::Options prefs;
std::string settings,hyprSocket;
hypr::Snapshot snapshot;
bool failed=false;

std::string env(const char* key) {
    const char* s=std::getenv(key);
    return s?s:"";
}
sockaddr_un address(const std::string& path) {
    sockaddr_un addr{};
    addr.sun_family=AF_UNIX;
    if(path.size()>=sizeof(addr.sun_path)) throw std::runtime_error("Socket path too long");
    std::strcpy(addr.sun_path,path.c_str());
    return addr;
}
struct Fd {
    int fd;
    ~Fd(){if(fd>=0) close(fd);}
};
hypr::Json query(const char* request) {
    Fd sock{socket(AF_UNIX,SOCK_STREAM|SOCK_CLOEXEC,0)};
    auto addr=address(hyprSocket);
    timeval timeout{0,40000};
    setsockopt(sock.fd,SOL_SOCKET,SO_RCVTIMEO,&timeout,sizeof timeout);
    setsockopt(sock.fd,SOL_SOCKET,SO_SNDTIMEO,&timeout,sizeof timeout);
    if(connect(sock.fd,(sockaddr*)&addr,sizeof addr)<0 ||
       send(sock.fd,request,strlen(request),MSG_NOSIGNAL)!=ssize_t(strlen(request))) return {};
    std::string result;
    char buf[8192];
    while(result.size()<8*1024*1024) {
        auto n=read(sock.fd,buf,sizeof buf);
        if(n==0) return hypr::Json::parse(result,nullptr,false);
        if(n<0) break;
        result.append(buf,n);
    }
    return {};
}
void scan() {
    auto monitors=query("j/monitors");
    if(monitors.is_array()) {
        auto clients=query("j/clients");
        if(clients.is_array()) {
            snapshot={std::move(monitors),std::move(clients)};
            return;
        }
    }
    static bool warned=false;
    if(!warned) std::fprintf(stderr,"Hyprland window data unavailable. Check the session or pause for fullscreen.\n");
    warned=true;
    snapshot={};
}

struct Buffer {
    wl_buffer* handle=nullptr;
    snow::Color* data=nullptr;
    size_t bytes=0;
    bool busy=false;
    ~Buffer(){
        if(handle) wl_buffer_destroy(handle);
        if(data) munmap(data,bytes);
    }
    bool create(int w,int h) {
        if(w<=0||h<=0) return false;
        bytes=size_t(w)*h*4;
        Fd f{memfd_create("snowfall",MFD_CLOEXEC)};
        if(f.fd<0 || ftruncate(f.fd,bytes)<0) return false;
        void* map=mmap(nullptr,bytes,PROT_READ|PROT_WRITE,MAP_SHARED,f.fd,0);
        if(map==MAP_FAILED) return false;
        data=static_cast<snow::Color*>(map);
        auto pool=wl_shm_create_pool(shm,f.fd,int(bytes));
        if(!pool) return false;
        handle=wl_shm_pool_create_buffer(pool,0,w,h,w*4,WL_SHM_FORMAT_ARGB8888);
        wl_shm_pool_destroy(pool);
        if(!handle) return false;
        static const wl_buffer_listener listener{
            [](void* p,wl_buffer*){static_cast<Buffer*>(p)->busy=false;}
        };
        wl_buffer_add_listener(handle,&listener,this);
        return true;
    }
};
struct Screen {
    uint32_t id;
    std::string name;
    wl_output* output=nullptr;
    wl_surface* surface=nullptr;
    zwlr_layer_surface_v1* layer=nullptr;
    int w=0,h=0,outputScale=1,bufferScale=1;
    bool closed=false,blank=false,covered=false,dirty=true;
    std::unique_ptr<Buffer> buffers[2];
    std::unique_ptr<snow::Storm> storm;
    ~Screen(){
        if(layer) zwlr_layer_surface_v1_destroy(layer);
        if(surface) wl_surface_destroy(surface);
        if(output) wl_output_destroy(output);
    }
    void reconfigure(int nextW,int nextH,int nextScale) {
        nextScale=wl_surface_get_version(surface)>=WL_SURFACE_SET_BUFFER_SCALE_SINCE_VERSION
            ? std::max(1,nextScale) : 1;
        uint64_t pw=uint64_t(nextW)*nextScale, ph=uint64_t(nextH)*nextScale;
        if(nextW<=0||nextH<=0||pw>32768||ph>32768||pw*ph>100000000) {
            std::fprintf(stderr,"Invalid layer dimensions %dx%d (scale %d)\n",nextW,nextH,nextScale);
            failed=true;
            return;
        }
        if(w==nextW && h==nextH && bufferScale==nextScale && storm) return;
        w=nextW;h=nextH;bufferScale=nextScale;dirty=true;blank=false;
        for(auto& b:buffers) b.reset();
        if(wl_surface_get_version(surface)>=WL_SURFACE_SET_BUFFER_SCALE_SINCE_VERSION)
            wl_surface_set_buffer_scale(surface,bufferScale);
        if(storm) {
            storm->resize(double(pw),double(ph),double(bufferScale));
        } else {
            storm=std::make_unique<snow::Storm>(
                double(pw),double(ph),double(bufferScale),
                unsigned(Clock::now().time_since_epoch().count())+id);
        }
        std::fprintf(stderr,"Snowfall on %s (%dx%d logical, %dx scale)\n",name.c_str(),w,h,bufferScale);
    }
    void open(){
        surface=wl_compositor_create_surface(compositor);
        auto region=wl_compositor_create_region(compositor);
        wl_surface_set_input_region(surface,region);
        wl_region_destroy(region);
        layer=zwlr_layer_shell_v1_get_layer_surface(shell,surface,output,
            ZWLR_LAYER_SHELL_V1_LAYER_OVERLAY,"snowfall");
        static const zwlr_layer_surface_v1_listener listener{
            [](void* p,zwlr_layer_surface_v1* layer,uint32_t serial,uint32_t w,uint32_t h) {
                zwlr_layer_surface_v1_ack_configure(layer,serial);
                auto& s=*static_cast<Screen*>(p);
                if(!w||!h||w>32768||h>32768||uint64_t(w)*h>100000000) {
                    std::fprintf(stderr,"Invalid layer dimensions %ux%u\n",w,h);
                    failed=true;
                    return;
                }
                s.reconfigure(int(w),int(h),s.outputScale);
            },
            [](void* p,zwlr_layer_surface_v1*){static_cast<Screen*>(p)->closed=true;}
        };
        zwlr_layer_surface_v1_add_listener(layer,&listener,this);
        zwlr_layer_surface_v1_set_anchor(layer,ZWLR_LAYER_SURFACE_V1_ANCHOR_TOP|
            ZWLR_LAYER_SURFACE_V1_ANCHOR_BOTTOM|ZWLR_LAYER_SURFACE_V1_ANCHOR_LEFT|ZWLR_LAYER_SURFACE_V1_ANCHOR_RIGHT);
        zwlr_layer_surface_v1_set_size(layer,0,0);
        zwlr_layer_surface_v1_set_exclusive_zone(layer,0);
        zwlr_layer_surface_v1_set_keyboard_interactivity(layer,ZWLR_LAYER_SURFACE_V1_KEYBOARD_INTERACTIVITY_NONE);
        wl_surface_commit(surface);
    }
    void draw(double dt,bool refresh) {
        if(closed) return;
        if(storm && outputScale!=bufferScale && w>0 && h>0) reconfigure(w,h,outputScale);
        if(!storm) return;
        if(dirty||refresh) {
            snow::Layout l;
            try { l=hypr::layout(snapshot,name,w,h); }
            catch(const std::exception&) { /* Ignore an incomplete compositor update. */ }
            covered=l.hidden;
            if(prefs.ledges) {
                for(auto& p:l.ledges) {
                    p.left*=bufferScale;p.right*=bufferScale;
                    p.y*=bufferScale;p.origin*=bufferScale;
                }
                storm->setRoofs(l.ledges);
            } else {
                storm->setRoofs({});
            }
            dirty=false;
        }
        // A transparent frame keeps the layer configured for a later resume.
        bool hide=paused||covered;
        if(hide && blank) return;
        const int pw=w*bufferScale, ph=h*bufferScale;
        for(auto& b:buffers) {
            if(!b) {
                b=std::make_unique<Buffer>();
                if(!b->create(pw,ph)) {perror("Snowfall shared buffer"); failed=true;return;}
            }
            if(b->busy) continue;
            snow::Canvas canvas{pw,ph,b->data};
            if(hide) canvas.clear();
            else {storm->step(dt,prefs);canvas.draw(*storm,prefs);}
            blank=hide;b->busy=true;
            wl_surface_attach(surface,b->handle,0,0);
            wl_surface_damage(surface,0,0,w,h);
            wl_surface_commit(surface);
            break;
        }
    }
};
std::vector<std::unique_ptr<Screen>> screens;

void global(void*,wl_registry* r,uint32_t id,const char* interface,uint32_t v) {
    auto bind=[&](auto& type,unsigned version){
        return wl_registry_bind(r,id,&type,std::min(v,version));
    };
    if(!strcmp(interface,"wl_compositor")) compositor=(wl_compositor*)bind(wl_compositor_interface,4);
    else if(!strcmp(interface,"wl_shm")) shm=(wl_shm*)bind(wl_shm_interface,1);
    else if(!strcmp(interface,"zwlr_layer_shell_v1"))
        shell=(zwlr_layer_shell_v1*)bind(zwlr_layer_shell_v1_interface,4);
    else if(!strcmp(interface,"wl_output")) {
        auto s=std::make_unique<Screen>();
        s->id=id;
        s->output=(wl_output*)bind(wl_output_interface,4);
        static const wl_output_listener listener{
            [](void*,wl_output*,int32_t,int32_t,int32_t,int32_t,int32_t,const char*,const char*,int32_t){},
            [](void*,wl_output*,uint32_t,int32_t,int32_t,int32_t){},
            [](void*,wl_output*){},
            [](void* p,wl_output*,int32_t factor){
                auto& s=*static_cast<Screen*>(p);s.outputScale=std::max(1,int(factor));s.dirty=true;
            },
            [](void* p,wl_output*,const char* name){
                auto& s=*static_cast<Screen*>(p);s.name=name?name:"";s.dirty=true;
            },
            [](void*,wl_output*,const char*){}
        };
        wl_output_add_listener(s->output,&listener,s.get());
        screens.push_back(std::move(s));
    }
}
void removed(void*,wl_registry*,uint32_t id) {
    for(auto& s:screens) if(s->id==id) s->closed=true;
}

void command(const std::string& c) {
    if(c=="quit") {stopping=1;return;}
    if(c=="pause"||c=="resume") {paused=c=="pause";return;}
    if(c=="clear"||c=="santa"||c=="party") {
        for(auto& s:screens) if(s->storm) {
            if(c=="clear") s->storm->clear();
            else if(c=="party") s->storm->paradeNow();
            else s->storm->sendSleigh();
        }
        if(c=="clear") return;
        paused=false;
        if(c=="party") prefs.characters=true;
        else prefs.sleigh=true;
    } else if(c=="tricks") prefs.tricks=!prefs.tricks;
    else if(c=="characters") prefs.characters=!prefs.characters;
    else if(c=="potato") prefs.potato=!prefs.potato;
    else if(c=="garland") prefs.greenery=!prefs.greenery;
    else if(c=="lights") prefs.setLights(prefs.lights==1?0:1);
    else if(c=="sleigh") prefs.sleigh=!prefs.sleigh;
    else if(c=="ledges") prefs.ledges=!prefs.ledges;
    else if(!prefs.select(c)) return;
    for(auto& s:screens) s->dirty=true;
    if(!settings.empty()) {
        std::filesystem::create_directories(std::filesystem::path(settings).parent_path());
        std::ofstream(settings)<<prefs.pack()<<'\n';
    }
}

int run(int control) {
    display=wl_display_connect(nullptr);
    if(!display) {std::fprintf(stderr,"Open a terminal inside a Wayland session.\n");return 1;}
    auto reg=wl_display_get_registry(display);
    static const wl_registry_listener registry{global,removed};
    wl_registry_add_listener(reg,&registry,nullptr);
    if(wl_display_roundtrip(display)<0||!compositor||!shm||!shell||
       wl_display_roundtrip(display)<0) {
        std::fprintf(stderr,"Snowfall needs a Wayland compositor with layer-shell support, such as Hyprland.\n");
        return 1;
    }
    // No synchronous children. Let Linux reap the background update helper.
    std::signal(SIGCHLD,SIG_IGN);
    auto last=Clock::now(),next=last,scanAt=last,updateAt=last;
    while(!stopping && !failed) {
        screens.erase(std::remove_if(screens.begin(),screens.end(),[](auto& s){return s->closed;}),screens.end());
        for(auto& s:screens) if(!s->layer) s->open();
        auto now=Clock::now();
        if(now>=next) {
            bool refresh=!paused && !hyprSocket.empty() && now>=scanAt;
            if(refresh) {scan();scanAt=now+350ms;}
            for(auto& s:screens) s->draw(duration<double>(now-last).count(),refresh);
            last=now;next=now+(paused?250ms:milliseconds(prefs.frameMs()));
        }
        if(!failed && now>=updateAt) {
            snow::updates::check(settings);
            updateAt=now+24h;
        }
        while(wl_display_prepare_read(display)!=0) {
            if(wl_display_dispatch_pending(display)<0) {failed=true;break;}
        }
        if(failed) break;
        pollfd fds[]={{wl_display_get_fd(display),POLLIN,0},{control,POLLIN,0}};
        if(wl_display_flush(display)<0) {
            if(errno!=EAGAIN) {wl_display_cancel_read(display);failed=true;break;}
            fds[0].events|=POLLOUT;
        }
        bool idle=paused && std::all_of(screens.begin(),screens.end(),[](const auto& s){return s->blank;});
        auto wake=idle?updateAt:std::min(next,updateAt);
        int ms=std::max(0,int(ceil<milliseconds>(wake-Clock::now()).count()));
        if(poll(fds,2,ms)<0) {
            wl_display_cancel_read(display);
            if(errno==EINTR) continue;
            failed=true;break;
        }
        if(fds[0].revents&(POLLHUP|POLLERR|POLLNVAL)) {wl_display_cancel_read(display);failed=true;break;}
        if(fds[0].revents&POLLIN) {
            if(wl_display_read_events(display)<0 || wl_display_dispatch_pending(display)<0) {
                failed=true;break;
            }
            if(paused) next=Clock::now();
        } else {
            wl_display_cancel_read(display);
        }
        if(fds[1].revents&POLLIN) {
            char text[64];
            auto n=recv(control,text,sizeof text,0);
            if(n>0) command(std::string(text,n));
            next=scanAt=Clock::now();
        }
    }
    screens.clear();
    zwlr_layer_shell_v1_destroy(shell);
    wl_shm_destroy(shm);
    wl_compositor_destroy(compositor);
    wl_registry_destroy(reg);
    wl_display_flush(display);
    wl_display_disconnect(display);
    return failed?1:0;
}
}

int main(int argc,char** argv) try {
    if(argc==2&&!strcmp(argv[1],"--edition")) {
        std::puts("snowfall-client:standard");
        return 0;
    }
    umask(0077);
    std::string runtime=env("XDG_RUNTIME_DIR"),config=env("XDG_CONFIG_HOME");
    if(runtime.empty()) {std::fprintf(stderr,"Run inside your Linux desktop session.\n");return 1;}
    if(config.empty()&&!env("HOME").empty()) config=env("HOME")+"/.config";
    if(!config.empty()) settings=config+"/snowfall/settings";
    std::string path=runtime+"/snowfall.sock";
    auto addr=address(path);
    Fd control{socket(AF_UNIX,SOCK_DGRAM|SOCK_CLOEXEC|SOCK_NONBLOCK,0)};
    if(argc==2 && strcmp(argv[1],"run")) {
        if(connect(control.fd,(sockaddr*)&addr,sizeof addr)<0) return 1;
        if(!strcmp(argv[1],"status")) return 0;
        return send(control.fd,argv[1],strlen(argv[1]),MSG_NOSIGNAL)<0;
    }
    Fd lock{open((path+".lock").c_str(),O_CREAT|O_CLOEXEC|O_RDWR,0600)};
    if(lock.fd<0 || flock(lock.fd,LOCK_EX|LOCK_NB)<0) {
        std::fprintf(stderr,"Cannot lock Snowfall. Is it already running?\n");return 1;
    }
    unlink(path.c_str());
    if(bind(control.fd,(sockaddr*)&addr,sizeof addr)<0) {perror("Snowfall control");return 1;}
    auto signature=env("HYPRLAND_INSTANCE_SIGNATURE");
    if(!signature.empty()) hyprSocket=runtime+"/hypr/"+signature+"/.socket.sock";
    int saved;
    if(std::ifstream(settings)>>saved) prefs=snow::Options::unpack(saved);
    for(int sig:{SIGTERM,SIGINT}) std::signal(sig,[](int){stopping=1;});
    int result=run(control.fd);
    unlink(path.c_str());
    return result;
} catch(const std::exception& ex) {
    std::fprintf(stderr,"Snowfall: %s\n",ex.what());return 1;
}
