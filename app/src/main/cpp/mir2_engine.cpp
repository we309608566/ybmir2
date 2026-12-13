#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>
#include <cctype>
#include <filesystem>
#include <fstream>
#include <sstream>
#include <cstdint>

namespace fs = std::filesystem;
static std::string lower(std::string s) {
    std::transform(s.begin(), s.end(), s.begin(), [](unsigned char c){ return (char)std::tolower(c); });
    return s;
}
static fs::path findCase(const fs::path& parent, const std::string& name) {
    std::error_code ec;
    if (!fs::is_directory(parent, ec)) return {};
    for (fs::directory_iterator it(parent, ec), end; !ec && it != end; it.increment(ec))
        if (lower(it->path().filename().string()) == lower(name)) return it->path();
    return {};
}
static uint32_t u32le(const unsigned char* p) {
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24);
}
static uint16_t u16le(const unsigned char* p) {
    return (uint16_t)p[0] | ((uint16_t)p[1] << 8);
}
static bool isLfsPointer(const fs::path& p) {
    std::ifstream f(p, std::ios::binary);
    char b[40] = {};
    if (!f.read(b, 35)) return false;
    return std::string(b, 35).find("version https://git-lfs.github.com/spec") == 0;
}
static bool validWix(const fs::path& wix, uint64_t& count, std::string& why) {
    std::error_code ec;
    const uint64_t size=fs::file_size(wix,ec);
    if(ec || size<44) { why="WIX头不足44字节"; return false; }
    std::ifstream f(wix,std::ios::binary);
    unsigned char h[44]={};
    if(!f.read((char*)h,44)) { why="WIX头读取失败"; return false; }
    const uint32_t n=u32le(h+40);
    if(n==0 || n>2000000 || 44ull+(uint64_t)n*4ull>size) { why="WIX索引数量/长度异常"; return false; }
    count=n; return true;
}
static fs::path findSiblingWil(const fs::path& wix) {
    auto p=wix; p.replace_extension(".wil");
    if(fs::exists(p)) return p;
    std::error_code ec;
    for(fs::directory_iterator i(wix.parent_path(),ec),e;i!=e&&!ec;i.increment(ec))
        if(lower(i->path().stem().string())==lower(wix.stem().string()) &&
           lower(i->path().extension().string())==".wil") return i->path();
    return {};
}
static std::string scan(const std::string& root) {
    std::ostringstream out;
    try {
        fs::path base(root);
        if (!fs::is_directory(base)) return "错误：素材根目录不可访问: " + root;
        auto data=findCase(base,"data"), map=findCase(base,"map"), wav=findCase(base,"wav");
        out << "root=" << base.string() << "\n";
        out << "data=" << (data.empty()?"MISSING":data.string()) << "\n";
        out << "map=" << (map.empty()?"MISSING":map.string()) << "\n";
        out << "wav=" << (wav.empty()?"MISSING":wav.string()) << "\n";
        uint64_t wil=0,wix=0,wzl=0,wzx=0,mapFiles=0,validArchives=0,indexTotal=0,lfsPointers=0,badPairs=0;
        std::vector<fs::path> wixFiles, mapFilesList;
        auto countData=[&](const fs::path& dir) {
            if(dir.empty()) return;
            std::error_code ec;
            for(fs::recursive_directory_iterator i(dir,fs::directory_options::skip_permission_denied,ec),e;i!=e&&!ec;i.increment(ec)) {
                if(!i->is_regular_file(ec)) continue;
                auto ext=lower(i->path().extension().string());
                if(ext==".wil") { ++wil; if(isLfsPointer(i->path())) ++lfsPointers; }
                else if(ext==".wix") { ++wix; wixFiles.push_back(i->path()); }
                else if(ext==".wzl") ++wzl;
                else if(ext==".wzx") ++wzx;
            }
        };
        countData(data);
        if(!map.empty()) {
            std::error_code ec;
            for(fs::recursive_directory_iterator i(map,fs::directory_options::skip_permission_denied,ec),e;i!=e&&!ec;i.increment(ec))
                if(i->is_regular_file(ec) && lower(i->path().extension().string())==".map") { ++mapFiles; mapFilesList.push_back(i->path()); }
        }
        for(const auto& x:wixFiles) {
            uint64_t n=0; std::string why;
            if(!validWix(x,n,why)) { ++badPairs; continue; }
            auto wilPath=findSiblingWil(x);
            if(wilPath.empty() || isLfsPointer(wilPath) || fs::file_size(wilPath)<1080) { ++badPairs; continue; }
            ++validArchives; indexTotal+=n;
        }
        out << "WIL="<<wil<<" WIX="<<wix<<" WZL="<<wzl<<" WZX="<<wzx<<" MAP_FILES="<<mapFiles<<"\n";
        out << "valid_data_archives="<<validArchives<<" wix_indexes="<<indexTotal<<" lfs_pointer_wil="<<lfsPointers<<" invalid_pairs="<<badPairs<<"\n";
        if(!mapFilesList.empty()) {
            std::sort(mapFilesList.begin(),mapFilesList.end(),[](const fs::path&a,const fs::path&b){
                std::error_code ea,eb; return fs::file_size(a,ea)>fs::file_size(b,eb);
            });
            const auto mf=mapFilesList.front();
            const uint64_t sz=fs::file_size(mf);
            std::ifstream f(mf,std::ios::binary); unsigned char h[52]={};
            if(sz>=52 && f.read((char*)h,52)) {
                const uint32_t w=u16le(h), hh=u16le(h+2);
                const uint64_t cells=(uint64_t)w*hh, expected=52ull+cells*12ull;
                if(w>0 && hh>0 && w<=4096 && hh<=4096 && expected<=sz) {
                    out << "map_file="<<mf.filename().string()<<"\n";
                    out << "map_size="<<w<<"x"<<hh<<" tiles="<<cells<<" bytes="<<sz<<" format=classic52x12";
                    if(expected!=sz) out << " trailing_bytes="<<(sz-expected);
                    out << "\n";
                } else out << "map_parse_error=尺寸或文件长度不符合经典52字节头/12字节瓦片记录; file="<<mf.filename().string()<<" bytes="<<sz<<"\n";
            } else out << "map_parse_error=文件不足52字节或头读取失败\n";
        } else out << "map_parse_error=map目录中没有.map文件\n";
        if(lfsPointers) out << "原因提示：检测到Git LFS指针文件；必须下载真实WIL/WZL二进制，不能把约130字节的指针文本当素材。\n";
        if(validArchives==0) out << "原因提示：没有找到同时具备有效WIX索引与真实WIL数据的档案对。\n";
        out << "decoder=MAP_HEADER_AND_WIX_PROBE; WIL_PIXEL_DECODE=NOT_CONNECTED";
    } catch(const std::exception& e) {
        out << "scan_exception=" << e.what();
    }
    return out.str();
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_dongyimanhuang_mir2_GameActivity_nativeScan(JNIEnv* env, jclass, jstring root) {
    const char* p=env->GetStringUTFChars(root,nullptr);
    std::string result=scan(p?p:"");
    if(p) env->ReleaseStringUTFChars(root,p);
    return env->NewStringUTF(result.c_str());
}
