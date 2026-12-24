package client
import (
 "image/color"
 "math"
 "github.com/hajimehoshi/ebiten/v2"
 "github.com/hajimehoshi/ebiten/v2/ebitenutil"
 "github.com/hajimehoshi/ebiten/v2/inpututil"
 "github.com/hajimehoshi/ebiten/v2/vector"
 wire "github.com/guozi9999/marfago/clientprotocol"
 "github.com/we309608566/ybmir2/internal/clientflow"
)
type mobileHUDLayout struct { stickX,stickY,stickRadius float64; attackX,attackY,attackRadius float64; bigX,bigY,bigRadius float64; runX,runY,runRadius float64; skillX,skillY,skillRadius float64 }
func newMobileHUDLayout(width,height int) mobileHUDLayout {
 if width<=0 || height<=0 { return mobileHUDLayout{} }; short:=math.Min(float64(width),float64(height))
 return mobileHUDLayout{stickX:float64(width)*0.16,stickY:float64(height)*0.78,stickRadius:short*0.145,attackX:float64(width)*0.87,attackY:float64(height)*0.78,attackRadius:short*0.095,bigX:float64(width)*0.70,bigY:float64(height)*0.80,bigRadius:short*0.09,runX:float64(width)*0.72,runY:float64(height)*0.61,runRadius:short*0.065,skillX:float64(width)*0.87,skillY:float64(height)*0.58,skillRadius:short*0.065}
}
func insideMobileHUDCircle(x,y,cx,cy,radius float64) bool { return radius>0 && math.Hypot(x-cx,y-cy)<=radius }
func (g *Game) updateMobileHUDInput(controller *clientflow.Controller) {
 // TouchPosition is reported in Ebitengine logical screen coordinates. Use the same
 // active scene dimensions as Draw(screen), not the Android window's outside size.
 if g==nil || controller==nil { return }; width,height:=g.Layout(0,0); layout:=newMobileHUDLayout(width,height); if layout.attackRadius<=0 { return }
 g.mu.Lock(); g.pressedTouches=inpututil.AppendJustPressedTouchIDs(g.pressedTouches[:0]); pressed:=g.pressedTouches; g.mu.Unlock()
 for _,id:=range pressed { x,y:=ebiten.TouchPosition(id); fx,fy:=float64(x),float64(y)
  if insideMobileHUDCircle(fx,fy,layout.runX,layout.runY,layout.runRadius) { g.mu.Lock(); g.joystickRunning=!g.joystickRunning; g.mu.Unlock(); continue }
  if insideMobileHUDCircle(fx,fy,layout.skillX,layout.skillY,layout.skillRadius) { _=controller.ToggleThrustingSkill(); continue }
  if insideMobileHUDCircle(fx,fy,layout.bigX,layout.bigY,layout.bigRadius) { _=controller.Attack(uint16(wire.CMBigHit)); continue }; if insideMobileHUDCircle(fx,fy,layout.attackX,layout.attackY,layout.attackRadius) { _=controller.Attack(uint16(wire.CMHit)) }
 }
}
func (g *Game) drawMobileHUD(screen *ebiten.Image) {
 if g==nil || screen==nil { return }; bounds:=screen.Bounds(); layout:=newMobileHUDLayout(bounds.Dx(),bounds.Dy()); if layout.attackRadius<=0 { g.DisableJoystick(); return }; g.ConfigureJoystick(layout.stickX,layout.stickY,layout.stickRadius)
 base:=color.RGBA{R:18,G:22,B:27,A:150}; rim:=color.RGBA{R:184,G:157,B:111,A:220}; knob:=color.RGBA{R:91,G:103,B:111,A:220}
 vector.DrawFilledCircle(screen,float32(layout.stickX),float32(layout.stickY),float32(layout.stickRadius),base,true); vector.DrawFilledCircle(screen,float32(layout.stickX),float32(layout.stickY),float32(layout.stickRadius*0.91),rim,true); vector.DrawFilledCircle(screen,float32(layout.stickX),float32(layout.stickY),float32(layout.stickRadius*0.82),base,true)
 knobX,knobY:=layout.stickX,layout.stickY; g.mu.RLock(); captured,touchID:=g.hasJoystickTouch,g.activeJoystickTouch; running:=g.joystickRunning; g.mu.RUnlock()
 if captured { tx,ty:=ebiten.TouchPosition(touchID); dx,dy:=float64(tx)-layout.stickX,float64(ty)-layout.stickY; distance,maxOffset:=math.Hypot(dx,dy),layout.stickRadius*0.62; if distance>maxOffset && distance>0 { dx,dy=dx*maxOffset/distance,dy*maxOffset/distance }; knobX,knobY=knobX+dx,knobY+dy }
 vector.DrawFilledCircle(screen,float32(knobX),float32(knobY),float32(layout.stickRadius*0.34),knob,true); vector.DrawFilledCircle(screen,float32(knobX),float32(knobY),float32(layout.stickRadius*0.22),rim,true)
 attackFill:=color.RGBA{R:91,G:38,B:31,A:205}; vector.DrawFilledCircle(screen,float32(layout.attackX),float32(layout.attackY),float32(layout.attackRadius),rim,true); vector.DrawFilledCircle(screen,float32(layout.attackX),float32(layout.attackY),float32(layout.attackRadius*0.88),attackFill,true); ebitenutil.DebugPrintAt(screen,"ATK",int(layout.attackX)-10,int(layout.attackY)-4); vector.DrawFilledCircle(screen,float32(layout.bigX),float32(layout.bigY),float32(layout.bigRadius),rim,true); vector.DrawFilledCircle(screen,float32(layout.bigX),float32(layout.bigY),float32(layout.bigRadius*0.88),color.RGBA{R:83,G:63,B:34,A:215},true); ebitenutil.DebugPrintAt(screen,"BIG",int(layout.bigX)-10,int(layout.bigY)-4)
 runFill:=color.RGBA{R:61,G:69,B:54,A:210}; if running { runFill=color.RGBA{R:104,G:92,B:47,A:230} }; vector.DrawFilledCircle(screen,float32(layout.runX),float32(layout.runY),float32(layout.runRadius),rim,true); vector.DrawFilledCircle(screen,float32(layout.runX),float32(layout.runY),float32(layout.runRadius*0.86),runFill,true)
 if running { ebitenutil.DebugPrintAt(screen,"RUN",int(layout.runX)-10,int(layout.runY)-4) } else { ebitenutil.DebugPrintAt(screen,"WALK",int(layout.runX)-13,int(layout.runY)-4) }
 g.mu.RLock(); controller:=g.controller; g.mu.RUnlock(); thrusting:=false; if controller!=nil { thrusting=controller.PlayerEntry().ThrustingEnabled }; skillFill:=color.RGBA{R:57,G:58,B:68,A:210}; if thrusting { skillFill=color.RGBA{R:122,G:83,B:34,A:235} }; vector.DrawFilledCircle(screen,float32(layout.skillX),float32(layout.skillY),float32(layout.skillRadius),rim,true); vector.DrawFilledCircle(screen,float32(layout.skillX),float32(layout.skillY),float32(layout.skillRadius*0.86),skillFill,true); label:="THRUST"; if thrusting { label="THRUST+" }; ebitenutil.DebugPrintAt(screen,label,int(layout.skillX)-22,int(layout.skillY)-4)
}
