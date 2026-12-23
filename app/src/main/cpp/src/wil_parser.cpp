#include "wil_parser.h"
bool WilParser::open(const std::string&,const std::string&){frames_.clear();error_="WIL/WIX parsing disabled: exact anniversary format and index structure not verified from original source and target assets";return false;}
const WilFrame* WilParser::getFrame(int n)const{return n<0||static_cast<size_t>(n)>=frames_.size()?nullptr:&frames_[static_cast<size_t>(n)];}
