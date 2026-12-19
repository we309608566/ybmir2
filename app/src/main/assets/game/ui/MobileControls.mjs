// Compact 996-inspired MIR2 mobile controls.
// Original game actions are reused; the mobile layout only changes presentation and hit targets.
import { MOBILE_LAYOUT } from './MobileLayout.mjs';

const PASSIVE = new Set([3, 4, 7, 12]);

export class MobileControls {
  constructor(scene) {
    this.scene = scene;
    this.root = null;
    this.joyPointer = null;
    this.running = false;
  }

  mount() {
    if (this.root || !this.scene.hudEl) return;
    this._style();
    const root = document.createElement('div');
    root.className = 'mir2-touch-layer';
    root.style.cssText = 'position:absolute;inset:0;width:800px;height:600px;pointer-events:none;z-index:80;touch-action:none;';
    this.root = root;
    this.scene.hudEl.appendChild(root);
    this._joystick();
    this._runToggle();
    this._placeQuickSlots();
    this._skills();
    this._attackAndPickup();
    const touch = (window.matchMedia && window.matchMedia('(pointer:coarse)').matches) || navigator.maxTouchPoints > 0;
    root.style.display = touch ? 'block' : 'none';
  }

  _style() {
    if (document.getElementById('mir2-touch-style')) return;
    const style = document.createElement('style');
    style.id = 'mir2-touch-style';
    style.textContent = `
      .mir2-touch-layer .touch-key {
        position:absolute;box-sizing:border-box;display:flex;align-items:center;justify-content:center;
        color:#eee2c5;font: bold 12px SimSun,serif;text-shadow:1px 1px 2px #000;
        background:rgba(27,25,22,.62);border:1px solid rgba(190,165,120,.58);
        border-radius:5px;box-shadow:inset 0 0 0 1px rgba(0,0,0,.35);
        padding:0;pointer-events:auto;touch-action:none;-webkit-tap-highlight-color:transparent;
      }
      .mir2-touch-layer .touch-key:active {background:rgba(110,83,48,.78);}
      .mir2-touch-layer .touch-joy {
        position:absolute;border-radius:50%;box-sizing:border-box;
        background:rgba(25,25,24,.22);border:1px solid rgba(225,215,190,.42);
        pointer-events:auto;touch-action:none;
      }
      .mir2-touch-layer .touch-joy-knob {
        position:absolute;width:34px;height:34px;left:50%;top:50%;margin:-17px 0 0 -17px;
        border-radius:50%;background:rgba(190,177,151,.48);border:1px solid rgba(245,235,210,.5);
        pointer-events:none;
      }
      .mir2-touch-layer .touch-skill {width:38px;height:38px;border-radius:4px;font-size:11px;}
      .mir2-touch-layer .touch-main {width:54px;height:54px;border-radius:50%;font-size:13px;}
    `;
    document.head.appendChild(style);
  }

  _button(label, x, y, w, h, action, cls='touch-key', title=label) {
    const b=document.createElement('button');
    b.type='button'; b.className=cls; b.textContent=label; b.title=title;
    b.style.left=x+'px'; b.style.top=y+'px'; b.style.width=w+'px'; b.style.height=h+'px';
    b.addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();try{b.setPointerCapture(e.pointerId);}catch(_){} action(e);});
    this.root.appendChild(b); return b;
  }

  _joystick() {
    const c=MOBILE_LAYOUT.joystick;
    const joy=document.createElement('div'); joy.className='touch-joy';
    Object.assign(joy.style,{left:c.left+'px',top:c.top+'px',width:c.size+'px',height:c.size+'px'});
    const knob=document.createElement('div'); knob.className='touch-joy-knob'; joy.appendChild(knob); this.root.appendChild(joy);
    const update=e=>{
      const r=joy.getBoundingClientRect(), sx=c.size/r.width, sy=c.size/r.height;
      let dx=(e.clientX-(r.left+r.width/2))*sx,dy=(e.clientY-(r.top+r.height/2))*sy;
      const len=Math.hypot(dx,dy),max=c.travel;
      if(len>max){dx=dx/len*max;dy=dy/len*max;}
      knob.style.transform=`translate(${dx}px,${dy}px)`;
      if(len<6)return;
      const ax=Math.abs(dx),ay=Math.abs(dy);
      let gx=0,gy=0;
      if(ax>ay*1.45)gx=Math.sign(dx);
      else if(ay>ax*1.45)gy=Math.sign(dy);
      else{gx=Math.sign(dx);gy=Math.sign(dy);}
      const dirs={'0,-1':0,'1,-1':1,'1,0':2,'1,1':3,'0,1':4,'-1,1':5,'-1,0':6,'-1,-1':7};
      this.scene._mouseDir=dirs[gx+','+gy];this.scene._holding=true;
      this.scene._mouseRun=this.running;this.scene.chaseTargetId=null;
    };
    joy.addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();this.joyPointer=e.pointerId;joy.setPointerCapture(e.pointerId);update(e);});
    joy.addEventListener('pointermove',e=>{if(e.pointerId===this.joyPointer){e.preventDefault();update(e);}});
    const end=e=>{if(e.pointerId!==this.joyPointer)return;this.joyPointer=null;this.scene._holding=false;this.scene._mouseDir=-1;knob.style.transform='';};
    joy.addEventListener('pointerup',end);joy.addEventListener('pointercancel',end);joy.addEventListener('lostpointercapture',end);
  }

  _runToggle() {
    const c=MOBILE_LAYOUT.run;
    const b=this._button('跑',c.x,c.y,c.w,c.h,()=>{this.running=!this.running;b.textContent=this.running?'跑✓':'走';if(this.scene._holding)this.scene._mouseRun=this.running;},'touch-key','走 / 跑切换');
  }

  // Move the existing original six item slots. Do not duplicate them or change their item actions.
  _placeQuickSlots() {
    const c=MOBILE_LAYOUT.quickSlots, cells=this.scene.quickCellEls||[];
    cells.forEach((entry,i)=>{
      const cell=entry.cell || entry;
      cell.style.left=(c.x+i*(c.slotWidth+c.gap))+'px';
      cell.style.top=c.y+'px';
      cell.style.width=c.slotWidth+'px';
      cell.style.height=c.slotHeight+'px';
      cell.style.minWidth=c.slotWidth+'px';
      cell.style.minHeight=c.slotHeight+'px';
      cell.style.border='1px solid rgba(190,165,120,.45)';
      cell.style.borderRadius='3px';
      cell.style.background='rgba(20,19,17,.42)';
      cell.style.boxSizing='border-box';
      cell.style.touchAction='none';
      cell.style.zIndex='2';
      if (!cell.dataset.mobileUseBound) {
        cell.dataset.mobileUseBound='1';
        cell.addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();this.scene._useQuickSlot(i);},{passive:false});
      }
    });
  }

  _skills() {
    const c=MOBILE_LAYOUT.skills;
    const skills=()=>Object.entries((this.scene.self&&this.scene.self.skills)||{}).filter(([id])=>!PASSIVE.has(Number(id)));
    for(let i=0;i<c.count;i++){
      this._button('F'+(i+1),c.x+i*(c.size+c.gap),c.y,c.size,c.size,()=>{
        const item=skills()[i];if(item)this.scene._castMagic(Number(item[0]));
      },'touch-key touch-skill','施放技能快捷位 '+(i+1));
    }
  }

  _attackAndPickup() {
    const c=MOBILE_LAYOUT.actions;
    this._button('攻',c.attackX,c.attackY,c.attackSize,c.attackSize,()=>{
      const s=this.scene;if(!s.self)return;
      const list=[...s.entities.values()].filter(e=>e.id!==s.self.id&&(e.type==='monster'||e.type==='player')&&e.alive!==false&&(e.hp==null||e.hp>0));
      list.sort((a,b)=>Math.max(Math.abs(a.x-s.self.x),Math.abs(a.y-s.self.y))-Math.max(Math.abs(b.x-s.self.x),Math.abs(b.y-s.self.y)));
      const t=list[0];if(t){s.castTarget=t.id;s.chaseTargetId=t.id;if(s._dist(s.self,t)<=1)s._tryAttack(t.id);}else s._dirAttack(s.self.dir||0);
    },'touch-key touch-main','攻击 / 锁定最近目标');
    this._button('拾',c.pickX,c.pickY,c.pickSize,c.pickSize,()=>{
      const s=this.scene;if(!s.self)return;let best=null,distance=Infinity;
      for(const g of s.groundItems.values()){const d=Math.max(Math.abs(g.x-s.self.x),Math.abs(g.y-s.self.y));if(d<distance){distance=d;best=g;}}
      if(best&&distance<=1)s.conn.send('pickup',{itemId:best.id});
    },'touch-key','拾取附近物品');
  }

  unmount() {
    this.scene._holding=false;this.scene._mouseDir=-1;this.scene._mouseRun=false;
    if(this.root)this.root.remove();this.root=null;
  }
}
