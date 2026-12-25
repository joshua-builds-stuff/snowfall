// Present-path benchmark and pixel check for the Standard macOS overlay. It never orders a window front.
// clang++ -std=c++17 -O2 -fobjc-arc -framework Cocoa -framework CoreGraphics -framework QuartzCore \
//   -framework IOSurface -framework Security -framework Metal tests/mac_present_bench.mm -o build/present-bench
// build/present-bench [frames]   per-frame CPU ms and page faults, old drawRect path versus the IOSurface layer
// build/present-bench --verify   IOSurface bytes equal the old bitmap, and Core Animation composites them unchanged
#define main productMain
#include "../src/mac.mm"
#undef main
#import <Metal/Metal.h>
#include <sys/resource.h>
#include <algorithm>

@interface SnowView (Bench)
-(void)dropSurfaces;
@end
// The previous present path, verbatim: DeviceRGB bitmap, CGBitmapContextCreateImage and drawRect: blit.
@interface OldView : NSView { @public std::unique_ptr<Storm> storm; Options options; CGContextRef bitmap; }
@end
@implementation OldView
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

static double cpuMs(){rusage u;getrusage(RUSAGE_SELF,&u);return (u.ru_utime.tv_sec+u.ru_stime.tv_sec)*1e3+(u.ru_utime.tv_usec+u.ru_stime.tv_usec)/1e3;}
static long faults(){rusage u;getrusage(RUSAGE_SELF,&u);return u.ru_minflt;}
static double pct(std::vector<double> v,double p){std::sort(v.begin(),v.end());return v.empty()?0:v[std::min(v.size()-1,size_t(p*v.size()))];}
static std::unique_ptr<Storm> seeded(int w,int h,Options o){
    auto s=std::make_unique<Storm>(w,h,1,1234);
    s->setRoofs({{1,200,700,400,190},{2,900,1300,300,890}});
    s->age=60;
    for(int i=0;i<400;i++)s->step(1/30.,o);
    return s;
}
static SnowPanel *panel(int w,int h,NSView *view){
    SnowPanel *p=[[SnowPanel alloc] initWithContentRect:NSMakeRect(0,0,w,h)
        styleMask:NSWindowStyleMaskBorderless|NSWindowStyleMaskNonactivatingPanel backing:NSBackingStoreBuffered defer:NO];
    p.releasedWhenClosed=NO;p.opaque=NO;p.backgroundColor=NSColor.clearColor;
    p.hasShadow=NO;p.ignoresMouseEvents=YES;p.level=NSFloatingWindowLevel;
    p.contentView=view; // Never ordered front.
    return p;
}
static SnowView *newView(int w,int h,Options o){
    SnowView *v=[[SnowView alloc] initFor:NSScreen.mainScreen];
    [v setFrame:NSMakeRect(0,0,w,h)];
    v->storm=seeded(w,h,o);[v dropSurfaces];
    return v;
}
static OldView *oldView(int w,int h,Options o){
    OldView *v=[[OldView alloc] initWithFrame:NSMakeRect(0,0,w,h)];
    v->storm=seeded(w,h,o);
    CGColorSpaceRef space=CGColorSpaceCreateDeviceRGB();
    v->bitmap=CGBitmapContextCreate(nullptr,w,h,8,w*4,space,(CGBitmapInfo)kCGImageAlphaPremultipliedFirst|kCGBitmapByteOrder32Little);
    CGColorSpaceRelease(space);
    return v;
}
// Stand-in for drawRect: into a 2x backing store: the old path upscaled the 1x image on the CPU.
static CGContextRef backingStore(int w,int h,int scale){
    return CGBitmapContextCreate(nullptr,w*scale,h*scale,8,w*scale*4,NSScreen.mainScreen.colorSpace.CGColorSpace,
        (CGBitmapInfo)kCGImageAlphaPremultipliedFirst|kCGBitmapByteOrder32Little);
}

struct Result {std::vector<double> cpu,wall,flt;};
static void report(const char *label,Result r,int fps){
    printf("  %-44s CPU/frame med %6.2f p95 %6.2f ms | wall med %6.2f ms | faults/frame med %5.0f | CPU %5.0f ms/s at %d fps\n",
        label,pct(r.cpu,.5),pct(r.cpu,.95),pct(r.wall,.5),pct(r.flt,.5),pct(r.cpu,.5)*fps,fps);
}
// One timed frame: update, then what AppKit does at the end of the run loop pass.
template<class F> static Result run(int n,F frame){
    Result r;
    for(int i=0;i<n+10;i++){
        double c=cpuMs();long f=faults();auto t=Clock::now();
        frame();
        [CATransaction flush];
        if(i<10)continue;
        r.cpu.push_back(cpuMs()-c);r.flt.push_back(double(faults()-f));
        r.wall.push_back(std::chrono::duration<double,std::milli>(Clock::now()-t).count());
    }
    return r;
}
static void compare(const char *title,int n,std::vector<std::pair<int,int>> screens,Options o,int sim=0){
    printf("\n== %s ==\n",title);
    int fps=1000/o.frameMs();
    {
        NSMutableArray *keep=[NSMutableArray array];std::vector<OldView *> views;
        CGContextRef store=nullptr;
        for(auto [w,h]:screens){OldView *v=oldView(w,h,o);[keep addObject:panel(w,h,v)];views.push_back(v);}
        if(sim)store=backingStore(screens[0].first,screens[0].second,sim);
        report(sim==2?"before: DeviceRGB bitmap, CPU 2x upscale (sim)":sim?"before: DeviceRGB bitmap, 1x blit (sim)":"before: DeviceRGB bitmap, drawRect blit",run(n,[&]{
            for(OldView *v:views){
                [v update:1/30. preferences:o];
                if(!store){[v displayIfNeeded];continue;}
                CGImageRef im=CGBitmapContextCreateImage(v->bitmap);
                CGContextSetBlendMode(store,kCGBlendModeCopy);
                CGContextDrawImage(store,CGRectMake(0,0,CGBitmapContextGetWidth(store),CGBitmapContextGetHeight(store)),im);
                CGImageRelease(im);
            }
        }),fps);
        if(store)CGContextRelease(store);
        for(NSPanel *p in keep)[p close];
    }
    {
        NSMutableArray *keep=[NSMutableArray array];std::vector<SnowView *> views;
        for(auto [w,h]:screens){SnowView *v=newView(w,h,o);[keep addObject:panel(w,h,v)];views.push_back(v);}
        report("after: IOSurface layer.contents",run(n,[&]{
            for(SnowView *v:views){[v update:1/30. preferences:o];[v displayIfNeeded];}
        }),fps);
        for(NSPanel *p in keep)[p close];
    }
    {
        std::vector<std::unique_ptr<Storm>> storms;std::vector<std::vector<Color>> bufs;
        for(auto [w,h]:screens){storms.push_back(seeded(w,h,o));bufs.emplace_back(size_t(w)*h);}
        report("floor: step + paint into plain memory",run(n,[&]{
            for(size_t i=0;i<storms.size();i++){
                storms[i]->step(1/30.,o);
                Canvas c{int(storms[i]->width),int(storms[i]->height),bufs[i].data()};c.draw(*storms[i],o);
            }
        }),fps);
    }
}

// Render layer contents through Core Animation offscreen and read back the composited BGRA bytes.
static std::vector<uint8_t> composite(id contents,int w,int h,int scale){
    static id<MTLDevice> dev=MTLCreateSystemDefaultDevice();
    static id<MTLCommandQueue> queue=[dev newCommandQueue];
    MTLTextureDescriptor *d=[MTLTextureDescriptor texture2DDescriptorWithPixelFormat:MTLPixelFormatBGRA8Unorm
        width:w*scale height:h*scale mipmapped:NO];
    d.usage=MTLTextureUsageRenderTarget|MTLTextureUsageShaderRead;d.storageMode=MTLStorageModeShared;
    id<MTLTexture> tex=[dev newTextureWithDescriptor:d];
    CGColorSpaceRef srgb=CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
    CARenderer *r=[CARenderer rendererWithMTLTexture:tex options:@{kCARendererColorSpace:(__bridge id)srgb,kCARendererMetalCommandQueue:queue}];
    CGColorSpaceRelease(srgb);
    auto frame=[&]{
        [CATransaction flush];
        [r beginFrameAtTime:CACurrentMediaTime() timeStamp:nullptr];[r addUpdateRect:r.bounds];[r render];[r endFrame];
    };
    CALayer *root=[CALayer layer],*layer=[CALayer layer];
    root.bounds=layer.bounds=CGRectMake(0,0,w*scale,h*scale);root.anchorPoint=layer.anchorPoint=CGPointZero;
    r.layer=root;r.bounds=root.bounds;
    frame(); // The first frame only attaches the tree; render the contents in a second, single pass.
    [CATransaction begin];[CATransaction setDisableActions:YES];
    layer.contents=contents;layer.contentsGravity=kCAGravityResize;
    [root addSublayer:layer];
    [CATransaction commit];
    frame();
    id<MTLCommandBuffer> fence=[queue commandBuffer];[fence commit];[fence waitUntilCompleted];
    std::vector<uint8_t> out(size_t(w)*scale*h*scale*4);
    [tex getBytes:out.data() bytesPerRow:size_t(w)*scale*4 fromRegion:MTLRegionMake2D(0,0,w*scale,h*scale) mipmapLevel:0];
    return out;
}
static int verify(){
    int failures=0;
    // 1001 is not a multiple of 4, so its rows are padded and painted through the packed copy.
    for(auto size:std::vector<std::pair<int,int>>{{1440,900},{1512,945},{1001,777},{3008,1692}}){
        int w=size.first,h=size.second;Options o;
        OldView *ov=oldView(w,h,o);SnowView *nv=newView(w,h,o);
        SnowPanel *op=panel(w,h,ov),*np=panel(w,h,nv);
        size_t row=size_t(w)*4;int frames=0,equal=0,lastShown=-1;
        auto same=[&](IOSurfaceRef s){
            const char *a=(const char *)IOSurfaceGetBaseAddress(s),*b=(const char *)CGBitmapContextGetData(ov->bitmap);
            for(int y=0;y<h;y++) if(memcmp(a+y*IOSurfaceGetBytesPerRow(s),b+y*row,row))return false;
            return true;
        };
        for(int i=0;i<30;i++){
            o.intensity=i%weatherCount;o.lights=i%lightCount;
            [ov update:1/30. preferences:o];[ov displayIfNeeded];
            [nv update:1/30. preferences:o];[CATransaction flush];
            if(nv->shown==lastShown)continue; // Skipped frame: every surface was busy.
            lastShown=nv->shown;++frames;
            IOSurfaceRef s=nv.surface;
            IOSurfaceLock(s,kIOSurfaceLockReadOnly,nullptr);equal+=same(s);IOSurfaceUnlock(s,kIOSurfaceLockReadOnly,nullptr);
        }
        // Reference: the same bytes as an sRGB CGImage, the orientation and alpha the old drawRect: blit used.
        IOSurfaceRef s=nv.surface;
        CGColorSpaceRef srgb=CGColorSpaceCreateWithName(kCGColorSpaceSRGB);
        CGContextRef copy=CGBitmapContextCreate(nullptr,w,h,8,row,srgb,(CGBitmapInfo)kCGImageAlphaPremultipliedFirst|kCGBitmapByteOrder32Little);
        memcpy(CGBitmapContextGetData(copy),CGBitmapContextGetData(ov->bitmap),row*h);
        CGImageRef image=CGBitmapContextCreateImage(copy);
        auto fromSurface=composite((__bridge id)s,w,h,1),fromImage=composite((__bridge id)image,w,h,1);
        auto two=composite((__bridge id)s,w,h,2);
        CGImageRelease(image);CGContextRelease(copy);CGColorSpaceRelease(srgb);
        int maxDiff=0;double alpha1=0,alpha2=0;size_t covered=0;
        for(size_t i=0;i<fromSurface.size();i++){
            maxDiff=std::max(maxDiff,std::abs(int(fromSurface[i])-int(fromImage[i])));
            if(i%4==3){alpha1+=fromSurface[i];covered+=fromSurface[i]!=0;}
        }
        for(size_t i=3;i<two.size();i+=4)alpha2+=two[i];
        double ratio=alpha2/4/std::max(1.,alpha1);
        bool ok=frames>20 && equal==frames && maxDiff==0 && covered>1000 && std::abs(ratio-1)<.02;
        failures+=!ok;
        printf("%s %dx%d (bytes/row %zu): %d/%d painted frames byte-identical to the old bitmap; CA composite of the "
               "IOSurface vs sRGB CGImage max channel diff %d over %zu covered pixels; 2x/1x alpha coverage %.4f\n",
               ok?"PASS":"FAIL",w,h,IOSurfaceGetBytesPerRow(s),equal,frames,maxDiff,covered,ratio);
        [op close];[np close];
    }
    return failures?1:0;
}

int main(int argc,const char **argv){
    @autoreleasepool {
        setvbuf(stdout,nullptr,_IONBF,0);
        [NSApplication sharedApplication];
        [NSApp setActivationPolicy:NSApplicationActivationPolicyProhibited];
        if(argc>1&&!strcmp(argv[1],"--verify"))return verify();
        int n=argc>1?atoi(argv[1]):90;
        double load[3];getloadavg(load,3);
        NSScreen *scr=NSScreen.mainScreen;
        printf("screen %s scale %.0f visible %.0fx%.0f, %d frames per case, load average %.2f %.2f %.2f\n",
            scr.localizedName.UTF8String,scr.backingScaleFactor,scr.visibleFrame.size.width,scr.visibleFrame.size.height,n,load[0],load[1],load[2]);
        Options o,potato,blizzard;potato.potato=true;blizzard.intensity=3;
        for(auto [w,h]:std::vector<std::pair<int,int>>{{1440,900},{1728,1117},{2560,1320},{3008,1692}}){
            char t[64];snprintf(t,sizeof t,"%dx%d",w,h);compare(t,n,{{w,h}},o);
        }
        compare("1366x743 (width not a multiple of 4: padded rows, packed copy)",n,{{1366,743}},o);
        compare("1440x900 at 1x, simulated backing store (calibration)",n,{{1440,900}},o,1);
        compare("1440x900 at 2x (Retina), simulated backing store",n,{{1440,900}},o,2);
        compare("2560x1440 at 2x (5K, 5120x2880 px), simulated backing store",n,{{2560,1440}},o,2);
        compare("two screens 2560x1320 + 1728x1117",n,{{2560,1320},{1728,1117}},o);
        compare("3008x1692 Potato mode",n,{{3008,1692}},potato);
        compare("3008x1692 Blizzard",n,{{3008,1692}},blizzard);
        getloadavg(load,3);
        printf("\nload average at end %.2f %.2f %.2f\n",load[0],load[1],load[2]);
    }
    return 0;
}
