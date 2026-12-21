// One delegated handler also covers controls replaced by the archive and search.
const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');
const activeMotion = new WeakMap();
function moveControl(node, frames, duration, delay = 0) {
  if (!node || reducedMotion.matches || !node.animate) return;
  const previous = activeMotion.get(node);
  if (previous) previous.cancel();
  const animation = node.animate(frames, {
    duration, delay, fill:'backwards', easing:'cubic-bezier(.2,.76,.24,1)'
  });
  activeMotion.set(node, animation);
}
document.addEventListener('pointerdown', event => {
  if (!event.isPrimary || event.button !== 0 || reducedMotion.matches) return;
  const item = event.target.closest('button, a, [onclick]');
  if (!item || item.matches('.modal-backdrop') || event.target.matches('input')) return;
  const shape = item.classList.contains('nav-btn') ? {} : {
    borderRadius:'15px', boxShadow:'inset 0 0 0 200px rgba(var(--accent-rgb),.16)'
  };
  moveControl(item, [
    {transform:'scale(1)'}, {transform:'scale(.945)',offset:.26,...shape},
    {transform:'scale(1)',offset:.7}, {transform:'scale(1)'}
  ], 375);
  const icon = item.querySelector('.icon-badge, svg');
  if (icon && !item.matches('.nav-btn')) {
    moveControl(icon, [
      {transform:'rotate(0)'}, {transform:'scale(.86) rotate(-10deg)'},
      {transform:'scale(1.12) rotate(5deg)'}, {transform:'rotate(0)'}
    ], 440);
  }
}, {capture:true,passive:true});

function enterSettingsPage(direction) {
  if (reducedMotion.matches) return;
  const rows = document.getElementById('screen').children;
  for (let i = 0; i < Math.min(7, rows.length); i++) {
    moveControl(rows[i], [
      {opacity:.4, transform:'translate3d(' + direction * 15 + 'px,8px,0)'},
      {opacity:1, transform:'translate3d(0,0,0)'}
    ], 280, i * 19);
  }
}
function updateSettingsSwitches() {
  document.querySelectorAll('#screen [data-flag]').forEach(row => {
    const checked = Boolean(state[row.dataset.flag]);
    row.setAttribute('aria-checked', String(checked));
    row.querySelector('.switch').classList.toggle('on', checked);
  });
}
