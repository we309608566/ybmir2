#pragma once
#include <cstddef>
#include <cstdint>
#include <vector>
enum MirPacketId : uint16_t { PKT_LOGIN_REQ=1, PKT_LOGIN_ACK=2, PKT_SERVER_LIST=3, PKT_CHAR_LIST=4, PKT_SELECT_SERVER_REQ=5, PKT_ENTER_GAME_REQ=6 };
struct MirPacket { uint16_t id{}; std::vector<uint8_t> body; };
std::vector<uint8_t> encodePacket(uint16_t id,const std::vector<uint8_t>& body);
bool decodePacket(const uint8_t* data,size_t len,MirPacket& out);
