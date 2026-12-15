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
    auto choose=[&](int tag,int n){
        NSMenu *sub=[menu itemWithTag:tag].submenu;
        assert(sub && sub.numberOfItems==(tag==SnowMenu?weatherCount:lightCount));
        [sub performActionForItemAtIndex:n];
        assert([sub itemAtIndex:n].state==NSControlStateValueOn);
    };
    if(prefs.greenery) click(Garland);
    for(int i=0;i<lightCount;++i) {
        choose(LightsMenu,i);
        assert(prefs.greenery && prefs.lights==i);
    }
    for(int i=0;i<weatherCount;++i) {
        choose(SnowMenu,i);
        assert(prefs.intensity==i);
    }
    click(Potato);
    assert(std::abs(timer.timeInterval-prefs.frameMs()/1000.)<.00001);
    assert(std::abs(timer.tolerance-.004)<.0001);
    click(Tricks);
    click(Characters);
    click(Pause);assert(paused);
    click(Parade);
    assert(!paused && prefs.characters);
    int saved=int([NSUserDefaults.standardUserDefaults integerForKey:@"settings"]);
    assert(Options::unpack(saved).pack()==prefs.pack());
    click(Pause);assert(paused);
    for(SnowPanel *p in panels)assert(!p.visible);
    click(Pause);assert(!paused);
    SnowPanel *first=panels.firstObject;
    double ageBefore=((SnowView *)first.contentView)->storm->age;
    [self rebuild];
    assert(panels.firstObject==first && ((SnowView *)panels.firstObject.contentView)->storm->age>=ageBefore);
    click(Clear);
    for(SnowPanel *p in panels)assert(((SnowView *)p.contentView)->storm->age<1);
    click(Pause);assert(paused);
    click(Fly);assert(!paused && prefs.sleigh);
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
