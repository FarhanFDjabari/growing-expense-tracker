(() => {
'use strict';
const all = (selector, inside = document) => [...inside.querySelectorAll(selector)];
const one = (selector, inside = document) => inside.querySelector(selector);
const root = document.documentElement, body = document.body, language = root.lang;
root.classList.add('script');
const main = body.dataset.main, format = JSON.parse(body.dataset.money), unit = 10 ** format.decimals;

/* ---------- Amounts are whole numbers in the smallest unit ---------- */

function write(amount, currency) {
  const own = format.currencies[currency];
  const least = own.hides && amount % unit === 0 ? 0 : own.least;
  const number = (Math.abs(amount) / unit).toLocaleString(language, {minimumFractionDigits: least, maximumFractionDigits: format.decimals});
  return (amount < 0 ? '−' : '') + own.before + number + own.after;
}

/* ---------- Which transactions are shown ---------- */

const accounts = all('details[data-account]');
const lines = accounts.flatMap(account => all('li[data-date]', account).map(element => ({
  element, account, id: element.dataset.id, date: element.dataset.date, type: element.dataset.type, category: element.dataset.category ?? null, amount: Number(element.dataset.amount),
  text: element.textContent.toLowerCase(), digits: String(Math.floor(Math.abs(element.dataset.amount) / unit)),
})));
const search = one('.controls input'), chips = all('.chips button'), bars = all('.bars button'), categories = all('.categories button');
const byAccount = one('select[name=account]'), byCategory = one('select[name=category]');
const result = one('.result p'), clear = one('.clear'), unfold = one('.unfold'), none = one('.none'), hint = one('.chart .hint');
const unfoldText = unfold.textContent, hintText = hint?.textContent;
const nothing = {type: '', from: '', to: ''};
let chosen = {...nothing};
/* Which accounts were open before something was looked for. */
let before = null;

const press = (button, on) => button.setAttribute('aria-pressed', on);

/* A word is found in any text, and as the start of an amount, with or without separators. */
const has = (line, word) => line.text.includes(word) || (/^\d[\d.,]*$/.test(word) && line.digits.startsWith(word.replace(/[.,]/g, '')));

function show() {
  const wanted = search.value.toLowerCase().split(/\s+/).filter(Boolean);
  const isFiltered = Boolean(wanted.length || byAccount.value || byCategory.value || chosen.type || chosen.from);
  const sums = new Map();
  const filled = new Set();
  /* A transfer is in two accounts. */
  const found = new Set();
  for (const line of lines) {
    const isShown = (!chosen.type || line.type === chosen.type) && (!chosen.from || (line.date >= chosen.from && line.date <= chosen.to)) &&
      (!byAccount.value || line.account.dataset.account === byAccount.value) && (!byCategory.value || line.category === byCategory.value) &&
      wanted.every(word => has(line, word));
    line.element.hidden = !isShown;
    if (!isShown) continue;
    found.add(line.id);
    filled.add(line.element.parentNode.parentNode).add(line.account);
    const currency = line.account.dataset.currency, sum = sums.get(currency) ?? [0, 0];
    sum[line.amount < 0 ? 1 : 0] += Math.abs(line.amount);
    sums.set(currency, sum);
  }
  all('.month').forEach(month => { month.hidden = !filled.has(month); });
  if (isFiltered && !before) before = new Set(accounts.filter(account => account.open));
  accounts.forEach(account => {
    account.hidden = isFiltered && !filled.has(account);
    if (isFiltered) account.open = filled.has(account);
    else if (before) account.open = before.has(account);
  });
  if (!isFiltered) before = null;
  none.hidden = !isFiltered || found.size > 0;
  clear.hidden = !isFiltered;
  result.textContent = !isFiltered ? '' : [(found.size === 1 ? result.dataset.one : result.dataset.more).replace('#', found.size.toLocaleString(language)), ...[...sums].map(([currency, [came, went]]) =>
    [came && '+' + write(came, currency), went && write(-went, currency)].filter(Boolean).join('  '))].join(' · ');
  chips.forEach(chip => press(chip, chip.dataset.type === chosen.type));
  bars.forEach(bar => press(bar, bar.dataset.from === chosen.from));
  categories.forEach(category => press(category, category.dataset.category === byCategory.value && category.dataset.type === chosen.type));
  if (hint) {
    const bar = bars.find(one => one.dataset.from === chosen.from);
    hint.textContent = bar ? bar.getAttribute('aria-label') : hintText;
  }
  fold();
}

/* On a phone, what was found is further down. */
function lead() {
  const controls = one('.controls');
  if (controls.getBoundingClientRect().top > innerHeight * .6 || controls.getBoundingClientRect().top < 0) controls.scrollIntoView({behavior: matchMedia('(prefers-reduced-motion:reduce)').matches ? 'auto' : 'smooth', block: 'start'});
}

const fold = () => { unfold.textContent = accounts.every(account => account.hidden || account.open) ? unfold.dataset.fold : unfoldText; };

search.addEventListener('input', show);
byAccount.addEventListener('change', show);
byCategory.addEventListener('change', show);
chips.forEach(chip => chip.addEventListener('click', () => { chosen.type = chip.dataset.type; show(); }));
bars.forEach(bar => bar.addEventListener('click', () => {
  const isOn = chosen.from === bar.dataset.from;
  chosen.from = isOn ? '' : bar.dataset.from;
  chosen.to = isOn ? '' : bar.dataset.to;
  show();
}));
categories.forEach(category => category.addEventListener('click', () => {
  const isOn = category.getAttribute('aria-pressed') === 'true';
  byCategory.value = isOn ? '' : category.dataset.category;
  chosen.type = isOn ? '' : category.dataset.type;
  show();
  if (!isOn) lead();
}));
clear.addEventListener('click', () => {
  search.value = byAccount.value = byCategory.value = '';
  chosen = {...nothing};
  show();
});
unfold.addEventListener('click', () => {
  const open = accounts.some(account => !account.hidden && !account.open);
  accounts.forEach(account => { if (!account.hidden) account.open = open; });
});
accounts.forEach(account => account.addEventListener('toggle', fold));

/* ---------- Other exchange rates ---------- */

const inputs = all('.rates input');
const rates = new Map([[main, 1], ...inputs.map(input => [input.dataset.currency, Number(input.dataset.rate)])]);
const converted = element => element.dataset.parts.split(' ').filter(Boolean).reduce((sum, part) => {
  const at = part.lastIndexOf(':');
  return sum + Math.round(Number(part.slice(at + 1)) * (rates.get(part.slice(0, at)) || 0));
}, 0);

function name() {
  bars.forEach(bar => {
    const [came, went] = all('i', bar).map(converted);
    bar.setAttribute('aria-label', `${bar.dataset.name}: +${write(came, main)}  ${write(-went, main)}`);
    bar.title = bar.getAttribute('aria-label');
  });
}

function convert() {
  all('b[data-parts]').forEach(element => { element.textContent = write(converted(element), main); });
  all('[data-scale]').forEach(scale => {
    const some = all('i[data-parts]', scale).map(element => [element, converted(element)]);
    const of = kind => Math.max(0, ...some.filter(([element]) => element.className === kind).map(([, amount]) => amount));
    /* In the chart, the largest of both share its height. */
    const largest = of('in') + of('out') || 1, total = some.reduce((sum, [, amount]) => sum + amount, 0) || 1;
    scale.style.setProperty('--up', of('in') / largest);
    scale.style.setProperty('--down', of('out') / largest);
    some.forEach(([element, amount]) => {
      element.style.setProperty('--size', amount > 0 ? Math.max(.015, amount / largest) : 0);
      const share = 'share' in scale.dataset && one('.share', element.closest('button'));
      if (share) share.textContent = (amount / total).toLocaleString(language, {style: 'percent'});
    });
  });
  name();
}

/* A point or a comma is the decimal separator. Nothing else can be meant, because a rate has no separators of thousands here. */
inputs.forEach(input => input.addEventListener('input', () => {
  const typed = Number(input.value.trim().replace(',', '.'));
  rates.set(input.dataset.currency, typed > 0 ? typed : Number(input.dataset.rate));
  convert();
}));

name();
show();
})();
