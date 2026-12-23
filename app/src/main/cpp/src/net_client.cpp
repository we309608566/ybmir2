#include "net_client.h"
#include "mir_packet.h"
#include <arpa/inet.h>
#include <sys/socket.h>
#include <sys/select.h>
#include <unistd.h>
#include <cerrno>
NetClient::~NetClient(){stop();}
bool NetClient::connectTo(const std::string&h,uint16_t p){stop();state_=CONNECTING;int s=socket(AF_INET,SOCK_STREAM,0);if(s<0){state_=ERROR;return false;}sockaddr_in a{};a.sin_family=AF_INET;a.sin_port=htons(p);if(inet_pton(AF_INET,h.c_str(),&a.sin_addr)!=1||::connect(s,reinterpret_cast<sockaddr*>(&a),sizeof(a))!=0){close(s);state_=ERROR;return false;}fd_=s;running_=true;state_=CONNECTED;worker_=std::thread(&NetClient::ioLoop,this);return true;}
void NetClient::stop(){running_=false;if(fd_>=0){shutdown(fd_,SHUT_RDWR);close(fd_);fd_=-1;}if(worker_.joinable())worker_.join();if(state_!=IDLE)state_=DISCONNECTED;}
bool NetClient::sendPacket(const MirPacket&p){if(state_!=CONNECTED)return false;std::lock_guard<std::mutex>l(txMutex_);tx_.push(p);return true;}
bool NetClient::popRecv(MirPacket&p){std::lock_guard<std::mutex>l(rxMutex_);if(rx_.empty())return false;p=std::move(rx_.front());rx_.pop();return true;}
void NetClient::ioLoop(){std::vector<uint8_t>acc;uint8_t b[2048];while(running_){fd_set r,w;FD_ZERO(&r);FD_ZERO(&w);FD_SET(fd_,&r);{std::lock_guard<std::mutex>l(txMutex_);if(!tx_.empty())FD_SET(fd_,&w);}timeval tv{0,100000};int z=select(fd_+1,&r,&w,nullptr,&tv);if(z<0){if(errno==EINTR)continue;state_=ERROR;break;}if(FD_ISSET(fd_,&w)){MirPacket p;{std::lock_guard<std::mutex>l(txMutex_);if(tx_.empty())continue;p=std::move(tx_.front());tx_.pop();}auto o=encodePacket(p.id,p.body);size_t off=0;while(off<o.size()){auto n=send(fd_,o.data()+off,o.size()-off,0);if(n<=0){state_=ERROR;running_=false;break;}off+=static_cast<size_t>(n);}}if(FD_ISSET(fd_,&r)){auto n=recv(fd_,b,sizeof(b),0);if(n<=0){state_=DISCONNECTED;running_=false;break;}acc.insert(acc.end(),b,b+n);while(acc.size()>=3){uint16_t len=static_cast<uint16_t>(acc[0]|(static_cast<uint16_t>(acc[1])<<8));if(len<1){state_=ERROR;running_=false;break;}size_t full=2+len;if(acc.size()<full)break;MirPacket p;if(!decodePacket(acc.data(),full,p)){state_=ERROR;running_=false;break;}{std::lock_guard<std::mutex>l(rxMutex_);rx_.push(std::move(p));}acc.erase(acc.begin(),acc.begin()+full);}}}if(state_==CONNECTED)state_=DISCONNECTED;}
