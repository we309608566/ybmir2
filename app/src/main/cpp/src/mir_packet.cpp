#include "mir_packet.h"
std::vector<uint8_t> encodePacket(uint16_t id,const std::vector<uint8_t>& body){if(id>255||body.size()>65534)return {};uint16_t n=static_cast<uint16_t>(body.size()+1);std::vector<uint8_t> o(2+n);o[0]=n&255;o[1]=n>>8;o[2]=static_cast<uint8_t>(id);for(size_t i=0;i<body.size();++i)o[i+3]=body[i];return o;}
bool decodePacket(const uint8_t* d,size_t len,MirPacket& out){if(!d||len<3)return false;uint16_t n=static_cast<uint16_t>(d[0]|(static_cast<uint16_t>(d[1])<<8));if(n<1||len!=static_cast<size_t>(n)+2)return false;out.id=d[2];out.body.assign(d+3,d+len);return true;}
