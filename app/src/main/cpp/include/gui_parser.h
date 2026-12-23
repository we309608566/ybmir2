#pragma once
#include <string>
#include <vector>
#include "viewport_transform.h"
struct GuiControl { std::string name; int frameRef{-1}; float controlBaseAnchorX{},controlBaseAnchorY{}; float spriteOriginX{},spriteOriginY{}; float hotX{},hotY{},hotW{},hotH{}; bool isInputBox{false}; };
class GuiParser { public: std::vector<GuiControl> controls; bool loadIni(const std::string& path); bool loadIniText(const std::string& text); bool hitTest(const ViewportTransform& vp,float sx,float sy,GuiControl*& out) const; };
