#undef NDEBUG
#include "../src/linux_updates.hpp"
#include <cassert>
#include <cstdio>
#include <fstream>

int main() {
    namespace fs=std::filesystem;
    using namespace snow::updates;
    auto tmpl=(fs::temp_directory_path()/"snowfall-test-XXXXXX").string();
    auto created=mkdtemp(tmpl.data());
    assert(created);
    fs::path dir(created);
    auto app=dir/(std::string("snowfall-")+arch);
    auto helper=dir/(std::string("snowfall-update-")+arch);
    std::ofstream(app)<<"client";
    struct stat running{};
    assert(stat(app.c_str(),&running)==0);
    const auto uid=getuid();
    assert(openHelper(app,running,uid)<0);
    fs::create_symlink(app,helper);
    assert(openHelper(app,running,uid)<0);
    fs::remove(helper);
    std::ofstream(helper)<<"test";
    assert(openHelper(app,running,uid)<0);
    assert(chmod(helper.c_str(),0700)==0);
    assert(openHelper(app,running,0)<0);
    if(uid!=0) {
        int fd=openHelper(app,running,uid);
        assert(fd>=0);
        fs::rename(helper,dir/"original");
        std::ofstream(helper)<<"replacement";
        struct stat pinned{},original{};
        assert(fstat(fd,&pinned)==0 && stat((dir/"original").c_str(),&original)==0);
        assert(pinned.st_ino==original.st_ino && (fcntl(fd,F_GETFD)&FD_CLOEXEC));
        close(fd);
        assert(chmod(helper.c_str(),0777)==0);
        assert(openHelper(app,running,uid)<0);
        assert(chmod(helper.c_str(),0700)==0 && chmod(dir.c_str(),0777)==0);
        assert(openHelper(app,running,uid)<0);
        assert(chmod(dir.c_str(),0700)==0);
        fs::rename(app,dir/"previous");
        std::ofstream(app)<<"new";
        assert(openHelper(app,running,uid)<0);
    }
    fs::remove_all(dir);
    std::puts("PASS Standard Linux update helper ownership, permissions and file identity");
}
