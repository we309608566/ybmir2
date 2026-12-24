package client
import "testing"
func TestMobileHUDLayoutScalesWithLogicalSurface(t *testing.T) {
 small:=newMobileHUDLayout(800,445); large:=newMobileHUDLayout(1600,890)
 if small.stickX*2!=large.stickX || small.stickY*2!=large.stickY || small.stickRadius*2!=large.stickRadius || small.attackX*2!=large.attackX || small.attackRadius*2!=large.attackRadius || small.runY*2!=large.runY || small.skillX*2!=large.skillX || small.skillY*2!=large.skillY || small.skillRadius*2!=large.skillRadius { t.Fatalf("layout did not scale: small=%+v large=%+v",small,large) }
 if small.stickRadius<=0 || small.attackRadius<=0 || small.runRadius<=0 || small.skillRadius<=0 { t.Fatalf("invalid radii: %+v",small) }
}
func TestMobileHUDHitTargetsMatchRenderedCenters(t *testing.T) {
 layout:=newMobileHUDLayout(800,445)
 cases:=[]struct{name string;x,y,cx,cy,r float64}{{"stick",layout.stickX,layout.stickY,layout.stickX,layout.stickY,layout.stickRadius},{"attack",layout.attackX,layout.attackY,layout.attackX,layout.attackY,layout.attackRadius},{"big",layout.bigX,layout.bigY,layout.bigX,layout.bigY,layout.bigRadius},{"run",layout.runX,layout.runY,layout.runX,layout.runY,layout.runRadius},{"skill",layout.skillX,layout.skillY,layout.skillX,layout.skillY,layout.skillRadius}}
 for _,tc:=range cases { t.Run(tc.name,func(t *testing.T) { if !insideMobileHUDCircle(tc.x,tc.y,tc.cx,tc.cy,tc.r) { t.Fatal("control center misses hit target") }; if insideMobileHUDCircle(tc.cx+tc.r+1,tc.cy,tc.cx,tc.cy,tc.r) { t.Fatal("outside point accepted") } }) }
}
func TestMobileHUDLayoutRejectsInvalidSurface(t *testing.T) { if got:=newMobileHUDLayout(0,445); got.attackRadius!=0 { t.Fatalf("invalid layout: %+v",got) } }
