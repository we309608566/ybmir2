#pragma once
#include "net_client.h"
class LoginStateMachine{public: enum Step{ST_IDLE,ST_CONNECTING,ST_WAIT_LOGIN_ACK,ST_SERVER_LIST,ST_CHAR_LIST,ST_ERROR}; Step step{ST_IDLE}; std::string lastError; bool startLogin(const std::string& host,uint16_t port,const std::vector<uint8_t>& account,const std::vector<uint8_t>& password); void poll(); private: NetClient net_;};
