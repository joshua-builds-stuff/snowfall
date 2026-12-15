// Run the UI loop briefly without sending clicks or keys to other apps.
#define main productMain
#include "../src/mac.mm"
#undef main
#include <cassert>

@interface Harness : SnowApp
@end
@implementation Harness
-(void)applicationDidFinishLaunching:(NSNotification *)note {
    [super applicationDidFinishLaunching:note];
    [self performSelector:@selector(verify) withObject:nil afterDelay:.4];
}
-(void)verify {
    assert(status.button.image && panels.count && panels.count==NSScreen.screens.count);
    for(SnowPanel *p in panels){
        SnowView *v=(SnowView *)p.contentView;
        assert(!p.canBecomeKeyWindow && p.ignoresMouseEvents && !p.opaque);
        assert(p.visible || v->covered);
        if(!v->covered)assert(v->storm->time>.01);
        v->storm->age=80;
        [v update:.033 preferences:prefs];
        NSBitmapImageRep *rep=[v bitmapImageRepForCachingDisplayInRect:v.bounds];
        [v cacheDisplayInRect:v.bounds toBitmapImageRep:rep];
        Color *buf=(Color *)CGBitmapContextGetData(v->bitmap);
        int w=int(v->storm->width),h=int(v->storm->height);
        assert(buf[(h-1)*w+w/2]>>24);
        assert([rep colorAtX:rep.pixelsWide/2 y:rep.pixelsHigh-1].alphaComponent>.5);
    }
    NSMenu *menu=status.menu;
    auto click=[&](int tag){[menu performActionForItemAtIndex:[menu indexOfItemWithTag:tag]];};
    NSMenuItem *show=[menu itemWithTag:LightShow];
    assert([show.title isEqualToString:@"Christmas light show"]);
    bool original=prefs.lightShow;
    if(!prefs.greenery) click(Garland);
    assert(show.enabled);
    click(LightShow);
    assert(prefs.lightShow!=original && (show.state==NSControlStateValueOn)==prefs.lightShow);
    int saved=int([NSUserDefaults.standardUserDefaults integerForKey:@"settings"]);
    assert(Options::unpack(saved).lightShow==prefs.lightShow);
    click(LightShow);assert(prefs.lightShow==original);
    click(Garland);assert(!show.enabled);
    click(Garland);assert(show.enabled);
    click(Pause);assert(paused);
    for(SnowPanel *p in panels)assert(!p.visible);
    click(Pause);assert(!paused);
    click(Clear);
    for(SnowPanel *p in panels)assert(((SnowView *)p.contentView)->storm->age<1);
    click(Fly);
    for(SnowPanel *p in panels)assert(((SnowView *)p.contentView)->storm->flight()<.1);
    puts("PASS Mac panel, light show menu, animation, bottom edge, pause, resume, clear and sleigh");
    fflush(stdout);
    click(Quit);
}
@end
int main(){
    @autoreleasepool {
        [NSApplication sharedApplication];
        [NSApp setActivationPolicy:NSApplicationActivationPolicyAccessory];
        Harness * __attribute__((objc_precise_lifetime)) app=[Harness new];
        NSApp.delegate=app;
        [NSApp run];
    }
    return 0;
}
