const root = document.documentElement;
const still = matchMedia('(prefers-reduced-motion: reduce)');
const $ = (s, from = document) => from.querySelector(s);

// ---- Amounts, drawn with the outlines of the app's figures: [advance, path] at 100 units to the em
const FIGURES = {"0":[38.7,"M37.7 -15.8C37.7 -9.1 36.2 -4.1 33 -0.8C29.9 2.5 25.3 4.1 19.4 4.1C13.4 4.1 8.9 2.5 5.7 -0.8C2.6 -4.1 1 -9.1 1 -15.8L1 -54.1C1 -60.8 2.6 -65.8 5.7 -69C8.9 -72.3 13.4 -74 19.4 -74C25.3 -74 29.9 -72.3 33 -69C36.2 -65.8 37.7 -60.8 37.7 -54.1ZM22.6 -56.2C22.6 -58.8 21.5 -60.1 19.4 -60.1C17.2 -60.1 16.2 -58.8 16.2 -56.2L16.2 -13.7C16.2 -11.1 17.2 -9.8 19.4 -9.8C21.5 -9.8 22.6 -11.1 22.6 -13.7Z"],"1":[23.0,"M1 -63.9C7.4 -65.9 11.6 -68.8 13.6 -72.7L22 -72.7L22 2.8L6.9 2.8L6.9 -52.8L1 -50Z"],"2":[38.7,"M2 -46.4L2 -54C2 -60.6 3.5 -65.6 6.5 -68.9C9.6 -72.3 14 -74 19.9 -74C25.6 -74 30 -72.3 33.1 -68.9C36.2 -65.6 37.7 -60.6 37.7 -54L37.7 -52.8C37.7 -48.6 37.2 -45 36.1 -42C35.1 -39.1 33.7 -36.5 32.2 -34.2C30.6 -31.9 28.9 -29.9 27 -28.2C25.1 -26.5 23.4 -24.9 21.9 -23.2C20.3 -21.6 19 -19.9 17.9 -18.1C16.8 -16.4 16.3 -14.7 16.2 -13.1L36.8 -13.1L36.8 2.8L1 2.8L1 -9.5C1 -13.7 1.5 -17.3 2.6 -20.2C3.7 -23.1 5.1 -25.8 6.8 -28C8.4 -30.3 10.1 -32.3 12 -34C13.8 -35.8 15.5 -37.5 17.1 -39.3C18.7 -41.1 19.9 -42.9 20.9 -44.9C22 -46.9 22.5 -49.3 22.5 -52.1L22.5 -55.9C22.5 -58.7 21.4 -60.1 19.2 -60.1C17.2 -60.1 16.1 -58.7 16.1 -55.9L16.1 -46.4Z"],"3":[37.7,"M15.1 -26.3L15.1 -13.9C15.1 -11.2 16.2 -9.8 18.3 -9.8C19.5 -9.8 20.3 -10.2 20.8 -10.8C21.2 -11.5 21.5 -12.5 21.5 -13.9L21.5 -25.6C21.5 -27 21.2 -28 20.8 -28.6C20.3 -29.3 19.5 -29.6 18.3 -29.6L11.3 -29.6L11.3 -43.6L18.3 -43.6C19.5 -43.6 20.3 -43.9 20.8 -44.5C21.2 -45.1 21.5 -46.2 21.5 -47.6L21.5 -55.9C21.5 -57.3 21.2 -58.4 20.8 -59C20.3 -59.7 19.5 -60.1 18.3 -60.1C16.2 -60.1 15.1 -58.7 15.1 -55.9L15.1 -46.8L1 -46.8L1 -54.2C1 -61 2.5 -65.9 5.6 -69.1C8.6 -72.4 13.1 -74 18.8 -74C24.6 -74 29 -72.4 32.1 -69.2C35.2 -66 36.7 -61 36.7 -54.2L36.7 -51.5C36.7 -42.9 34.8 -37.9 31.1 -36.6C34.8 -35.3 36.7 -30.3 36.7 -21.7L36.7 -15.8C36.7 -9.1 35.2 -4.1 32.1 -0.8C29 2.5 24.6 4.1 18.8 4.1C13.1 4.1 8.7 2.5 5.6 -0.8C2.5 -4.1 1 -9.1 1 -15.8L1 -26.3Z"],"4":[40.9,"M39.9 -9.9L35.6 -9.9L35.6 2.8L20.5 2.8L20.5 -9.9L1 -9.9L1 -22.8L20 -72.7L35.6 -72.7L35.6 -25.8L39.9 -25.8ZM15.5 -25.8L20.5 -25.8L20.4 -43.7Z"],"5":[37.7,"M15.2 -25.8L15.2 -13.9C15.2 -11.2 16.3 -9.8 18.4 -9.8C20.5 -9.8 21.6 -11.2 21.6 -13.9L21.6 -34.9C21.6 -36.5 21.3 -37.5 20.9 -38C20.4 -38.5 19.7 -38.7 18.7 -38.7C17.6 -38.7 16.8 -38.3 16.2 -37.6C15.6 -36.8 15.2 -35.8 15.2 -34.5L15.2 -29.7L1 -29.7L1 -72.7L35.7 -72.7L35.7 -56.8L15.2 -56.8L15.2 -49.4C15 -48.9 15.8 -49.4 17.7 -50.7C19.5 -52.1 21.7 -52.7 24.3 -52.7C26.1 -52.7 27.7 -52.4 29.2 -51.9C30.8 -51.3 32.1 -50.3 33.2 -48.9C34.4 -47.6 35.3 -45.8 35.9 -43.7C36.5 -41.6 36.8 -39 36.8 -36L36.8 -15.9C36.8 -9.3 35.2 -4.3 32.2 -0.9C29.1 2.4 24.7 4.1 18.9 4.1C13.1 4.1 8.7 2.4 5.6 -0.9C2.5 -4.3 1 -9.3 1 -15.9L1 -25.8Z"],"6":[38.7,"M37.7 -15.8C37.7 -9.1 36.2 -4.1 33 -0.8C29.9 2.5 25.3 4.1 19.4 4.1C13.4 4.1 8.9 2.5 5.7 -0.8C2.6 -4.1 1 -9.1 1 -15.8L1 -54C1 -60.6 2.5 -65.6 5.6 -68.9C8.7 -72.3 13.1 -74 18.8 -74C24.6 -74 29 -72.3 32.1 -68.9C35.2 -65.6 36.7 -60.6 36.7 -54L36.7 -49.8L22.6 -49.8L22.6 -55.9C22.6 -58.7 21.5 -60.1 19.4 -60.1C17.2 -60.1 16.2 -58.7 16.2 -55.9L16.2 -44.1C15.9 -43.6 16.7 -44.1 18.5 -45.4C20.3 -46.7 22.6 -47.4 25.2 -47.4C27 -47.4 28.7 -47.1 30.2 -46.5C31.8 -45.9 33.1 -45 34.2 -43.6C35.4 -42.2 36.2 -40.5 36.8 -38.4C37.4 -36.3 37.7 -33.7 37.7 -30.6ZM19.7 -33.5C18.6 -33.5 17.8 -33.1 17.1 -32.3C16.5 -31.5 16.2 -30.5 16.2 -29.1L16.2 -13.7C16.2 -11.1 17.2 -9.8 19.4 -9.8C21.5 -9.8 22.6 -11.1 22.6 -13.7L22.6 -29.6C22.6 -31.1 22.4 -32.2 21.9 -32.7C21.4 -33.2 20.7 -33.5 19.7 -33.5Z"],"7":[38.0,"M1.4 -72.7L37.1 -72.7L37.1 -60.7L17.6 2.8L1 2.8L21.7 -56.8L1.4 -56.8Z"],"8":[38.7,"M37.7 -51.5C37.7 -47.9 37.2 -44.7 36 -41.9C34.9 -39.1 33.4 -37.3 31.6 -36.6C33.4 -35.8 34.9 -34 36 -31.2C37.2 -28.4 37.7 -25.3 37.7 -21.7L37.7 -15.1C37.7 -8.4 36.2 -3.5 33 -0.4C29.8 2.6 25.3 4.1 19.3 4.1C13.4 4.1 8.9 2.6 5.7 -0.4C2.6 -3.5 1 -8.4 1 -15.1L1 -21.7C1 -25.3 1.5 -28.4 2.6 -31.2C3.7 -34 5.2 -35.8 7 -36.6C5.3 -37.3 3.8 -39.1 2.7 -41.9C1.5 -44.7 1 -47.9 1 -51.5L1 -54.8C1 -61.5 2.6 -66.4 5.7 -69.4C8.9 -72.5 13.4 -74 19.3 -74C25.3 -74 29.8 -72.5 33 -69.4C36.2 -66.4 37.7 -61.5 37.7 -54.8ZM19.3 -29.6C18.1 -29.6 17.2 -29.3 16.8 -28.7C16.3 -28.1 16.1 -27 16.1 -25.4L16.1 -13.7C16.1 -11.1 17.2 -9.8 19.3 -9.8C21.4 -9.8 22.5 -11.1 22.5 -13.7L22.5 -25.4C22.5 -27 22.2 -28.1 21.8 -28.7C21.4 -29.3 20.5 -29.6 19.3 -29.6ZM19.3 -43.6C20.5 -43.6 21.4 -43.9 21.8 -44.5C22.2 -45.1 22.5 -46.3 22.5 -47.9L22.5 -56.1C22.5 -58.7 21.4 -60.1 19.3 -60.1C17.2 -60.1 16.1 -58.7 16.1 -56.1L16.1 -47.9C16.1 -46.3 16.3 -45.1 16.8 -44.5C17.2 -43.9 18.1 -43.6 19.3 -43.6Z"],"9":[38.7,"M1 -54.1C1 -60.8 2.5 -65.8 5.7 -69C8.8 -72.3 13.3 -74 19.2 -74C25.2 -74 29.8 -72.3 33 -69C36.1 -65.8 37.7 -60.8 37.7 -54.1L37.7 -15.9C37.7 -9.3 36.2 -4.3 33.1 -0.9C30 2.4 25.6 4.1 19.9 4.1C14 4.1 9.6 2.4 6.5 -0.9C3.5 -4.3 2 -9.3 2 -15.9L2 -21.1L16.1 -21.1L16.1 -13.9C16.1 -11.2 17.2 -9.8 19.2 -9.8C21.4 -9.8 22.5 -11.2 22.5 -13.9L22.5 -26.8C22.7 -27.2 21.9 -26.7 20 -25.4C18.2 -24.1 16 -23.5 13.5 -23.5C11.7 -23.5 10 -23.8 8.5 -24.4C7 -25 5.6 -25.9 4.5 -27.3C3.4 -28.7 2.5 -30.5 1.9 -32.6C1.3 -34.7 1 -37.3 1 -40.3ZM22.5 -56.2C22.5 -58.8 21.4 -60.1 19.2 -60.1C17.2 -60.1 16.1 -58.8 16.1 -56.2L16.1 -41.3C16.1 -39.8 16.4 -38.7 16.8 -38.2C17.3 -37.7 18.1 -37.4 19 -37.4C20.1 -37.4 20.9 -37.8 21.5 -38.6C22.2 -39.3 22.5 -40.4 22.5 -41.8Z"],",":[24.3,"M4.4 -18L19.6 -18L19.6 2.2L10.4 13.1L4.6 13L10.5 2.8L4.4 2.8Z"],"-":[28.1,"M27.1 -18.3L1 -18.3L1 -32.3L27.1 -32.3Z"],"+":[38.7,"M13 -13.2L13 -28.2L1 -28.2L1 -41.6L13 -41.6L13 -56.5L25.7 -56.5L25.7 -41.6L37.7 -41.6L37.7 -28.2L25.7 -28.2L25.7 -13.2Z"]};
const UNITS = 76.8; // from the foot to the head of a figure

function number(el, text) {
  let x = 0, d = '';
  for (const c of text) {
    const [step, path] = FIGURES[c === '−' ? '-' : c];
    d += `<path transform="translate(${x.toFixed(1)} 0)" d="${path}"/>`;
    x += step;
  }
  el.innerHTML = `<span class="gone">${text}</span><svg aria-hidden="true" viewBox="0 -74 ${x.toFixed(1)} ${UNITS}">${d}</svg>`;
}
const written = n => n.toLocaleString('en-US');
document.querySelectorAll('.num').forEach(el => number(el, el.textContent.trim()));

// ---- The question
const words = JSON.parse($('#words').textContent);
const ask = $('.ask'), total = $('#total'), waiting = $('#waiting');
let spent = words.spent, at = 0, chosen = {};

function count(from, to) {
  if (still.matches) return number(total, written(to));
  const start = performance.now();
  (function step(now) {
    const t = Math.min(1, Math.max(0, now - start) / 800), part = t * t * (3 - 2 * t);
    number(total, written(t < 1 ? Math.round((from + (to - from) * part) / 10) * 10 : to));
    if (t < 1) requestAnimationFrame(step);
  })(start);
}

/** The wave that goes through the folds when a payment is counted. */
function surge() {
  if (still.matches) return;
  document.querySelectorAll('.waves img').forEach((img, k) => {
    const frames = [];
    for (let i = 0; i <= 24; i++) {
      const s = i / 24, strength = Math.sin(Math.PI * s), phase = 2 * Math.PI * (s * 1.5 - .09 * k);
      frames.push({transform: `translate(${-3.8 * strength * Math.sin(phase)}%, ${2.8 * strength * Math.sin(phase + 1.2)}%)`});
    }
    img.animate(frames, {duration: 1700});
  });
}

function chip(name, likely) {
  const b = document.createElement('button');
  b.type = 'button'; b.textContent = name; if (likely) b.className = 'likely';
  b.onclick = e => answer(name, e.detail === 0);
  return b;
}

function show(byKeyboard) {
  const p = words.payments[at];
  waiting.textContent = p ? words.waiting[words.payments.length - at] : words.none;
  ask.replaceChildren();
  ask.classList.remove('in'); void ask.offsetWidth; ask.classList.add('in');
  const title = document.createElement('h2'); title.tabIndex = -1;
  const chips = document.createElement('div'); chips.className = 'chips';
  if (p) {
    const raw = document.createElement('p'); raw.className = 'raw'; raw.innerHTML = `${words.from.replace('%', p.app)}<b>${p.raw}</b>`;
    title.innerHTML = p.ask;
    const known = chosen[p.who];
    const likely = known ? [known, ...p.likely.filter(c => c !== known)].slice(0, 2) : p.likely;
    const more = document.createElement('button'); more.type = 'button'; more.textContent = words.other;
    more.onclick = () => { more.replaceWith(...words.all.filter(c => !likely.includes(c)).map(c => chip(c))); };
    chips.append(...likely.map((c, i) => chip(c, i === 0)), more);
    ask.append(raw, title);
    if (known) { const why = document.createElement('p'); why.className = 'why'; why.textContent = words.known; ask.append(why); }
    ask.append(chips);
  } else {
    title.textContent = words.done;
    const line = document.createElement('p'); line.className = 'soft'; line.textContent = words.after;
    const again = document.createElement('button'); again.type = 'button'; again.textContent = words.again;
    again.onclick = e => { at = 0; chosen = {}; count(spent, words.spent); spent = words.spent; show(e.detail === 0); };
    chips.append(again); ask.append(title, line, chips);
  }
  if (byKeyboard) title.focus({preventScroll: true});
}

function answer(name, byKeyboard) {
  const p = words.payments[at];
  chosen[p.who] = name;
  count(spent, spent + p.amount); spent += p.amount; at++;
  surge(); show(byKeyboard);
}
show(false);

// ---- The folds lean a little after the pointer, as they lean with the phone
if (matchMedia('(hover: hover) and (pointer: fine)').matches && !still.matches) {
  const waves = $('.waves'), flip = root.dir === 'rtl' ? -1 : 1;
  addEventListener('pointermove', e => {
    if (scrollY > innerHeight) return;
    waves.style.setProperty('--x', (e.clientX / innerWidth - .5) * flip * .55);
    waves.style.setProperty('--y', (e.clientY / innerHeight - .5) * .45);
  }, {passive: true});
}

// ---- Scenes play while they are seen
const scenes = document.querySelectorAll('.scenes video');
if (still.matches || !('IntersectionObserver' in window)) scenes.forEach(v => { v.controls = true; });
else {
  const seen = new IntersectionObserver(all => all.forEach(({target: v, isIntersecting}) => {
    if (isIntersecting) v.play().catch(() => { v.controls = true; }); else v.pause();
  }), {threshold: .35});
  scenes.forEach(v => seen.observe(v));
}
