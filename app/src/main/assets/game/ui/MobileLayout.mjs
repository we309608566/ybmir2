// Logical 800x600 mobile HUD layout. Visual position and touch target are independent.
export const MOBILE_LAYOUT = Object.freeze({
  canvas: { width: 800, height: 600 },
  joystick: { anchor: 'bottom-left', left: 46, top: 452, visualSize: 96, touchPadding: 8 },
  runToggle: { anchor: 'bottom-left', left: 154, top: 515, visualWidth: 54, visualHeight: 36, hitWidth: 60, hitHeight: 48 },
  potions: { anchor: 'bottom-left', left: 222, top: 548, slots: 6, visualSize: 48, hitSize: 52, gap: 5 },
  skills: { anchor: 'bottom-right', right: 112, top: 490, slots: 4, visualSize: 48, hitSize: 52, gap: 5 },
  attack: { anchor: 'bottom-right', left: 710, top: 530, visualSize: 68, hitSize: 72 },
  pickup: { anchor: 'bottom-right', left: 645, top: 550, visualSize: 54, hitSize: 58 }
});
