// Mobile touch HUD for the MIR2 client.
// Keeps original game actions and logical canvas coordinates separate from visual controls.
import { MOBILE_LAYOUT } from './MobileLayout.mjs';

const PASSIVE_SKILLS = new Set([3, 4, 7, 12]);

export class MobileControls {
    constructor(scene) {
        this.scene = scene;
        this.root = null;
        this.joyPointer = null;
        this.run = false;
        this.joyCenter = { x: MOBILE_LAYOUT.joystick.left + MOBILE_LAYOUT.joystick.visualSize / 2, y: MOBILE_LAYOUT.joystick.top + MOBILE_LAYOUT.joystick.visualSize / 2 };
    }

    mount() {
        if (this.root || !this.scene.hudEl) return;
        const root = document.createElement('div');
        root.className = 'mir2-mobile-hud';
        root.style.cssText = 'position:absolute;inset:0;pointer-events:none;z-index:80;'
            + 'font-family:SimSun,serif;touch-action:none;user-select:none;-webkit-user-select:none;';
        this.root = root;
        this.scene.hudEl.appendChild(root);

        this._addStyle();
        this._buildJoystick();
        this._buildRunButton();
        this._buildPotionRow();
        this._buildSkillRow();
        this._buildCombatButtons();

        // Desktop mouse operation remains unchanged; touch HUD appears only on touch devices.
        const touchDevice = (window.matchMedia && window.matchMedia('(pointer: coarse)').matches)
            || navigator.maxTouchPoints > 0;
        root.style.display = touchDevice ? 'block' : 'none';
    }

    _addStyle() {
        if (document.getElementById('mir2-mobile-hud-style')) return;
        const style = document.createElement('style');
        style.id = 'mir2-mobile-hud-style';
        style.textContent = `
          .mir2-mobile-hud .m-btn {
            position:absolute; display:flex; align-items:center; justify-content:center;
            box-sizing:border-box; color:#f4dfad; font-weight:bold; text-shadow:1px 2px 2px #160d07;
            border:2px solid #a98248; border-radius:50%;
            background:radial-gradient(circle at 35% 28%,#756044 0%,#44301e 55%,#21170f 100%);
            box-shadow:inset 0 0 0 2px #302114,0 3px 7px #000b;
            pointer-events:auto; touch-action:none; -webkit-tap-highlight-color:transparent;
          }
          .mir2-mobile-hud .m-btn:active { filter:brightness(1.35); transform:scale(.96); }
          .mir2-mobile-hud .m-small { width:48px;height:48px;font-size:12px; }
          .mir2-mobile-hud .m-medium { width:58px;height:58px;font-size:13px; }
          .mir2-mobile-hud .m-large { width:72px;height:72px;font-size:15px;border-width:3px; }
          .mir2-mobile-hud .m-caption {
            position:absolute; color:#e8d2a3; font-size:10px; white-space:nowrap;
            text-shadow:1px 1px 2px #000; pointer-events:none;
          }
          .mir2-mobile-hud .m-joy {
            position:absolute;border-radius:50%;
            border:2px solid #9b7947;background:radial-gradient(circle,#59452d99,#21170fbb);
            box-shadow:inset 0 0 0 4px #21170f99,0 2px 8px #000a;pointer-events:auto;touch-action:none;
          }
          .mir2-mobile-hud .m-knob {
            position:absolute;left:calc(50% - 22px);top:calc(50% - 22px);width:40px;height:40px;border-radius:50%;
            border:2px solid #c7a36a;background:radial-gradient(circle at 35% 25%,#a68a5c,#49331d 72%);
            box-shadow:inset 0 0 0 2px #382615,0 2px 5px #000a;pointer-events:none;
          }`;
        document.head.appendChild(style);
    }

    _button(label, x, y, size, action, title) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'm-btn ' + size;
        b.textContent = label;
        b.title = title || label;
        b.style.left = x + 'px';
        b.style.top = y + 'px';
        b.addEventListener('pointerdown', e => {
            e.preventDefault(); e.stopPropagation();
            try { b.setPointerCapture(e.pointerId); } catch (_) {}
            action(e);
        });
        this.root.appendChild(b);
        return b;
    }

    _buildJoystick() {
        const joy = document.createElement('div');
        joy.className = 'm-joy';
        const jl = MOBILE_LAYOUT.joystick;
        joy.style.left = jl.left + 'px'; joy.style.top = jl.top + 'px';
        joy.style.width = jl.visualSize + 'px'; joy.style.height = jl.visualSize + 'px';
        const knob = document.createElement('div');
        knob.className = 'm-knob';
        joy.appendChild(knob);
        this.root.appendChild(joy);
        const update = e => {
            const r = joy.getBoundingClientRect();
            const sx = 800 / (this.scene._canvas.getBoundingClientRect().width || 800);
            const sy = 600 / (this.scene._canvas.getBoundingClientRect().height || 600);
            const cx = r.left + r.width / 2, cy = r.top + r.height / 2;
            let dx = (e.clientX - cx) * sx, dy = (e.clientY - cy) * sy;
            const len = Math.hypot(dx, dy);
            const max = 30;
            if (len > max) { dx = dx / len * max; dy = dy / len * max; }
            knob.style.transform = `translate(${dx}px,${dy}px)`;
            if (len < 7) return;
            const ax = Math.abs(dx), ay = Math.abs(dy);
            let gx = 0, gy = 0;
            if (ax > ay * 1.5) gx = Math.sign(dx);
            else if (ay > ax * 1.5) gy = Math.sign(dy);
            else { gx = Math.sign(dx); gy = Math.sign(dy); }
            const dirs = { '0,-1':0, '1,-1':1, '1,0':2, '1,1':3, '0,1':4, '-1,1':5, '-1,0':6, '-1,-1':7 };
            this.scene._mouseDir = dirs[gx + ',' + gy];
            this.scene._holding = true;
            this.scene._mouseRun = this.run;
            this.scene.chaseTargetId = null;
        };
        joy.addEventListener('pointerdown', e => {
            e.preventDefault(); e.stopPropagation();
            this.joyPointer = e.pointerId;
            joy.setPointerCapture(e.pointerId);
            this.scene._lastMoveAt = 0;
            update(e);
        });
        joy.addEventListener('pointermove', e => {
            if (e.pointerId === this.joyPointer) { e.preventDefault(); update(e); }
        });
        const release = e => {
            if (e.pointerId !== this.joyPointer) return;
            this.joyPointer = null;
            this.scene._holding = false;
            this.scene._mouseDir = -1;
            knob.style.transform = 'translate(0,0)';
        };
        joy.addEventListener('pointerup', release);
        joy.addEventListener('pointercancel', release);
        joy.addEventListener('lostpointercapture', release);
    }

    _buildRunButton() {
        const b = this._button('跑步', MOBILE_LAYOUT.runToggle.left, MOBILE_LAYOUT.runToggle.top, 'm-small', () => {
            this.run = !this.run;
            b.textContent = this.run ? '跑步✓' : '走路';
            if (this.scene._holding) this.scene._mouseRun = this.run;
        }, '切换走路 / 跑步');
        b.style.borderRadius = '12px';
        b.style.width = MOBILE_LAYOUT.runToggle.visualWidth + 'px';
        b.style.height = MOBILE_LAYOUT.runToggle.visualHeight + 'px';
        b.style.fontSize = '11px';
    }

    _buildPotionRow() {
        const wrap = document.createElement('div');
        const p = MOBILE_LAYOUT.potions;
        wrap.style.cssText = `position:absolute;left:${p.left}px;top:${p.top}px;display:flex;gap:${p.gap}px;pointer-events:none;`;
        for (let i = 0; i < 6; i++) {
            const b = document.createElement('button');
            b.type = 'button'; b.className = 'm-btn m-small'; b.textContent = String(i + 1);
            b.title = '使用药品快捷栏 ' + (i + 1);
            b.style.position = 'relative'; b.style.left = 'auto'; b.style.top = 'auto';
            b.addEventListener('pointerdown', e => {
                e.preventDefault(); e.stopPropagation();
                const p = this.scene.self, mi = p && (p.quickSlots || [])[i];
                if (mi > 0) this.scene.conn.send('useItem', { makeIndex: mi });
            });
            wrap.appendChild(b);
        }
        this.root.appendChild(wrap);
    }

    _buildSkillRow() {
        const wrap = document.createElement('div');
        const sk = MOBILE_LAYOUT.skills;
        wrap.style.cssText = `position:absolute;right:${sk.right}px;top:${sk.top}px;display:flex;gap:${sk.gap}px;pointer-events:none;`;
        for (let i = 0; i < 4; i++) {
            const b = document.createElement('button');
            b.type = 'button'; b.className = 'm-btn m-small'; b.textContent = '技' + (i + 1);
            b.style.position = 'relative'; b.style.left = 'auto'; b.style.top = 'auto';
            b.addEventListener('pointerdown', e => {
                e.preventDefault(); e.stopPropagation();
                const skills = Object.entries((this.scene.self && this.scene.self.skills) || {})
                    .filter(([id]) => !PASSIVE_SKILLS.has(Number(id)));
                const item = skills[i];
                if (item) this.scene._castMagic(Number(item[0]));
            });
            wrap.appendChild(b);
        }
        this.root.appendChild(wrap);
    }

    _buildCombatButtons() {
        this._button('攻击', MOBILE_LAYOUT.attack.left, MOBILE_LAYOUT.attack.top, 'm-large', () => {
            const s = this.scene;
            if (!s.self) return;
            const candidates = [...s.entities.values()].filter(e =>
                e.id !== s.self.id && (e.type === 'monster' || e.type === 'player')
                && e.alive !== false && (e.hp == null || e.hp > 0));
            candidates.sort((a,b) =>
                Math.max(Math.abs(a.x-s.self.x),Math.abs(a.y-s.self.y))
                - Math.max(Math.abs(b.x-s.self.x),Math.abs(b.y-s.self.y)));
            const target = candidates[0];
            if (target) {
                s.castTarget = target.id;
                s.chaseTargetId = target.id;
                if (s._dist(s.self,target) <= 1 || (s._dist(s.self,target) === 2 && s.self._longHit)) s._tryAttack(target.id);
            } else {
                s._dirAttack(s.self.dir || 0);
            }
        }, '攻击最近目标');
        this._button('拾取', MOBILE_LAYOUT.pickup.left, MOBILE_LAYOUT.pickup.top, 'm-medium', () => {
            const s = this.scene;
            if (!s.self) return;
            let best = null, distance = Infinity;
            for (const g of s.groundItems.values()) {
                const d = Math.max(Math.abs(g.x-s.self.x),Math.abs(g.y-s.self.y));
                if (d < distance) { distance = d; best = g; }
            }
            if (best && distance <= 1) s.conn.send('pickup', { itemId: best.id });
        }, '拾取附近物品');
    }

    unmount() {
        if (this.scene) {
            this.scene._holding = false;
            this.scene._mouseDir = -1;
            this.scene._mouseRun = false;
        }
        if (this.root) this.root.remove();
        this.root = null;
    }
}
