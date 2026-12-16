#pragma once
#include <windows.h>
#include <shlobj.h>
#include <sddl.h>
#include <memory>
#include <string>
#include <vector>
#include <cstring>

namespace updates {
constexpr UINT_PTR timer=2;
constexpr UINT daily=24*60*60*1000;
constexpr wchar_t marker[]=L"\\updates-disabled";

struct Close { void operator()(HANDLE h)const {CloseHandle(h);} };
using Handle=std::unique_ptr<void,Close>;
inline Handle openFile(const std::wstring& path,DWORD access,DWORD share,DWORD flags=0){
    HANDLE h=CreateFileW(path.c_str(),access,share,nullptr,OPEN_EXISTING,flags|FILE_FLAG_OPEN_REPARSE_POINT,nullptr);
    return Handle(h==INVALID_HANDLE_VALUE?nullptr:h);
}
inline bool regular(HANDLE h,BY_HANDLE_FILE_INFORMATION& info){
    return GetFileInformationByHandle(h,&info) && !(info.dwFileAttributes&(FILE_ATTRIBUTE_REPARSE_POINT|FILE_ATTRIBUTE_DIRECTORY))
        && info.nNumberOfLinks==1;
}
inline std::wstring knownFolder(REFKNOWNFOLDERID id){
    PWSTR raw=nullptr;
    auto hr=SHGetKnownFolderPath(id,KF_FLAG_DONT_VERIFY,nullptr,&raw);
    std::wstring path=SUCCEEDED(hr)?raw:L"";
    CoTaskMemFree(raw);
    return path;
}
inline bool createPrivate(const std::wstring& path){
    // Only the owner and SYSTEM, including files created underneath.
    PSECURITY_DESCRIPTOR descriptor=nullptr;
    if(!ConvertStringSecurityDescriptorToSecurityDescriptorW(
        L"D:P(A;OICI;FA;;;SY)(A;OICI;FA;;;OW)",SDDL_REVISION_1,&descriptor,nullptr))return false;
    SECURITY_ATTRIBUTES attributes{sizeof(SECURITY_ATTRIBUTES),descriptor,FALSE};
    bool ok=CreateDirectoryW(path.c_str(),&attributes) || GetLastError()==ERROR_ALREADY_EXISTS;
    LocalFree(descriptor);
    return ok;
}
#ifdef SNOWFALL_TESTING
inline std::wstring scratch;
inline unsigned requests=0;
#endif
// Keep each directory open without delete sharing until the operation finishes.
// Never extract through a junction, network share, or redirected profile.
struct Directory {
    std::wstring path;
    std::vector<Handle> pins;
    bool pin(){
        auto h=openFile(path,FILE_READ_ATTRIBUTES,FILE_SHARE_READ|FILE_SHARE_WRITE,FILE_FLAG_BACKUP_SEMANTICS);
        BY_HANDLE_FILE_INFORMATION info{};
        if(!h || !GetFileInformationByHandle(h.get(),&info) || !(info.dwFileAttributes&FILE_ATTRIBUTE_DIRECTORY)
             || (info.dwFileAttributes&FILE_ATTRIBUTE_REPARSE_POINT))return false;
        pins.push_back(std::move(h));
        return true;
    }
    bool open(bool local){
#ifdef SNOWFALL_TESTING
        (void)local;
        path=scratch;
        return !path.empty() && pin();
#else
        auto base=knownFolder(local?FOLDERID_LocalAppData:FOLDERID_RoamingAppData);
        auto profile=knownFolder(FOLDERID_Profile);
        if(profile.size()<4 || profile[1]!=L':' || profile[2]!=L'\\' || base.size()<=profile.size()
           || _wcsnicmp(profile.c_str(),base.c_str(),profile.size()) || base[profile.size()]!=L'\\'
           || GetDriveTypeW(profile.substr(0,3).c_str())!=DRIVE_FIXED)return false;
        for(size_t i=3;i<base.size();){
            size_t end=base.find(L'\\',i);
            auto part=base.substr(i,end-i);
            if(part.empty() || part==L"." || part==L"..")return false;
            path=base.substr(0,end);
            if(!pin())return false;
            if(end==std::wstring::npos)break;
            i=end+1;
        }
        path+=L"\\Snowfall";
        return createPrivate(path) && pin();
#endif
    }
};
inline bool enabled(){
    Directory dir;
    if(!dir.open(false))return false;
    auto path=dir.path+marker;
    return GetFileAttributesW(path.c_str())==INVALID_FILE_ATTRIBUTES && GetLastError()==ERROR_FILE_NOT_FOUND;
}
inline bool setEnabled(bool on){
    Directory dir;
    if(!dir.open(false))return false;
    auto path=dir.path+marker;
    if(!on){
        HANDLE file=CreateFileW(path.c_str(),GENERIC_WRITE,0,nullptr,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,nullptr);
        if(file==INVALID_HANDLE_VALUE)return false;
        CloseHandle(file);
        return true;
    }
    auto file=openFile(path,DELETE|FILE_READ_ATTRIBUTES,0);
    BY_HANDLE_FILE_INFORMATION info{};
    FILE_DISPOSITION_INFO remove{TRUE};
    return file && regular(file.get(),info) && !info.nFileSizeHigh && !info.nFileSizeLow &&
        SetFileInformationByHandle(file.get(),FileDispositionInfo,&remove,sizeof remove);
}
inline bool matches(HANDLE file,const BYTE *data,DWORD size){
    BY_HANDLE_FILE_INFORMATION info{};
    if(!regular(file,info) || info.nFileSizeHigh || info.nFileSizeLow!=size)return false;
    BYTE buffer[16384];
    while(size){
        DWORD count=0;
        if(!ReadFile(file,buffer,size<sizeof buffer?size:DWORD(sizeof buffer),&count,nullptr)
           || !count || std::memcmp(buffer,data,count))return false;
        data+=count;size-=count;
    }
    return true;
}
// One private cache entry across launches. A fresh helper is fully written before
// replacement, then reopened and compared under a no-write/no-delete sharing lock.
inline Handle extract(const std::wstring& path,const BYTE *data,DWORD size){
    auto file=openFile(path,GENERIC_READ,FILE_SHARE_READ);
    if(file){
        BY_HANDLE_FILE_INFORMATION info{};
        if(!regular(file.get(),info))return {};
        if(matches(file.get(),data,size))return file;
        file.reset();
    }else if(GetLastError()!=ERROR_FILE_NOT_FOUND)return {};
    GUID guid{};
    wchar_t suffix[40]{};
    if(FAILED(CoCreateGuid(&guid)) || !StringFromGUID2(guid,suffix,40))return {};
    auto temp=path+suffix+L".tmp";
    HANDLE h=CreateFileW(temp.c_str(),GENERIC_WRITE,0,nullptr,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,nullptr);
    if(h==INVALID_HANDLE_VALUE)return {};
    DWORD written=0;
    bool ok=WriteFile(h,data,size,&written,nullptr) && written==size && FlushFileBuffers(h);
    CloseHandle(h);
    if(!ok || !MoveFileExW(temp.c_str(),path.c_str(),MOVEFILE_REPLACE_EXISTING|MOVEFILE_WRITE_THROUGH)){
        DeleteFileW(temp.c_str());return {};
    }
    file=openFile(path,GENERIC_READ,FILE_SHARE_READ);
    if(!file || !matches(file.get(),data,size))return {};
    return file;
}
inline DWORD WINAPI launch(void *){
    HANDLE raw=nullptr;
    if(!OpenProcessToken(GetCurrentProcess(),TOKEN_QUERY,&raw))return 0;
    Handle token(raw);
    TOKEN_ELEVATION state{};
    DWORD len=0;
    if(!GetTokenInformation(raw,TokenElevation,&state,sizeof state,&len) || state.TokenIsElevated || !enabled())return 0;
    HRSRC resource=FindResourceW(nullptr,MAKEINTRESOURCEW(102),RT_RCDATA);
    DWORD size=resource?SizeofResource(nullptr,resource):0;
    auto bytes=size?static_cast<const BYTE *>(LockResource(LoadResource(nullptr,resource))):nullptr;
    Directory dir;
    if(!bytes || !dir.open(true))return 0;
    auto path=dir.path+L"\\snowfall-update.exe";
    auto verified=extract(path,bytes,size);
    if(!verified || !enabled())return 0;
    wchar_t system[MAX_PATH]{};
    UINT n=GetSystemDirectoryW(system,MAX_PATH);
    if(!n || n>=MAX_PATH)return 0;
    auto args=L"\""+path+L"\" auto";
    STARTUPINFOW startup{};startup.cb=sizeof startup;
    PROCESS_INFORMATION process{};
    if(CreateProcessW(path.c_str(),args.data(),nullptr,nullptr,FALSE,CREATE_NO_WINDOW,nullptr,system,&startup,&process)){
        CloseHandle(process.hThread);
        CloseHandle(process.hProcess);
    }
    return 0;
}
inline void check(){
#ifdef SNOWFALL_TESTING
    if(enabled())++requests;
#else
    QueueUserWorkItem(launch,nullptr,WT_EXECUTEDEFAULT);
#endif
}
}
