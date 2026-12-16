#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#define UNICODE
#define _UNICODE
#include <windows.h>
#include <dwmapi.h>
#include <shellapi.h>
#include <memory>
#include <chrono>
#include <string>
#include "paint.hpp"
#include "windows_updates.hpp"
using namespace snow;
using Clock=std::chrono::steady_clock;
namespace {
constexpr wchar_t overlayClass[]=L"Snowfall.Surface", ownerClass[]=L"Snowfall.Control";
constexpr wchar_t key[]=L"Software\\Snowfall";
constexpr UINT trayEvent=WM_APP+10;
enum Action { Pause=1, Clear, SnowMenu, Roofs, Garland, LightsMenu, Sleigh, Tricks, Fly,
              Characters, Parade, Potato, AutoUpdates, Quit, WeatherBase=100, LightsBase=200 };
HINSTANCE instance;
HWND owner;
NOTIFYICONDATAW tray{};
UINT explorerStarted;
bool paused=false,refresh=true;
Options prefs;
Clock::time_point lastFrame,lastScan;
Rect rect(RECT r){return {double(r.left),double(r.top),double(r.right),double(r.bottom)};}
struct Display {
    RECT screen,work;
    HWND window=nullptr;
    HDC dc=nullptr;
    HBITMAP bitmap=nullptr;
    HGDIOBJ old=nullptr;
    Canvas canvas{};
    std::unique_ptr<Storm> storm;
    bool hidden=true;
    ~Display(){
        if(old) SelectObject(dc,old);
        if(bitmap) DeleteObject(bitmap);
        if(dc) DeleteDC(dc);
        if(window) DestroyWindow(window);
    }
    bool create(RECT bounds,RECT area,unsigned seed){
        screen=bounds; work=area;
        int w=area.right-area.left,h=area.bottom-area.top;
        if(w<1||h<1) return false;
        window=CreateWindowExW(WS_EX_TOPMOST|WS_EX_LAYERED|WS_EX_TRANSPARENT|WS_EX_NOACTIVATE|WS_EX_TOOLWINDOW,
            overlayClass,L"",WS_POPUP,area.left,area.top,w,h,nullptr,nullptr,instance,nullptr);
        if(!window) return false;
        dc=CreateCompatibleDC(nullptr);
        if(!dc) return false;
        BITMAPINFO info{};
        info.bmiHeader.biSize=sizeof(BITMAPINFOHEADER);
        info.bmiHeader.biWidth=w; info.bmiHeader.biHeight=-h;
        info.bmiHeader.biPlanes=1; info.bmiHeader.biBitCount=32;
        void* data=nullptr;
        bitmap=CreateDIBSection(dc,&info,DIB_RGB_COLORS,&data,nullptr,0);
        if(!bitmap || !data) return false;
        old=SelectObject(dc,bitmap);
        canvas={w,h,static_cast<Color*>(data)};
        double scale=GetDpiForWindow(window)/96.;
        storm=std::make_unique<Storm>(w,h,scale>0?scale:1,seed);
        return old!=nullptr;
    }
    void hide(){if(!hidden) ShowWindow(window,SW_HIDE);hidden=true;}
    bool render(double dt,bool show=true){
        storm->step(dt,prefs);
        canvas.draw(*storm,prefs);
        POINT pos{work.left,work.top},origin{};
        SIZE size{canvas.w,canvas.h};
        BLENDFUNCTION blend{AC_SRC_OVER,0,255,AC_SRC_ALPHA};
        if(!UpdateLayeredWindow(window,nullptr,&pos,&size,dc,&origin,0,&blend,ULW_ALPHA)) return false;
        if(hidden && show) {
            SetWindowPos(window,HWND_TOPMOST,0,0,0,0,SWP_NOMOVE|SWP_NOSIZE|SWP_NOACTIVATE|SWP_SHOWWINDOW);
            hidden=false;
        }
        return true;
    }
    bool covered=false;
};
bool sameRect(RECT a,RECT b){return a.left==b.left&&a.top==b.top&&a.right==b.right&&a.bottom==b.bottom;}
struct MonitorRect{RECT screen,work;};
std::vector<std::unique_ptr<Display>> displays;
BOOL CALLBACK collectMonitor(HMONITOR monitor,HDC,LPRECT,LPARAM context){
    MONITORINFO mi{}; mi.cbSize=sizeof(mi);
    if(GetMonitorInfoW(monitor,&mi))
        reinterpret_cast<std::vector<MonitorRect>*>(context)->push_back({mi.rcMonitor,mi.rcWork});
    return TRUE;
}
BOOL CALLBACK collect(HWND hwnd,LPARAM context){
    if(!IsWindowVisible(hwnd)||IsIconic(hwnd)||hwnd==GetShellWindow()) return TRUE;
    DWORD pid=0; GetWindowThreadProcessId(hwnd,&pid);
    if(pid==GetCurrentProcessId()) return TRUE;
    auto style=GetWindowLongPtrW(hwnd,GWL_EXSTYLE);
    if(style&(WS_EX_TOOLWINDOW|WS_EX_NOACTIVATE|WS_EX_TRANSPARENT)) return TRUE;
    if(style&WS_EX_LAYERED){
        BYTE alpha=255; DWORD flags=0;
        if(GetLayeredWindowAttributes(hwnd,nullptr,&alpha,&flags)&&(flags&LWA_ALPHA)&&alpha<8) return TRUE;
    }
    wchar_t name[128]{};
    GetClassNameW(hwnd,name,128);
    if(!wcscmp(name,L"Progman")||!wcscmp(name,L"WorkerW")||!wcscmp(name,L"Shell_TrayWnd")||
       !wcscmp(name,L"Shell_SecondaryTrayWnd")||!wcscmp(name,L"#32768")) return TRUE;
    DWORD cloaked=0;
    if(SUCCEEDED(DwmGetWindowAttribute(hwnd,DWMWA_CLOAKED,&cloaked,sizeof cloaked)) && cloaked) return TRUE;
    RECT r{};
    if(FAILED(DwmGetWindowAttribute(hwnd,DWMWA_EXTENDED_FRAME_BOUNDS,&r,sizeof r))&&!GetWindowRect(hwnd,&r)) return TRUE;
    bool normalMax=IsZoomed(hwnd)&&(GetWindowLongPtrW(hwnd,GWL_STYLE)&WS_CAPTION)==WS_CAPTION;
    reinterpret_cast<std::vector<Window>*>(context)->push_back({reinterpret_cast<Id>(hwnd),rect(r),normalMax});
    return TRUE;
}
void tick(){
    auto now=Clock::now();
    auto dt=std::chrono::duration<double>(now-lastFrame).count();
    lastFrame=now;
    if(paused) return;
    if(refresh){
        std::vector<MonitorRect> monitors;
        EnumDisplayMonitors(nullptr,nullptr,collectMonitor,reinterpret_cast<LPARAM>(&monitors));
        std::vector<std::unique_ptr<Display>> next;
        for(size_t i=0;i<monitors.size();++i){
            const auto& m=monitors[i];
            std::unique_ptr<Display> found;
            for(auto& d:displays){
                if(!d||!sameRect(d->screen,m.screen)||!sameRect(d->work,m.work)) continue;
                double s=GetDpiForWindow(d->window)/96.;
                if(std::abs(d->storm->scale-(s>0?s:1.))<.01){found=std::move(d);break;}
            }
            if(!found){
                auto d=std::make_unique<Display>();
                if(d->create(m.screen,m.work,unsigned(GetTickCount64()+i*677))) found=std::move(d);
            }
            if(found) next.push_back(std::move(found));
        }
        displays.swap(next);
        refresh=false; lastScan={};
    }
    if(now-lastScan>=std::chrono::milliseconds(140)){
        lastScan=now;
        std::vector<Window> windows;
        EnumWindows(collect,reinterpret_cast<LPARAM>(&windows));
        for(auto& d:displays){
            auto l=layout(rect(d->screen),rect(d->work),windows,d->storm->scale);
            d->covered=l.hidden;
            d->storm->setRoofs(prefs.ledges?l.ledges:std::vector<Ledge>{});
        }
    }
    for(auto& d:displays) {
        if(d->covered) d->hide();
        else if(!d->render(dt)) {d->hide(); d->screen={}; refresh=true;}
    }
}
void command(UINT id){
    auto resume=[&]{
        if(!paused) return;
        paused=false; lastScan={}; lastFrame=Clock::now();
        SetTimer(owner,1,prefs.frameMs(),nullptr);
    };
    if(id>=WeatherBase && id<WeatherBase+weatherCount) prefs.intensity=int(id-WeatherBase);
    else if(id>=LightsBase && id<LightsBase+lightCount) prefs.setLights(int(id-LightsBase));
    else switch(id){
        case AutoUpdates:{
            bool on=!updates::enabled();
            if(!updates::setEnabled(on))MessageBeep(MB_ICONWARNING);
            else if(on)updates::check();
            return;
        }
        case Quit: DestroyWindow(owner);return;
        case Pause:
            paused=!paused;
            if(paused){
                for(auto& d:displays) d->hide();
                KillTimer(owner,1);
            }else{
                lastScan={};lastFrame=Clock::now();
                SetTimer(owner,1,prefs.frameMs(),nullptr);
            }
            break;
        case Clear: for(auto& d:displays)d->storm->clear();break;
        case Roofs: prefs.ledges=!prefs.ledges; lastScan={};break;
        case Garland: prefs.greenery=!prefs.greenery;break;
        case Tricks:prefs.tricks=!prefs.tricks;break;
        case Characters:prefs.characters=!prefs.characters;break;
        case Parade:prefs.characters=true;resume();for(auto& d:displays)d->storm->paradeNow();break;
        case Potato:prefs.potato=!prefs.potato;if(!paused)SetTimer(owner,1,prefs.frameMs(),nullptr);break;
        case Sleigh: prefs.sleigh=!prefs.sleigh;break;
        case Fly: prefs.sleigh=true;resume();for(auto& d:displays)d->storm->sendSleigh();break;
        default:return;
    }
    DWORD value=prefs.pack();
    RegSetKeyValueW(HKEY_CURRENT_USER,key,L"Settings",REG_DWORD,&value,sizeof value);
}
void menu(){
    HMENU m=CreatePopupMenu();
    auto add=[&](UINT id,LPCWSTR label,bool checked=false){
        AppendMenuW(m,MF_STRING|(checked?MF_CHECKED:0),id,label);
    };
    auto sep=[&](){AppendMenuW(m,MF_SEPARATOR,0,nullptr);};
    add(Pause,paused?L"Resume snowfall":L"Pause and hide");add(Clear,L"Clear snow");
    auto choices=[&](LPCWSTR title,UINT base,const Mode* modes,int count,int selected) {
        HMENU sub=CreatePopupMenu();
        for(int i=0;i<count;++i) {
            const char* a=modes[i].label;
            std::wstring label(a,a+std::strlen(a));
            AppendMenuW(sub,MF_STRING,base+i,label.c_str());
        }
        CheckMenuRadioItem(sub,base,base+count-1,base+selected,MF_BYCOMMAND);
        AppendMenuW(m,MF_POPUP,reinterpret_cast<UINT_PTR>(sub),title);
    };
    sep();choices(L"Snow style",WeatherBase,weatherModes,weatherCount,prefs.intensity);
    add(Roofs,L"Snow on window tops",prefs.ledges);
    sep();add(Garland,L"Evergreens and lights",prefs.greenery);
    choices(L"Light mode",LightsBase,lightModes,lightCount,prefs.lights);
    sep();add(Sleigh,L"Occasional sleigh",prefs.sleigh);
    add(Tricks,L"Santa tricks",prefs.tricks);
    add(Fly,L"Send Santa now");
    sep();add(Characters,L"Winter characters",prefs.characters);
    add(Parade,L"Dance party now");
    sep();add(Potato,L"Potato mode",prefs.potato);
    add(AutoUpdates,L"Automatic updates",updates::enabled());
    sep();add(Quit,L"Quit Snowfall");
    POINT p{};GetCursorPos(&p);SetForegroundWindow(owner);
    UINT id=TrackPopupMenu(m,TPM_RETURNCMD|TPM_RIGHTBUTTON,p.x,p.y,0,owner,nullptr);
    PostMessageW(owner,WM_NULL,0,0); DestroyMenu(m);command(id);
}
LRESULT CALLBACK surface(HWND h,UINT msg,WPARAM w,LPARAM l){
    if(msg==WM_NCHITTEST)return HTTRANSPARENT;
    if(msg==WM_MOUSEACTIVATE)return MA_NOACTIVATE;
    if(msg==WM_DPICHANGED) refresh=true;
    return DefWindowProcW(h,msg,w,l);
}
LRESULT CALLBACK control(HWND h,UINT msg,WPARAM w,LPARAM l){
    if(msg==explorerStarted && explorerStarted){Shell_NotifyIconW(NIM_ADD,&tray);return 0;}
    switch(msg){
        case trayEvent: if(l==WM_LBUTTONUP||l==WM_RBUTTONUP)menu();return 0;
        case WM_TIMER:
            if(w==updates::timer)updates::check();
            else if(w==1)tick();
            return 0;
        case WM_DISPLAYCHANGE:refresh=true;break;
        case WM_SETTINGCHANGE:if(w==SPI_SETWORKAREA)refresh=true;break;
        case WM_POWERBROADCAST:if(w==PBT_APMRESUMEAUTOMATIC||w==PBT_APMRESUMESUSPEND)refresh=true;break;
        case WM_DESTROY:
            KillTimer(h,1); KillTimer(h,updates::timer); Shell_NotifyIconW(NIM_DELETE,&tray);displays.clear(); PostQuitMessage(0);return 0;
    }
    return DefWindowProcW(h,msg,w,l);
}
}
int WINAPI wWinMain(HINSTANCE app,HINSTANCE,PWSTR,int){
    instance=app;
    SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
    WNDCLASSW wc{};wc.hInstance=app;wc.lpfnWndProc=surface;wc.lpszClassName=overlayClass;
    if(!RegisterClassW(&wc)) return 1;
    int count=0;
    auto argv=CommandLineToArgvW(GetCommandLineW(),&count);
    bool testing=argv && count==2 && !wcscmp(argv[1],L"--self-test");
    if(argv) LocalFree(argv);
    if(testing){
        Display d;
        RECT area{0,0,640,360};
        if(!d.create(area,area,1)) return 2;
        d.storm->age=60;
        for(int i=0;i<12;i++)if(!d.render(.033,false))return 3;
        return !d.canvas.pixels[359*640] || IsWindowVisible(d.window) ||
            SendMessageW(d.window,WM_NCHITTEST,0,0)!=HTTRANSPARENT ? 4 : 0;
    }
    HANDLE guard=CreateMutexW(nullptr,FALSE,L"Local\\Snowfall.Desktop.1");
    if(!guard||GetLastError()==ERROR_ALREADY_EXISTS)return 0;
    wc.lpfnWndProc=control;wc.lpszClassName=ownerClass;
    if(!RegisterClassW(&wc))return 5;
    owner=CreateWindowW(ownerClass,L"Snowfall",WS_POPUP,0,0,0,0,nullptr,nullptr,app,nullptr);
    if(!owner)return 6;
    DWORD value=0,size=sizeof value;
    if(RegGetValueW(HKEY_CURRENT_USER,key,L"Settings",RRF_RT_REG_DWORD,nullptr,&value,&size)==ERROR_SUCCESS)
        prefs=Options::unpack(int(value));
    explorerStarted=RegisterWindowMessageW(L"TaskbarCreated");
    tray.cbSize=sizeof tray;tray.hWnd=owner;tray.uID=1;tray.uFlags=NIF_ICON|NIF_TIP|NIF_MESSAGE;
    tray.hIcon=LoadIconW(app,MAKEINTRESOURCEW(101));tray.uCallbackMessage=trayEvent;
    wcscpy_s(tray.szTip,L"Snowfall  |  Click for controls");
    if(!Shell_NotifyIconW(NIM_ADD,&tray)||!SetTimer(owner,1,prefs.frameMs(),nullptr)){
        DestroyWindow(owner);MessageBoxW(nullptr,L"Could not start the taskbar controls.",L"Snowfall",MB_ICONERROR);return 7;
    }
    tick();
    SetTimer(owner,updates::timer,updates::daily,nullptr);
    updates::check();
    MSG msg{};
    while(GetMessageW(&msg,nullptr,0,0)>0){ TranslateMessage(&msg);DispatchMessageW(&msg); }
    CloseHandle(guard);
    return 0;
}
