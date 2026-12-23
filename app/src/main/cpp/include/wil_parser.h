#pragma once
#include <cstdint>
#include <string>
#include <vector>
struct WilFrame { int width{},height{}; int16_t spriteOriginX{},spriteOriginY{}; std::vector<uint8_t> pixels; };
class WilParser { public: bool open(const std::string& wilPath,const std::string& wixPath); const WilFrame* getFrame(int n) const; const std::string& error() const{return error_;} private: std::string error_; std::vector<WilFrame> frames_; };
