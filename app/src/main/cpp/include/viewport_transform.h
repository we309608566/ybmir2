#pragma once
struct ViewportTransform { float scale{1},offsetX{0},offsetY{0}; bool valid() const; float baseToScreenX(float x) const; float baseToScreenY(float y) const; float screenToBaseX(float x) const; float screenToBaseY(float y) const; };
