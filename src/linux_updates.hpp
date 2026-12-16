#pragma once

#include <cerrno>
#include <csignal>
#include <filesystem>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

namespace snow::updates {
#if defined(__aarch64__)
constexpr auto arch="aarch64";
#elif defined(__x86_64__)
constexpr auto arch="x86_64";
#else
#error Unsupported Snowfall Linux architecture
#endif

// Pin the install directory and helper. A concurrent replacement must not
// redirect this daemon into a different install or its retired backup.
inline int openHelper(const std::filesystem::path& exe,const struct stat& running,uid_t uid) {
    auto folder=exe.parent_path();
    if(!uid||exe.filename()!=std::string("snowfall-")+arch||
       folder.string().find("/.snowfall-update-")!=std::string::npos) return -1;
    auto trusted=[uid](const struct stat& s) {
        return s.st_uid==uid && !(s.st_mode&(S_IWGRP|S_IWOTH|S_ISUID|S_ISGID));
    };
    int dir=open(folder.c_str(),O_DIRECTORY|O_NOFOLLOW|O_CLOEXEC|O_RDONLY);
    if(dir<0) return -1;
    struct stat st{};
    int fd=-1;
    if(fstat(dir,&st)==0 && trusted(st) &&
       fstatat(dir,exe.filename().c_str(),&st,AT_SYMLINK_NOFOLLOW)==0 &&
       trusted(st) && S_ISREG(st.st_mode) && st.st_nlink==1 &&
       st.st_dev==running.st_dev && st.st_ino==running.st_ino) {
        auto name=std::string("snowfall-update-")+arch;
        fd=openat(dir,name.c_str(),O_PATH|O_NOFOLLOW|O_CLOEXEC);
        if(fd>=0 && (fstat(fd,&st)!=0 || !trusted(st) || !S_ISREG(st.st_mode) ||
                     st.st_nlink!=1 || !(st.st_mode&S_IXUSR))) {
            close(fd);
            fd=-1;
        }
    }
    close(dir);
    return fd;
}

inline void check(const std::filesystem::path& settings) {
    if(!settings.is_absolute()||getuid()!=geteuid()||getgid()!=getegid()) return;
    struct stat st{};
    auto disabled=settings.parent_path()/"updates-disabled";
    if(lstat(disabled.c_str(),&st)==0||errno!=ENOENT) return;
    std::error_code ec;
    auto exe=std::filesystem::read_symlink("/proc/self/exe",ec);
    if(ec||stat("/proc/self/exe",&st)!=0) return;
    int fd=openHelper(exe,st,getuid());
    if(fd<0) return;
    if(fork()==0) {
        if(setpgid(0,0)!=0) _exit(1); // Foreground Ctrl+C should only stop the overlay.
        // The control socket, lock, Wayland and helper descriptors are CLOEXEC.
        int nullfd=open("/dev/null",O_RDWR);
        if(nullfd<0||fd<=2) _exit(1);
        for(int i=0;i<3;++i) if(dup2(nullfd,i)<0) _exit(1);
        if(nullfd>2) close(nullfd);
        std::signal(SIGCHLD,SIG_DFL);
        char name[]="snowfall-update",action[]="auto";
        char* args[]={name,action,nullptr};
        fexecve(fd,args,environ);
        _exit(1);
    }
    close(fd);
}
}
