#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>
#include <cctype>
#include <filesystem>
#include <sstream>

namespace fs = std::filesystem;
static std::string lower(std::string s) {
    std::transform(s.begin(), s.end(), s.begin(), [](unsigned char c){ return (char)std::tolower(c); });
    return s;
}
static fs::path findCase(const fs::path& parent, const std::string& name) {
    std::error_code ec;
    if (!fs::is_directory(parent, ec)) return {};
    for (fs::directory_iterator it(parent, ec), end; !ec && it != end; it.increment(ec)) {
        if (lower(it->path().filename().string()) == lower(name)) return it->path();
    }
    return {};
}
static std::string scan(const std::string& root) {
    std::ostringstream out;
    fs::path base(root);
    if (!fs::is_directory(base)) return "素材根目录不可访问: " + root;
    auto data=findCase(base,"data"), map=findCase(base,"map"), wav=findCase(base,"wav");
    out << "root=" << base.string() << "\\n";
    out << "data=" << (data.empty()?"MISSING":data.string()) << "\\n";
    out << "map=" << (map.empty()?"MISSING":map.string()) << "\\n";
    out << "wav=" << (wav.empty()?"MISSING":wav.string()) << "\\n";
    int wil=0,wix=0,wzl=0,wzx=0,maps=0;
    auto countExt=[&](const fs::path& dir, bool recursive) {
        if (dir.empty()) return;
        std::error_code ec;
        auto count=[&](const fs::directory_entry& e) {
            if (!e.is_regular_file(ec)) return;
            auto ext=lower(e.path().extension().string());
            if(ext==".wil") ++wil; else if(ext==".wix") ++wix;
            else if(ext==".wzl") ++wzl; else if(ext==".wzx") ++wzx;
            else if(ext==".map") ++maps;
        };
        if(recursive) for(fs::recursive_directory_iterator i(dir,fs::directory_options::skip_permission_denied,ec),e;i!=e&&!ec;i.increment(ec)) count(*i);
        else for(fs::directory_iterator i(dir,ec),e;i!=e&&!ec;i.increment(ec)) count(*i);
    };
    countExt(data,true); countExt(map,true);
    out << "wil="<<wil<<" wix="<<wix<<" wzl="<<wzl<<" wzx="<<wzx<<" mapFiles="<<maps<<"\\n";
    out << "decoder=FORMAT_PROBE_ONLY";
    return out.str();
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_dongyimanhuang_mir2_GameActivity_nativeScan(JNIEnv* env, jclass, jstring root) {
    const char* p=env->GetStringUTFChars(root,nullptr);
    std::string result=scan(p?p:"");
    if(p) env->ReleaseStringUTFChars(root,p);
    return env->NewStringUTF(result.c_str());
}