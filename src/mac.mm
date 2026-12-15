#import <Cocoa/Cocoa.h>
#include "icon.hpp"
#include <memory>
#include <chrono>

using namespace snow;
using Clock=std::chrono::steady_clock;
static NSImage *flakeIcon(int n,BOOL mono) {
    NSBitmapImageRep *rep=[[NSBitmapImageRep alloc] initWithBitmapDataPlanes:nullptr
        pixelsWide:n pixelsHigh:n bitsPerSample:8 samplesPerPixel:4 hasAlpha:YES isPlanar:NO
        colorSpaceName:NSDeviceRGBColorSpace bitmapFormat:(NSBitmapFormat)0
        bytesPerRow:n*4 bitsPerPixel:32];
    icon({n,n,(Color *)rep.bitmapData},mono);
    // NSBitmapImageRep encodes RGBA bytes. The compositor uses BGRA.
    for(int i=0;i<n*n;i++) std::swap(rep.bitmapData[4*i],rep.bitmapData[4*i+2]);
    NSImage *im=[[NSImage alloc] initWithSize:mono?NSMakeSize(18,18):NSMakeSize(n,n)];
    [im addRepresentation:rep];
    [im setTemplate:mono];
    return im;
}
static int makeIcons(){
    for(int n:{16,32,128,256,512}) for(int m:{1,2}){
        NSBitmapImageRep *rep=(NSBitmapImageRep *)[flakeIcon(n*m,NO) representations].firstObject;
        NSString *file=[NSString stringWithFormat:@"build/Snowfall.iconset/icon_%dx%d%@.png",n,n,m==2?@"@2x":@""];
        if(![[rep representationUsingType:NSBitmapImageFileTypePNG properties:@{}] writeToFile:file atomically:YES])return 1;
    }
    return 0;
}
static std::vector<Window> visibleWindows(){
    std::vector<Window> result;
    NSArray *records=CFBridgingRelease(CGWindowListCopyWindowInfo(
        kCGWindowListOptionOnScreenOnly|kCGWindowListExcludeDesktopElements,kCGNullWindowID));
    for(NSDictionary *info in records){
        if([info[(id)kCGWindowLayer] intValue]!=0 || [info[(id)kCGWindowAlpha] doubleValue]<.03 ||
           [info[(id)kCGWindowOwnerPID] intValue]==NSProcessInfo.processInfo.processIdentifier) continue;
        CGRect r;
        if(CGRectMakeWithDictionaryRepresentation((__bridge CFDictionaryRef)info[(id)kCGWindowBounds],&r))
            result.push_back({[info[(id)kCGWindowNumber] unsignedLongValue],
                {CGRectGetMinX(r),CGRectGetMinY(r),CGRectGetMaxX(r),CGRectGetMaxY(r)}});
    }
    return result;
}
static snow::Rect desktopRect(NSRect r){
    double top=NSMaxY(NSScreen.screens.firstObject.frame);
    return {NSMinX(r),top-NSMaxY(r),NSMaxX(r),top-NSMinY(r)};
}

@interface SnowPanel : NSPanel
@end
@implementation SnowPanel
-(BOOL)canBecomeKeyWindow {return NO;}
-(BOOL)canBecomeMainWindow {return NO;}
@end

@interface SnowView : NSView {
@public
    std::unique_ptr<Storm> storm;
    snow::Rect bounds, work;
    BOOL covered;
    Options options;
    CGContextRef bitmap;
}
-(instancetype)initFor:(NSScreen *)screen;
-(void)update:(double)dt preferences:(Options)prefs;
@end
@implementation SnowView
-(instancetype)initFor:(NSScreen *)screen {
    NSRect frame=screen.visibleFrame;
    self=[super initWithFrame:NSMakeRect(0,0,frame.size.width,frame.size.height)];
    if(self){
        bounds=desktopRect(screen.frame);
        work=desktopRect(frame);
        int width=int(frame.size.width),height=int(frame.size.height);
        // Work in points, allowing the compositor to scale consistently on Retina panels.
        storm=std::make_unique<Storm>(width,height,1,arc4random());
        CGColorSpaceRef space=CGColorSpaceCreateDeviceRGB();
        bitmap=CGBitmapContextCreate(nullptr,width,height,8,width*4,space,
                                     (CGBitmapInfo)kCGImageAlphaPremultipliedFirst|kCGBitmapByteOrder32Little);
        CGColorSpaceRelease(space);
        if(!bitmap)return nil;
    }
    return self;
}
-(BOOL)isOpaque{return NO;}
-(void)dealloc{if(bitmap)CGContextRelease(bitmap);}
-(void)update:(double)dt preferences:(Options)prefs{
    options=prefs;
    storm->step(dt,prefs);
    self.needsDisplay=YES;
}
-(void)drawRect:(NSRect)dirty {
    Canvas canvas{int(storm->width),int(storm->height),(Color *)CGBitmapContextGetData(bitmap)};
    canvas.draw(*storm,options);
    CGImageRef frame=CGBitmapContextCreateImage(bitmap);
    CGContextRef ctx=NSGraphicsContext.currentContext.CGContext;
    CGContextSetBlendMode(ctx,kCGBlendModeCopy);
    CGContextDrawImage(ctx,self.bounds,frame);
    CGImageRelease(frame);
}
@end

enum Action {Pause=1,Clear,Light,Normal,Heavy,Roofs,Garland,LightShow,Sleigh,Fly,Quit};
@interface SnowApp : NSObject<NSApplicationDelegate> {
    NSStatusItem *status;
    NSMutableArray<SnowPanel *> *panels;
    NSTimer *timer;
    Options prefs;
    BOOL paused;
    Clock::time_point lastFrame,lastScan;
}
-(void)rebuild;
-(void)tick;
@end
@implementation SnowApp
-(void)applicationDidFinishLaunching:(NSNotification *)note {
    NSUserDefaults *defaults=NSUserDefaults.standardUserDefaults;
    if([defaults objectForKey:@"settings"]) prefs=Options::unpack(int([defaults integerForKey:@"settings"]));
    status=[NSStatusBar.systemStatusBar statusItemWithLength:NSSquareStatusItemLength];
    status.button.image=flakeIcon(64,YES);
    status.button.toolTip=@"Snowfall";
    NSMenu *menu=[NSMenu new];
    menu.autoenablesItems=NO;
    NSArray *titles=@[@"Pause and hide",@"Clear snow",@"Flurries",@"Steady snow",@"Heavy snow",
        @"Snow on window tops",@"Evergreens and lights",@"Christmas light show",@"Occasional sleigh",@"Send Santa now",@"Quit Snowfall"];
    for(int i=Pause;i<=Quit;i++){
        if(i==Light||i==Roofs||i==Quit)[menu addItem:NSMenuItem.separatorItem];
        NSMenuItem *item=[menu addItemWithTitle:titles[i-1] action:@selector(choose:) keyEquivalent:i==Quit?@"q":@""];
        item.tag=i;item.target=self;
    }
    status.menu=menu;
    [self checks];
    [[NSWorkspace sharedWorkspace].notificationCenter addObserver:self selector:@selector(changed:)
        name:NSWorkspaceActiveSpaceDidChangeNotification object:nil];
    [[NSWorkspace sharedWorkspace].notificationCenter addObserver:self selector:@selector(changed:)
        name:NSWorkspaceDidWakeNotification object:nil];
    [self rebuild];
    timer=[NSTimer timerWithTimeInterval:1./30 target:self selector:@selector(tickTimer:) userInfo:nil repeats:YES];
    timer.tolerance=.004;
    [NSRunLoop.mainRunLoop addTimer:timer forMode:NSRunLoopCommonModes];
}
-(void)checks {
    NSMenu *menu=status.menu;
    [menu itemWithTag:Pause].title=paused?@"Resume snowfall":@"Pause and hide";
    for(int i=Light;i<=Heavy;i++) [menu itemWithTag:i].state=(i-Light==prefs.intensity)?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Roofs].state=prefs.ledges?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Garland].state=prefs.greenery?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:LightShow].enabled=prefs.greenery;
    [menu itemWithTag:LightShow].state=prefs.lightShow?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Sleigh].state=prefs.sleigh?NSControlStateValueOn:NSControlStateValueOff;
}
-(void)choose:(NSMenuItem *)sender {
    switch(sender.tag){
        case Pause:paused=!paused;timer.fireDate=paused?NSDate.distantFuture:NSDate.date;break;
        case Clear:for(NSPanel *p in panels)((SnowView *)p.contentView)->storm->clear();break;
        case Light:case Normal:case Heavy:prefs.intensity=int(sender.tag-Light);break;
        case Roofs:prefs.ledges=!prefs.ledges;break;
        case Garland:prefs.greenery=!prefs.greenery;break;
        case LightShow:prefs.lightShow=!prefs.lightShow;break;
        case Sleigh:prefs.sleigh=!prefs.sleigh;break;
        case Fly:prefs.sleigh=true; for(NSPanel *p in panels)((SnowView *)p.contentView)->storm->sendSleigh();break;
        case Quit:[NSApp terminate:nil];return;
    }
    [NSUserDefaults.standardUserDefaults setInteger:prefs.pack() forKey:@"settings"];
    lastScan={};[self checks];[self tick];
}
-(void)applicationDidChangeScreenParameters:(NSNotification *)note {[self rebuild];}
-(void)changed:(NSNotification *)note {lastScan={};[self tick];}
-(void)rebuild {
    for(NSPanel *p in panels)[p orderOut:nil];
    panels=[NSMutableArray array];
    for(NSScreen *screen in NSScreen.screens){
        SnowView *view=[[SnowView alloc] initFor:screen];
        if(!view)continue;
        SnowPanel *p=[[SnowPanel alloc] initWithContentRect:screen.visibleFrame
            styleMask:NSWindowStyleMaskBorderless|NSWindowStyleMaskNonactivatingPanel
            backing:NSBackingStoreBuffered defer:NO];
        p.releasedWhenClosed=NO;p.opaque=NO;p.backgroundColor=NSColor.clearColor;
        p.hasShadow=NO;p.ignoresMouseEvents=YES;p.hidesOnDeactivate=NO;
        p.level=NSFloatingWindowLevel;
        p.collectionBehavior=NSWindowCollectionBehaviorCanJoinAllSpaces|
            NSWindowCollectionBehaviorStationary|NSWindowCollectionBehaviorIgnoresCycle|
            NSWindowCollectionBehaviorFullScreenNone;
        p.animationBehavior=NSWindowAnimationBehaviorNone;
        p.contentView=view;
        [panels addObject:p];
    }
    lastFrame=Clock::now();lastScan={};[self tick];
}
-(void)tickTimer:(NSTimer *)sender {[self tick];}
-(void)tick {
    auto now=Clock::now();
    double dt=std::chrono::duration<double>(now-lastFrame).count();lastFrame=now;
    if(!paused && now-lastScan>=std::chrono::milliseconds(150)){
        lastScan=now;
        auto list=visibleWindows();
        for(SnowPanel *p in panels){
            SnowView *view=(SnowView *)p.contentView;
            auto l=layout(view->bounds,view->work,list,1.);
            view->covered=l.hidden;
            view->storm->setRoofs(prefs.ledges?l.ledges:std::vector<Ledge>{});
        }
    }
    for(SnowPanel *p in panels){
        SnowView *view=(SnowView *)p.contentView;
        if(paused||view->covered){ if(p.visible)[p orderOut:nil];continue; }
        [view update:dt preferences:prefs];
        if(!p.visible)[p orderFrontRegardless];
    }
}
@end
int main(int argc,const char **argv){
    @autoreleasepool {
        if(argc==2&&!strcmp(argv[1],"--icons"))return makeIcons();
        [NSApplication sharedApplication];
        [NSApp setActivationPolicy:NSApplicationActivationPolicyAccessory];
        if(argc==2&&!strcmp(argv[1],"--self-test")){
            if(!NSScreen.screens.count)return 1;
            for(NSScreen *screen in NSScreen.screens){
                SnowView *v=[[SnowView alloc] initFor:screen];if(!v)return 2;
                [v update:.033 preferences:Options{}];
                NSBitmapImageRep *rep=[v bitmapImageRepForCachingDisplayInRect:v.bounds];
                [v cacheDisplayInRect:v.bounds toBitmapImageRep:rep];
                if(!rep.bitmapData || !v->storm->flakes.size())return 3;
            }
            printf("PASS Mac offscreen drawing on %lu display(s)\n",(unsigned long)NSScreen.screens.count);
            return 0;
        }
        SnowApp * __attribute__((objc_precise_lifetime)) delegate=[SnowApp new];
        NSApp.delegate=delegate;
        [NSApp run];
    }
    return 0;
}
