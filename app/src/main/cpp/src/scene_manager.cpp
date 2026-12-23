#include "scene_manager.h"
void SceneManager::handleTap(float x,float y){GuiControl*c=nullptr;if(gui.hitTest(vp,x,y,c)&&c)lastAction=c->name;}
