#pragma once
#include "gui_parser.h"
#include "wil_parser.h"
enum SceneId{SCENE_SPLASH,SCENE_LOGIN,SCENE_SERVER_SELECT,SCENE_CHAR_SELECT};
struct LoginInputState{std::string account,password;};
class SceneManager{public: SceneId currentScene{SCENE_LOGIN}; GuiParser gui; ViewportTransform vp; WilParser sprites; LoginInputState input; std::string lastAction; void handleTap(float x,float y);};
