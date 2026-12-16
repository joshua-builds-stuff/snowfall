#import <Cocoa/Cocoa.h>
#include "icon.hpp"
#include "mac_updates.hpp"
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
        NSString *owner=info[(id)kCGWindowOwnerName];
        if([owner isEqualToString:@"Window Server"] || [owner isEqualToString:@"Wallpaper"] ||
           [owner isEqualToString:@"Dock"] || [owner isEqualToString:@"Control Center"]) continue;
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
    CGDirectDisplayID displayID;
    BOOL covered;
    Options options;
    CGContextRef bitmap;
}
-(instancetype)initFor:(NSScreen *)screen;
-(BOOL)resizeFor:(NSScreen *)screen;
-(void)update:(double)dt preferences:(Options)prefs;
@end
@implementation SnowView
-(instancetype)initFor:(NSScreen *)screen {
    NSRect frame=screen.visibleFrame;
    self=[super initWithFrame:NSMakeRect(0,0,frame.size.width,frame.size.height)];
    if(self){
        displayID=[screen.deviceDescription[@"NSScreenNumber"] unsignedIntValue];
        bounds=desktopRect(screen.frame);
        work=desktopRect(frame);
        int width=int(frame.size.width),height=int(frame.size.height);
        if(width<1||height<1)return nil;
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
-(BOOL)resizeFor:(NSScreen *)screen {
    NSRect frame=screen.visibleFrame;
    bounds=desktopRect(screen.frame);
    work=desktopRect(frame);
    int width=int(frame.size.width),height=int(frame.size.height);
    if(width<1||height<1)return NO;
    if(width==int(storm->width) && height==int(storm->height)) return YES;
    CGColorSpaceRef space=CGColorSpaceCreateDeviceRGB();
    CGContextRef next=CGBitmapContextCreate(nullptr,width,height,8,width*4,space,
                                            (CGBitmapInfo)kCGImageAlphaPremultipliedFirst|kCGBitmapByteOrder32Little);
    CGColorSpaceRelease(space);
    if(!next)return NO;
    if(bitmap)CGContextRelease(bitmap);
    bitmap=next;
    storm->resize(width,height,1.);
    return YES;
}
-(BOOL)isOpaque{return NO;}
-(void)dealloc{if(bitmap)CGContextRelease(bitmap);}
-(void)update:(double)dt preferences:(Options)prefs{
    options=prefs;
    storm->step(dt,prefs);
    Canvas canvas{int(storm->width),int(storm->height),(Color *)CGBitmapContextGetData(bitmap)};
    canvas.draw(*storm,options);
    self.needsDisplay=YES;
}
-(void)drawRect:(NSRect)dirty {
    CGImageRef frame=CGBitmapContextCreateImage(bitmap);
    if(!frame)return;
    CGContextRef ctx=NSGraphicsContext.currentContext.CGContext;
    CGContextSetBlendMode(ctx,kCGBlendModeCopy);
    CGContextDrawImage(ctx,self.bounds,frame);
    CGImageRelease(frame);
}
@end

enum Action { Pause=1, Clear, SnowMenu, Roofs, Garland, LightsMenu, Sleigh, Tricks, Fly,
              Characters, Parade, Potato, AutoUpdates, Quit, WeatherBase=100, LightsBase=200 };
@interface SnowApp : NSObject<NSApplicationDelegate> {
    NSStatusItem *status;
    NSMutableArray<SnowPanel *> *panels;
    NSTimer *timer,*updateTimer;
    Options prefs;
    BOOL paused;
    Clock::time_point lastFrame,lastScan;
}
-(void)rebuild;
-(void)tick;
@end
@implementation SnowApp
-(NSUserDefaults *)preferences {return NSUserDefaults.standardUserDefaults;}
-(NSString *)updateDirectory {
    NSURL *base=[NSFileManager.defaultManager URLsForDirectory:NSApplicationSupportDirectory
        inDomains:NSUserDomainMask].firstObject;
    return [base URLByAppendingPathComponent:@"Snowfall" isDirectory:YES].path;
}
-(void)launchUpdater {updates::launch(self.updateDirectory);}
-(void)checkForUpdates:(NSTimer *)sender {
    if(updates::enabled(self.updateDirectory))[self launchUpdater];
}
-(void)applicationDidFinishLaunching:(NSNotification *)note {
    NSUserDefaults *defaults=self.preferences;
    if([defaults objectForKey:@"settings"]) prefs=Options::unpack(int([defaults integerForKey:@"settings"]));
    status=[NSStatusBar.systemStatusBar statusItemWithLength:NSSquareStatusItemLength];
    status.button.image=flakeIcon(64,YES);
    status.button.toolTip=@"Snowfall";
    NSMenu *menu=[NSMenu new];
    menu.autoenablesItems=NO;
    NSArray *titles=@[@"Pause and hide",@"Clear snow",@"Snow style",@"Snow on window tops",
        @"Evergreens and lights",@"Light mode",@"Occasional sleigh",@"Santa tricks",@"Send Santa now",
        @"Winter characters",@"Dance party now",@"Potato mode",@"Automatic updates",@"Quit Snowfall"];
    for(int i=Pause;i<=Quit;i++){
        if(i==SnowMenu||i==Garland||i==Sleigh||i==Characters||i==Potato||i==Quit)
            [menu addItem:NSMenuItem.separatorItem];
        NSMenuItem *item=[menu addItemWithTitle:titles[i-1] action:@selector(choose:) keyEquivalent:i==Quit?@"q":@""];
        item.tag=i;item.target=self;
        if(i!=SnowMenu && i!=LightsMenu) continue;
        bool lights=i==LightsMenu;
        NSMenu *choices=[[NSMenu alloc] initWithTitle:item.title];
        choices.autoenablesItems=NO;
        for(int n=0;n<(lights?lightCount:weatherCount);++n){
            const Mode& mode=lights?lightModes[n]:weatherModes[n];
            NSMenuItem *choice=[choices addItemWithTitle:[NSString stringWithUTF8String:mode.label]
                action:@selector(choose:) keyEquivalent:@""];
            choice.tag=(lights?LightsBase:WeatherBase)+n;choice.target=self;
        }
        item.submenu=choices;
    }
    status.menu=menu;
    [self checks];
    [[NSWorkspace sharedWorkspace].notificationCenter addObserver:self selector:@selector(changed:)
        name:NSWorkspaceActiveSpaceDidChangeNotification object:nil];
    [[NSWorkspace sharedWorkspace].notificationCenter addObserver:self selector:@selector(changed:)
        name:NSWorkspaceDidWakeNotification object:nil];
    [self rebuild];
    timer=[NSTimer timerWithTimeInterval:prefs.frameMs()/1000. target:self selector:@selector(tickTimer:) userInfo:nil repeats:YES];
    timer.tolerance=.004;
    [NSRunLoop.mainRunLoop addTimer:timer forMode:NSRunLoopCommonModes];
    updateTimer=[NSTimer scheduledTimerWithTimeInterval:86400 target:self selector:@selector(checkForUpdates:)
        userInfo:nil repeats:YES];
    updateTimer.tolerance=60;
    [self checkForUpdates:nil];
}
-(void)checks {
    NSMenu *menu=status.menu;
    [menu itemWithTag:Pause].title=paused?@"Resume snowfall":@"Pause and hide";
    for(int i:{SnowMenu,LightsMenu}) {
        NSMenu *choices=[menu itemWithTag:i].submenu;
        int selected=i==SnowMenu?prefs.intensity:prefs.lights;
        for(NSMenuItem *choice in choices.itemArray)
            choice.state=choice.tag==selected+(i==SnowMenu?WeatherBase:LightsBase)?NSControlStateValueOn:NSControlStateValueOff;
    }
    [menu itemWithTag:Roofs].state=prefs.ledges?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Garland].state=prefs.greenery?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Tricks].state=prefs.tricks?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Characters].state=prefs.characters?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Potato].state=prefs.potato?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:AutoUpdates].state=updates::enabled(self.updateDirectory)?NSControlStateValueOn:NSControlStateValueOff;
    [menu itemWithTag:Sleigh].state=prefs.sleigh?NSControlStateValueOn:NSControlStateValueOff;
}
-(void)choose:(NSMenuItem *)sender {
    if(sender.tag>=WeatherBase && sender.tag<WeatherBase+weatherCount)
        prefs.intensity=int(sender.tag-WeatherBase);
    else if(sender.tag>=LightsBase && sender.tag<LightsBase+lightCount)
        prefs.setLights(int(sender.tag-LightsBase));
    else switch(sender.tag){
        case Pause:
            paused=!paused;
            if(!paused)lastFrame=Clock::now();
            timer.fireDate=paused?NSDate.distantFuture:NSDate.date;
            break;
        case Clear:for(NSPanel *p in panels) { ((SnowView *)p.contentView)->storm->clear(); } break;
        case Roofs:prefs.ledges=!prefs.ledges;break;
        case Garland:prefs.greenery=!prefs.greenery;break;
        case Tricks:prefs.tricks=!prefs.tricks;break;
        case Characters:prefs.characters=!prefs.characters;break;
        case Parade:
            prefs.characters=true;
            if(paused){paused=NO;lastFrame=Clock::now();timer.fireDate=NSDate.date;}
            for(NSPanel *p in panels) { ((SnowView *)p.contentView)->storm->paradeNow(); }
            break;
        case Potato:
            prefs.potato=!prefs.potato;
            [timer invalidate];
            timer=[NSTimer timerWithTimeInterval:prefs.frameMs()/1000. target:self selector:@selector(tickTimer:) userInfo:nil repeats:YES];
            timer.tolerance=.004;
            if(paused)timer.fireDate=NSDate.distantFuture;
            [NSRunLoop.mainRunLoop addTimer:timer forMode:NSRunLoopCommonModes];
            break;
        case Sleigh:prefs.sleigh=!prefs.sleigh;break;
        case Fly:
            prefs.sleigh=true;
            if(paused){paused=NO;lastFrame=Clock::now();timer.fireDate=NSDate.date;}
            for(NSPanel *p in panels) { ((SnowView *)p.contentView)->storm->sendSleigh(); }
            break;
        case AutoUpdates:{
            bool on=sender.state!=NSControlStateValueOn;
            if(!updates::setEnabled(self.updateDirectory,on))NSBeep();
            else if(on)[self checkForUpdates:nil];
            [self checks];return;
        }
        case Quit:[NSApp terminate:nil];return;
    }
    [self.preferences setInteger:prefs.pack() forKey:@"settings"];
    lastScan={};[self checks];[self tick];
}
-(void)applicationDidChangeScreenParameters:(NSNotification *)note {[self rebuild];}
-(void)changed:(NSNotification *)note {lastScan={};[self tick];}
-(void)rebuild {
    NSMutableArray<SnowPanel *> *next=[NSMutableArray array];
    NSMutableSet<SnowPanel *> *kept=[NSMutableSet set];
    for(NSScreen *screen in NSScreen.screens){
        CGDirectDisplayID sid=[screen.deviceDescription[@"NSScreenNumber"] unsignedIntValue];
        SnowPanel *match=nil;
        for(SnowPanel *p in panels){
            if([kept containsObject:p])continue;
            SnowView *v=(SnowView *)p.contentView;
            if(sid && v->displayID==sid){ match=p; break; }
        }
        if(match){
            [kept addObject:match];
            SnowView *v=(SnowView *)match.contentView;
            if(NSEqualRects(match.frame,screen.visibleFrame)){
                v->bounds=desktopRect(screen.frame);
                v->work=desktopRect(screen.visibleFrame);
                [next addObject:match];
                continue;
            }
            if([v resizeFor:screen]){
                [match setFrame:screen.visibleFrame display:NO];
                [next addObject:match];
                continue;
            }
            [match orderOut:nil];
        }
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
        [next addObject:p];
    }
    for(SnowPanel *p in panels) if(![kept containsObject:p]) [p orderOut:nil];
    panels=next;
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
            if(!updates::verifiedHelper())return 4;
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
