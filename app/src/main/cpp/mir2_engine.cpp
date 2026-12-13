#include <memory>
#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>
#include <cctype>
#include <filesystem>
#include <fstream>
#include <sstream>
#include <cstdint>
#include <thread>
#include <mutex>
#include <deque>
#include <chrono>
#include <cmath>
#include <atomic>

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
    std::ifstream f(p, std::ios::binary); char b[40] = {};
    if (!f.read(b, 35)) return false;
    return std::string(b, 35).find("version https://git-lfs.github.com/spec") == 0;
}
static bool validWix(const fs::path& wix,const fs::path& wil,uint64_t& count,std::string& why) {
    std::error_code ec; const uint64_t size=fs::file_size(wix,ec);
    if(ec || size<48) { why="WIX头不足48字节"; return false; }
    std::ifstream wf(wil,std::ios::binary); unsigned char wh[60]={};
    if(!wf.read((char*)wh,60)){why="WIL头不足60字节";return false;}
    const bool modern=u32le(wh+56)!=0;
    const uint64_t header=modern?52:48;
    std::ifstream f(wix,std::ios::binary); unsigned char h[52]={};
    if(size<header || !f.read((char*)h,(std::streamsize)header)){why="WIX头读取失败";return false;}
    const uint32_t n=u32le(h+44);
    if(n==0 || n>2000000 || header+(uint64_t)n*4ull>size) { why="WIX索引数量/长度异常"; return false; }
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

struct WorldCommand { int type=0; float x=0,y=0; int dir=0,action=0; };
struct Mob { int id=0,hp=60,maxHp=60; float x=0,y=0; int state=0; };
struct Loot { int id=0,item=1001,count=1; float x=0,y=0; };
class LocalM2World {
    std::atomic<bool> running{false}; std::thread worker;
    std::mutex mutex; std::deque<WorldCommand> commands; std::deque<std::string> events;
    std::vector<uint8_t> blocked; int mapW=0,mapH=0;
    float px=20,py=20; int hp=100,mp=50,maxHp=100,maxMp=50,level=1,exp=0,dir=0,action=0;
    std::vector<Mob> mobs; std::vector<Loot> loot; int nextMob=1,nextLoot=1,respawnTick=0;
    void event(const std::string& s){ if(events.size()>80)events.pop_front(); events.push_back(s); }
    bool walkable(int x,int y) const {
        if(mapW<=0||mapH<=0)return x>=0&&y>=0&&x<256&&y<256;
        if(x<0||y<0||x>=mapW||y>=mapH)return false;
        return blocked.empty() || !blocked[(size_t)y*mapW+x];
    }
    void loadMap(const fs::path& root,const std::string& name) {
        fs::path dir=findCase(root,"map"); if(dir.empty())return;
        fs::path file;
        if(!name.empty()) {
            std::error_code ec;
            for(fs::recursive_directory_iterator i(dir,fs::directory_options::skip_permission_denied,ec),e;i!=e&&!ec;i.increment(ec))
                if(i->is_regular_file(ec)&&lower(i->path().filename().string())==lower(name)){file=i->path();break;}
        }
        if(file.empty()) {
            std::error_code ec;
            for(fs::recursive_directory_iterator i(dir,fs::directory_options::skip_permission_denied,ec),e;i!=e&&!ec;i.increment(ec))
                if(i->is_regular_file(ec)&&lower(i->path().extension().string())==".map"){file=i->path();break;}
        }
        if(file.empty())return;
        std::ifstream f(file,std::ios::binary); f.seekg(0,std::ios::end); auto len=f.tellg(); f.seekg(0);
        if(len<52)return;
        unsigned char h[52]={}; if(!f.read((char*)h,52))return;
        int w=u16le(h),hh=u16le(h+2); uint64_t cells=(uint64_t)w*hh;
        if(w<1||hh<1||w>4096||hh>4096||cells>2000000)return;
        uint64_t payload=(uint64_t)len-52;if(payload%cells!=0)return;int recordSize=(int)(payload/cells);if(recordSize!=12&&recordSize!=14)return;
        std::vector<uint8_t> b((size_t)cells,0); unsigned char rec[14];
        for(int x=0;x<w;x++)for(int y=0;y<hh;y++){
            if(!f.read((char*)rec,recordSize))return;
            uint16_t a=u16le(rec),o=u16le(rec+4);
            const size_t idx=(size_t)(hh-1-y)*w+x;
            b[idx]=((a|o)&0x8000)?1:0;
        }
        mapW=w;mapH=hh;blocked.swap(b);
        if(px<=0||py<=0||px>=mapW||py>=mapH){px=mapW/2.0f;py=mapH/2.0f;}
        event("MAP_CORE_LOADED:"+file.filename().string());
    }
    void spawnInitial(){
        if(!mobs.empty())return;
        const float fx=(dir==2||dir==3||dir==1)?1.0f:((dir==6||dir==5||dir==7)?-1.0f:0.0f);
        const float fy=(dir==4||dir==3||dir==5)?1.0f:((dir==0||dir==1||dir==7)?-1.0f:0.0f);
        const float candidates[4][2]={{px+fx*1.6f,py+fy*1.6f},{px+fx*2.4f,py+fy*2.4f},{px+fx*1.5f-fy,py+fy*1.5f+fx},{px+fx*1.5f+fy,py+fy*1.5f-fx}};
        for(int i=0;i<4&&mobs.size()<2;i++){int tx=(int)std::lround(candidates[i][0]),ty=(int)std::lround(candidates[i][1]);if(!walkable(tx,ty))continue;Mob m;m.id=nextMob++;m.x=candidates[i][0];m.y=candidates[i][1];mobs.push_back(m);}
        if(mobs.empty()){Mob m;m.id=nextMob++;m.x=px+1.0f;m.y=py;mobs.push_back(m);}
        event("MOB_SPAWN:"+std::to_string(mobs.size()));
    }
    void attackNearest(int damage,float range,const std::string& label) {
        float fx=0,fy=-1;
        switch(dir&7){case 1:fx=.7071f;fy=-.7071f;break;case 2:fx=1;fy=0;break;case 3:fx=.7071f;fy=.7071f;break;case 4:fx=0;fy=1;break;case 5:fx=-.7071f;fy=.7071f;break;case 6:fx=-1;fy=0;break;case 7:fx=-.7071f;fy=-.7071f;break;default:break;}
        int best=-1;float dist=999;
        for(size_t i=0;i<mobs.size();i++){float dx=mobs[i].x-px,dy=mobs[i].y-py,d=std::hypot(dx,dy);float facing=d>0.001f?(dx*fx+dy*fy)/d:-1;if(d<=range&&facing>=0.20f&&d<dist){dist=d;best=(int)i;}}
        if(best<0){event(mobs.empty()?"ATTACK_MISS:NO_TARGET_NEARBY":"ATTACK_MISS:NO_TARGET_IN_FRONT");return;}
        Mob& m=mobs[(size_t)best];m.hp-=damage;
        event("ATTACK_ACTION:"+label+":MOB_"+std::to_string(m.id)+":DAMAGE_"+std::to_string(damage)+":HP_"+std::to_string(std::max(0,m.hp)));
        if(m.hp<=0){
            event("MOB_DEAD:"+std::to_string(m.id));Loot l;l.id=nextLoot++;l.x=m.x;l.y=m.y;loot.push_back(l);
            exp+=20;event("DROP:ITEM_1001");
            while(exp>=level*100){exp-=level*100;level++;maxHp+=10;maxMp+=5;hp=maxHp;mp=maxMp;event("LEVEL_UP:"+std::to_string(level));}
            mobs.erase(mobs.begin()+best);
        }
    }
    void handle(const WorldCommand& c) {
        if(c.type==1){
            int tx=(int)std::lround(c.x),ty=(int)std::lround(c.y);
            float dx=c.x-px,dy=c.y-py;
            if(std::fabs(dx)>0.9f||std::fabs(dy)>0.9f){event("MOVE_REJECT:STEP");return;}
            bool occupied=false;for(const auto& m:mobs)if((int)std::lround(m.x)==tx&&(int)std::lround(m.y)==ty){occupied=true;break;}
            if(walkable(tx,ty)&&!occupied){px=c.x;py=c.y;dir=c.dir;action=c.action;}
            else {action=0;event("MOVE_REJECT:BLOCKED");}
        } else if(c.type==2) {
            attackNearest(25,2.4f,"HIT");
        } else if(c.type==4) {
            if(mp<10){event("SKILL_REJECT:NO_MP");return;}
            mp-=10;attackNearest(40,4.5f,"SKILL_HIT");
        } else if(c.type==3) {
            for(size_t i=0;i<loot.size();i++)if(std::hypot(loot[i].x-px,loot[i].y-py)<=1.6f){event("PICKUP:ITEM_"+std::to_string(loot[i].item)+":COUNT_"+std::to_string(loot[i].count));loot.erase(loot.begin()+i);return;} event("PICKUP_MISS:NO_ITEM_NEARBY");
        }
    }
    void tick(){
        for(auto& m:mobs){
            float d=std::hypot(px-m.x,py-m.y);
            if(d<8.0f&&d>1.2f){float nx=m.x+(px-m.x)/d*0.12f,ny=m.y+(py-m.y)/d*0.12f;if(walkable((int)std::lround(nx),(int)std::lround(ny))){m.x=nx;m.y=ny;}m.state=1;}
            else if(d<=1.2f){hp=std::max(1,hp-1);m.state=2;}
            else m.state=0;
        }
        ++respawnTick;
        if(mobs.size()<3 && respawnTick>=50){respawnTick=0;Mob m;m.id=nextMob++;m.x=px+5;m.y=py+4;if(walkable((int)m.x,(int)m.y)){mobs.push_back(m);event("MOB_RESPAWN:"+std::to_string(m.id));}}
    }
    void loop(){
        while(running.load()){
            {
                std::lock_guard<std::mutex> g(mutex);
                while(!commands.empty()){WorldCommand c=commands.front();commands.pop_front();handle(c);}
                tick();
            }
            std::this_thread::sleep_for(std::chrono::milliseconds(100));
        }
    }
public:
    ~LocalM2World(){stop();}
    void start(const fs::path& root,const std::string& mapName,float x,float y,int savedHp,int savedMp,int savedExp,int savedLevel,int savedMaxHp,int savedMaxMp){
        stop();px=x;py=y;maxHp=std::max(1,savedMaxHp);maxMp=std::max(0,savedMaxMp);hp=std::max(1,std::min(maxHp,savedHp));mp=std::max(0,std::min(maxMp,savedMp));exp=std::max(0,savedExp);level=std::max(1,savedLevel);mobs.clear();loot.clear();blocked.clear();mapW=mapH=0;nextMob=nextLoot=1;respawnTick=0;
        loadMap(root,mapName);spawnInitial();event("M2_WORLD_THREAD_STARTED");running=true;worker=std::thread(&LocalM2World::loop,this);
    }
    void stop(){if(running.exchange(false)&&worker.joinable())worker.join();else if(worker.joinable())worker.join();}
    void send(WorldCommand c){std::lock_guard<std::mutex> g(mutex);if(commands.size()<256)commands.push_back(c);}
    std::string poll(){
        std::ostringstream o;std::lock_guard<std::mutex> g(mutex);
        o<<px<<","<<py<<","<<hp<<","<<mp<<","<<mobs.size()<<","<<loot.size()<<","<<exp<<","<<level<<","<<maxHp<<","<<maxMp<<"|";
        bool first=true;while(!events.empty()){if(!first)o<<";";first=false;o<<events.front();events.pop_front();}
        o<<"|";first=true;for(const auto& m:mobs){if(!first)o<<";";first=false;o<<m.x<<","<<m.y<<","<<std::max(0,m.hp)<<","<<m.maxHp;}
        o<<"|";first=true;for(const auto& l:loot){if(!first)o<<";";first=false;o<<l.x<<","<<l.y;}
        return o.str();
    }
};
static std::mutex gWorldMutex;
static std::unique_ptr<LocalM2World> gWorld;
static LocalM2World* world(){std::lock_guard<std::mutex> g(gWorldMutex);if(!gWorld)gWorld=std::make_unique<LocalM2World>();return gWorld.get();}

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
            auto wilPath=findSiblingWil(x);
            if(wilPath.empty() || isLfsPointer(wilPath) || !validWix(x,wilPath,n,why)) { ++badPairs; continue; }
            if(fs::file_size(wilPath)<1080) { ++badPairs; continue; }
            ++validArchives; indexTotal+=n;
        }
        out << "WIL="<<wil<<" WIX="<<wix<<" WZL="<<wzl<<" WZX="<<wzx<<" MAP_FILES="<<mapFiles<<"\n";
        out << "valid_data_archives="<<validArchives<<" wix_indexes="<<indexTotal<<" lfs_pointer_wil="<<lfsPointers<<" invalid_pairs="<<badPairs<<"\n";
        if(!mapFilesList.empty()) {
            std::sort(mapFilesList.begin(),mapFilesList.end(),[](const fs::path&a,const fs::path&b){
                std::error_code ea,eb; return fs::file_size(a,ea)>fs::file_size(b,eb);
            });
            const auto mf=mapFilesList.front();const uint64_t sz=fs::file_size(mf);
            std::ifstream f(mf,std::ios::binary); unsigned char h[52]={};
            if(sz>=52 && f.read((char*)h,52)) {
                const uint32_t w=u16le(h), hh=u16le(h+2);const uint64_t cells=(uint64_t)w*hh, expected=52ull+cells*12ull;
                if(w>0 && hh>0 && w<=4096 && hh<=4096 && expected<=sz) {
                    out << "map_file="<<mf.filename().string()<<"\n";
                    out << "map_size="<<w<<"x"<<hh<<" tiles="<<cells<<" bytes="<<sz<<" format=classic52x12";
                    if(expected!=sz) out << " trailing_bytes="<<(sz-expected);out << "\n";
                } else out << "map_parse_error=尺寸或文件长度不符合经典52字节头/12字节瓦片记录; file="<<mf.filename().string()<<" bytes="<<sz<<"\n";
            } else out << "map_parse_error=文件不足52字节或头读取失败\n";
        } else out << "map_parse_error=map目录中没有.map文件\n";
        if(lfsPointers) out << "原因提示：检测到Git LFS指针文件；必须下载真实WIL/WZL二进制，不能把约130字节的指针文本当素材。\n";
        if(validArchives==0) out << "原因提示：没有找到同时具备有效WIX索引与真实WIL数据的档案对。\n";
        out << "decoder=MAP_TILE_FIELDS_AND_WIX_INDEX_VALIDATION; WIL_WZL_PIXEL_DECODE=NOT_CONNECTED";
    } catch(const std::exception& e) { out << "scan_exception=" << e.what(); }
    return out.str();
}
extern "C" JNIEXPORT jstring JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativeScan(JNIEnv* env,jclass,jstring root) {
    const char* p=env->GetStringUTFChars(root,nullptr);std::string r=scan(p?p:"");if(p)env->ReleaseStringUTFChars(root,p);return env->NewStringUTF(r.c_str());
}
extern "C" JNIEXPORT void JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativeStartWorld(JNIEnv* env,jclass,jstring root,jstring mapName,jfloat x,jfloat y,jint hp,jint mp,jint exp,jint level,jint maxHp,jint maxMp) {
    const char* r=env->GetStringUTFChars(root,nullptr);const char* m=env->GetStringUTFChars(mapName,nullptr);
    world()->start(fs::path(r?r:""),m?m:"",x,y,hp,mp,exp,level,maxHp,maxMp);
    if(m)env->ReleaseStringUTFChars(mapName,m);if(r)env->ReleaseStringUTFChars(root,r);
}
extern "C" JNIEXPORT void JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativeMoveWorld(JNIEnv*,jclass,jfloat x,jfloat y,jint dir,jint action) { world()->send({1,x,y,dir,action}); }
extern "C" JNIEXPORT void JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativeAttackWorld(JNIEnv*,jclass) { world()->send({2,0,0,0,0}); }
extern "C" JNIEXPORT void JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativePickupWorld(JNIEnv*,jclass) { world()->send({3,0,0,0,0}); }
extern "C" JNIEXPORT void JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativeSkillWorld(JNIEnv*,jclass) { world()->send({4,0,0,0,0}); }
extern "C" JNIEXPORT jstring JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativePollWorld(JNIEnv* env,jclass) { auto s=world()->poll();return env->NewStringUTF(s.c_str()); }
extern "C" JNIEXPORT void JNICALL Java_com_dongyimanhuang_mir2_GameActivity_nativeStopWorld(JNIEnv*,jclass) { world()->stop(); }
