// Mobile HUD positions in the existing 800x600 logical coordinate space.
// Slot visuals and hit boxes are independent; item actions remain the original PlayScene handlers.
export const MOBILE_LAYOUT = Object.freeze({
  canvas: { width: 800, height: 600 },
  joystick: { anchor: 'left-center', left: 42, top: 350, size: 88, travel: 28 },
  run: { anchor: 'left-center', x: 137, y: 411, w: 42, h: 30 },
  quickSlots: { anchor: 'bottom-center', x: 268, y: 458, slotWidth: 36, slotHeight: 34, gap: 5, count: 6 },
  skills: { anchor: 'bottom-right', x: 558, y: 510, size: 38, gap: 5, count: 4 },
  actions: { attackX: 744, attackY: 510, attackSize: 52, pickX: 700, pickY: 550, pickSize: 34 }
});
