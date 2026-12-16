// Exercise the native controls against hidden surfaces in the build session.
// Redirect settings to a temporary test key, leaving normal preferences alone.
#include "../src/windows.cpp"
#include <cassert>
#include <cstdio>
int main(){
    instance=GetModuleHandleW(nullptr);
    WNDCLASSW wc{};wc.hInstance=instance;wc.lpfnWndProc=surface;wc.lpszClassName=overlayClass;
    assert(RegisterClassW(&wc));
    wc.lpfnWndProc=control;wc.lpszClassName=ownerClass;
    assert(RegisterClassW(&wc));
    owner=CreateWindowW(ownerClass,L"",WS_POPUP,0,0,0,0,nullptr,nullptr,instance,nullptr);
    assert(owner);
    HKEY scratch=nullptr;
    auto name=L"Software\\SnowfallTest-"+std::to_wstring(GetCurrentProcessId());
    DWORD created;
    assert(RegCreateKeyExW(HKEY_CURRENT_USER,name.c_str(),0,nullptr,REG_OPTION_NON_VOLATILE,
        KEY_ALL_ACCESS,nullptr,&scratch,&created)==ERROR_SUCCESS && created==REG_CREATED_NEW_KEY);
    assert(RegOverridePredefKey(HKEY_CURRENT_USER,scratch)==ERROR_SUCCESS);
    for(auto area:{RECT{-1280,0,0,720},RECT{0,0,1920,1080}}){
        auto d=std::make_unique<Display>();
        assert(d->create(area,area,22));
        auto style=GetWindowLongPtrW(d->window,GWL_EXSTYLE);
        DWORD needed=WS_EX_TRANSPARENT|WS_EX_NOACTIVATE|WS_EX_TOOLWINDOW|WS_EX_LAYERED;
        assert((style&needed)==needed);
        assert(SendMessageW(d->window,WM_MOUSEACTIVATE,0,0)==MA_NOACTIVATE);
        d->storm->age=55;
        assert(d->render(.033,false));
        displays.push_back(std::move(d));
    }
    command(Pause);assert(paused);
    command(Pause);assert(!paused);
    for(int i=0;i<lightCount;++i) { command(LightsBase+i);assert(prefs.lights==i && prefs.greenery); }
    for(int i=0;i<weatherCount;++i) { command(WeatherBase+i);assert(prefs.intensity==i); }
    command(Potato);command(Tricks);command(Characters);
    assert(prefs.potato && !prefs.tricks && !prefs.characters);
    command(Pause);assert(paused);
    command(Potato);assert(paused && !prefs.potato);
    command(Potato);assert(paused && prefs.potato);
    command(Parade);assert(!paused && prefs.characters);
    command(Clear);command(WeatherBase+2);command(Roofs);command(Garland);command(Sleigh);
    assert(!prefs.ledges && !prefs.greenery && !prefs.sleigh && prefs.intensity==2);
    command(Pause);assert(paused);
    command(Fly);assert(!paused && prefs.sleigh);
    for(auto& d:displays){
        assert(d->storm->age==0 && d->storm->flight()==0);
        assert(!IsWindowVisible(d->window));
        assert(d->render(.033,false));
    }
    refresh=false;
    SendMessageW(owner,WM_POWERBROADCAST,PBT_APMPOWERSTATUSCHANGE,0);assert(!refresh);
    SendMessageW(owner,WM_SETTINGCHANGE,0,0);assert(!refresh);
    SendMessageW(owner,WM_POWERBROADCAST,PBT_APMRESUMEAUTOMATIC,0);assert(refresh);
    refresh=false;
    SendMessageW(owner,WM_POWERBROADCAST,PBT_APMRESUMESUSPEND,0);assert(refresh);
    refresh=false;
    SendMessageW(owner,WM_SETTINGCHANGE,SPI_SETWORKAREA,0);assert(refresh);
    refresh=false;
    DWORD value=0,n=sizeof value;
    assert(RegGetValueW(HKEY_CURRENT_USER,key,L"Settings",RRF_RT_REG_DWORD,nullptr,&value,&n)==ERROR_SUCCESS);
    assert(int(value)==prefs.pack() && Options::unpack(int(value)).lights==lightCount-1);
    assert(RegOverridePredefKey(HKEY_CURRENT_USER,nullptr)==ERROR_SUCCESS);
    RegCloseKey(scratch);
    assert(RegDeleteTreeW(HKEY_CURRENT_USER,name.c_str())==ERROR_SUCCESS);
    command(Quit);
    assert(displays.empty()&&!IsWindow(owner));
    puts("PASS Windows two hidden surfaces, styles, no activation, controls, light show preferences and quit");
}
