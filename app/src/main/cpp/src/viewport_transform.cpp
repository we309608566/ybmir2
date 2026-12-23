#include "viewport_transform.h"
#include <cmath>
bool ViewportTransform::valid()const{return std::isfinite(scale)&&scale>0&&std::isfinite(offsetX)&&std::isfinite(offsetY);}
float ViewportTransform::baseToScreenX(float x)const{return x*scale+offsetX;} float ViewportTransform::baseToScreenY(float y)const{return y*scale+offsetY;}
float ViewportTransform::screenToBaseX(float x)const{return valid()?(x-offsetX)/scale:0;} float ViewportTransform::screenToBaseY(float y)const{return valid()?(y-offsetY)/scale:0;}
