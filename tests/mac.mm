// Run the UI loop briefly without sending clicks or keys to other apps.
#define main productMain
#include "../src/mac.mm"
#undef main
#include <cassert>

@interface Harness : SnowApp {
    NSString *scratch,*suite;
    NSUserDefaults *isolated;
    int launches;
}
@end
@implementation Harness
-(NSString *)updateDirectory {return scratch;}
-(NSUserDefaults *)preferences {return isolated;}
-(void)launchUpdater {++launches;} // Record requests without launching a process or contacting GitHub.
-(void)applicationDidFinishLaunching:(NSNotification *)note {
    suite=[@"SnowfallTest-" stringByAppendingString:NSUUID.UUID.UUIDString];
    isolated=[[NSUserDefaults alloc] initWithSuiteName:suite];
    scratch=[NSTemporaryDirectory() stringByAppendingPathComponent:suite];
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
        IOSurfaceRef s=v.surface;
        assert(s && (__bridge IOSurfaceRef)v.layer.contents==s && v.layer.contentsGravity==kCAGravityResize);
        IOSurfaceLock(s,kIOSurfaceLockReadOnly,nullptr);
        int w=int(v->storm->width),h=int(v->storm->height);
        assert(int(IOSurfaceGetWidth(s))==w && int(IOSurfaceGetHeight(s))==h && IOSurfaceGetBytesPerRow(s)%16==0);
        Color *bottom=(Color *)((char *)IOSurfaceGetBaseAddress(s)+(h-1)*IOSurfaceGetBytesPerRow(s));
        assert((bottom[w/2]>>24)>127);
        IOSurfaceUnlock(s,kIOSurfaceLockReadOnly,nullptr);
    }
    NSMenu *menu=status.menu;
    auto click=[&](int tag){[menu performActionForItemAtIndex:[menu indexOfItemWithTag:tag]];};
    auto choose=[&](int tag,int n){
        NSMenu *sub=[menu itemWithTag:tag].submenu;
        assert(sub && sub.numberOfItems==(tag==SnowMenu?weatherCount:lightCount));
        [sub performActionForItemAtIndex:n];
        assert([sub itemAtIndex:n].state==NSControlStateValueOn);
    };
    NSMenuItem *item=[menu itemWithTag:AutoUpdates];
    assert(item && item.state==NSControlStateValueOn && launches==1);
    assert(updateTimer.valid && updateTimer.timeInterval==86400);
    click(AutoUpdates);
    assert(item.state==NSControlStateValueOff && !updates::enabled(scratch));
    [updateTimer fire];
    assert(launches==1);
    click(AutoUpdates);
    assert(item.state==NSControlStateValueOn && launches==2 && updates::enabled(scratch));
    [updateTimer fire];
    assert(launches==3);
    NSString *marker=[scratch stringByAppendingPathComponent:@"updates-disabled"];
    assert(symlink("missing",marker.fileSystemRepresentation)==0);
    assert(!updates::enabled(scratch) && !updates::setEnabled(scratch,true));
    assert(unlink(marker.fileSystemRepresentation)==0);
    assert([@"keep" writeToFile:marker atomically:YES encoding:NSUTF8StringEncoding error:nil]);
    assert(!updates::enabled(scratch) && !updates::setEnabled(scratch,true));
    assert(unlink(marker.fileSystemRepresentation)==0);
    assert(rmdir(scratch.fileSystemRepresentation)==0);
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
    int saved=int([isolated integerForKey:@"settings"]);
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
    [isolated removePersistentDomainForName:suite];
    puts("PASS Mac automatic update timer and opt-out, panel, light show menu, animation, bottom edge, pause, resume, clear and sleigh");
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
