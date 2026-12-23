#pragma once
#include <atomic>
#include <cstdint>
#include <mutex>
#include <queue>
#include <string>
#include <thread>
#include "mir_packet.h"
class NetClient { public: enum State{IDLE,CONNECTING,CONNECTED,DISCONNECTED,ERROR}; ~NetClient(); bool connectTo(const std::string& host,uint16_t port); void stop(); bool sendPacket(const MirPacket& p); bool popRecv(MirPacket& p); State state() const{return state_.load();} private: void ioLoop(); std::atomic<State> state_{IDLE}; std::atomic<bool> running_{false}; int fd_{-1}; std::thread worker_; std::mutex txMutex_,rxMutex_; std::queue<MirPacket> tx_,rx_; };
