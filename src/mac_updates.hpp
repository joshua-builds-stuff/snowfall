#pragma once
#import <Cocoa/Cocoa.h>
#import <Security/Security.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

namespace updates {
// The Go helper consults this same file again before installing on exit.
constexpr char marker[]="updates-disabled";
inline int openDirectory(NSString *directory){
    int fd=open(directory.fileSystemRepresentation,O_RDONLY|O_CLOEXEC|O_DIRECTORY|O_NOFOLLOW);
    if(fd>=0){
        struct stat info{};
        if(fstat(fd,&info)!=0 || info.st_uid!=geteuid() || (info.st_mode&0022)){
            close(fd);errno=EACCES;return -1;
        }
    }
    return fd;
}
inline bool enabled(NSString *directory){
    if(!directory.length)return false;
    int fd=openDirectory(directory);
    if(fd<0)return errno==ENOENT;
    struct stat info{};
    bool missing=fstatat(fd,marker,&info,AT_SYMLINK_NOFOLLOW)<0 && errno==ENOENT;
    close(fd);
    return missing;
}
inline bool setEnabled(NSString *directory,bool on){
    if(!directory.length)return false;
    if(!on && mkdir(directory.fileSystemRepresentation,0700)!=0 && errno!=EEXIST)return false;
    int fd=openDirectory(directory);
    if(fd<0)return false;
    bool ok=false;
    if(on){
        struct stat info{};
        ok=fstatat(fd,marker,&info,AT_SYMLINK_NOFOLLOW)==0 && S_ISREG(info.st_mode)
            && info.st_uid==geteuid() && !info.st_size && info.st_nlink==1 && unlinkat(fd,marker,0)==0;
    }else{
        int flag=openat(fd,marker,O_WRONLY|O_CREAT|O_EXCL|O_CLOEXEC|O_NOFOLLOW,0600);
        ok=flag>=0;
        if(ok)close(flag);
    }
    close(fd);
    return ok;
}

// Verify the running application's seal, including its nested helper. Never
// resolve a helper via PATH, a preferences key, or release metadata.
inline NSURL *verifiedHelper(){
    NSURL *url=[NSBundle.mainBundle.bundleURL URLByAppendingPathComponent:@"Contents/Helpers/snowfall-update"];
    struct stat info{};
    if(!url || lstat(url.fileSystemRepresentation,&info)!=0 || !S_ISREG(info.st_mode)
       || (info.st_mode&0022) || !(info.st_mode&0100))return nil;
    SecCodeRef running=nullptr;
    SecStaticCodeRef bundle=nullptr;
    bool valid=SecCodeCopySelf(kSecCSDefaultFlags,&running)==errSecSuccess
        && SecCodeCheckValidity(running,kSecCSDefaultFlags,nullptr)==errSecSuccess
        && SecCodeCopyStaticCode(running,kSecCSDefaultFlags,&bundle)==errSecSuccess
        && SecStaticCodeCheckValidity(bundle,kSecCSStrictValidate|kSecCSCheckNestedCode,nullptr)==errSecSuccess;
    if(bundle)CFRelease(bundle);
    if(running)CFRelease(running);
    return valid?url:nil;
}
inline void launch(NSString *directory){
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_UTILITY,0),^{
        @autoreleasepool {
            if(geteuid()==0 || geteuid()!=getuid())return;
            NSURL *helper=verifiedHelper();
            if(!helper || !enabled(directory))return;
            NSTask *task=[NSTask new];
            task.executableURL=helper;
            task.currentDirectoryURL=[NSURL fileURLWithPath:@"/" isDirectory:YES];
            task.arguments=@[@"auto"];
            [task launchAndReturnError:nil];
        }
    });
}
}
