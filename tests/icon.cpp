#include "../src/icon.hpp"
#include <fstream>
using namespace snow;
int main(){
    std::ofstream out("build/Snowfall.ico",std::ios::binary);
    auto byte=[&](int x){out.put(char(x));};
    auto word=[&](int x){byte(x);byte(x>>8);};
    auto dword=[&](int x){word(x);word(x>>16);};
    int sizes[]={16,32,48,64,128,256};
    word(0);word(1);word(6);
    int pos=6+16*6;
    for(int n:sizes){
        int len=40+n*n*4+((n+31)/32)*4*n;
        byte(n);byte(n);word(0);word(1);word(32);dword(len);dword(pos);
        pos+=len;
    }
    for(int n:sizes) {
        dword(40);dword(n);dword(n*2);word(1);word(32);dword(0);dword(n*n*4);
        for(int i=0;i<4;i++) dword(0);
        std::vector<Color> pixels(n*n);
        icon({n,n,pixels.data()});
        for(int y=n-1;y>=0;y--) for(int x=0;x<n;x++) dword(int(pixels[y*n+x]));
        for(int j=0;j<n*((n+31)/32);j++) dword(0);
    }
    out.close();
    return !out;
}
