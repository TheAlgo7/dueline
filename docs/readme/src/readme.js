// Dueline's README pictures, drawn by the README Kit (Work\Playbooks\README Kit\render.py).
// Every wide picture has a "-mobile" twin that the README swaps in on screens up to 600 px.
// The phone screens come from scripts/readme-shots.py: the real app on the emulators with an
// invented household (a landlord, a parking attendant, a phone bill), at 393x852 and 2x.
const AMBER = 'oklch(0.84 0.148 78)', INK = 'oklch(0.965 0.006 85)';
const WARM = (at) => `radial-gradient(900px 720px at ${at}, #3d2c0e 0%, rgba(61,44,14,0) 70%), linear-gradient(180deg,#141210,#0b0a09)`;
const bar = { bar: true, barColor: '#f3efe8' };
const P = (src, x, y, w, rot = 0, z = 20, glow = null) => ({ type: 'phone', src, x, y, w, rot, z, glow, ...bar });
const wideLine = { width: 20, color: AMBER, points: [[-40, 712], [400, 690], [800, 730], [1640, 650]] };
const tallLine = (y) => ({ width: 26, color: AMBER, points: [[-40, y], [400, y - 40], [800, y + 10], [1120, y - 50]] });

const panel = (head, sub, items, at = '74% 56%') => ({
  w: 1600, h: 760, bg: WARM(at), color: INK, accent: AMBER,
  head: { x: 76, y: 180, size: 150, max: 530, lines: head }, sub: { x: 80, width: 500, size: 27, text: sub },
  line: wideLine, items,
});
const tall = (head, sub, items, h = 1300) => ({
  w: 1080, h, bg: WARM('60% 72%'), color: INK, accent: AMBER,
  head: { x: 64, y: 80, size: 180, max: 950, lines: head }, sub: { x: 70, width: 930, size: 36, text: sub },
  line: tallLine(h - 40), items,
});

window.README = {
  name: 'Dueline', icon: 'icon.png',
  layouts: {
    hero: {
      w: 1600, h: 820, bg: WARM('76% 58%'), color: INK, accent: AMBER,
      brand: { x: 80, y: 74, size: 30 },
      head: { x: 76, y: 236, size: 150, max: 600, lines: ['Every payment,', 'one line'] },
      sub: { x: 80, width: 500, size: 27, gap: 34, text: 'Card bills, rent, subscriptions and the people you pay by UPI, on one calm timeline.' },
      line: { width: 20, color: AMBER, points: [[-40, 770], [300, 724], [640, 708], [900, 772], [1200, 714], [1640, 752]] },
      items: [P('calendar.png', 760, 150, 250, -6), P('due.png', 1010, 90, 280, 0, 24), P('pay.png', 1300, 150, 250, 6, 22)],
    },
    'hero-mobile': {
      w: 1080, h: 1350, bg: WARM('60% 76%'), color: INK, accent: AMBER,
      brand: { x: 70, y: 70, size: 38 },
      head: { x: 64, y: 196, size: 200, max: 950, lines: ['Every payment,', 'one line'] },
      sub: { x: 70, width: 930, size: 38, text: 'Card bills, rent, subscriptions and the people you pay by UPI, on one calm timeline.' },
      line: { width: 26, color: AMBER, points: [[-40, 1300], [300, 1250], [600, 1296], [1120, 1222]] },
      items: [P('calendar.png', 64, 700, 280, -6), P('due.png', 400, 680, 290, 0, 24), P('pay.png', 736, 700, 280, 6, 22)],
    },

    due: panel(['Needs you,', 'or handled'], 'The big number is only what needs you this week. AutoPays sit apart in their own quieter colour, and nothing counts as paid until you say so.', [
      { type: 'pop', src: 'pop-due.png', x: 640, y: 190, w: 520, rot: -3, radius: 26, z: 30 },
      P('due.png', 1190, 90, 290, 4, 24, AMBER),
    ]),
    'due-mobile': tall(['Needs you,', 'or handled'], 'The big number is only what needs you this week. AutoPays sit apart, and nothing counts as paid until you say so.', [
      { type: 'pop', src: 'pop-due.png', x: 40, y: 640, w: 600, rot: -3, radius: 28, z: 30 },
      P('due.png', 650, 560, 340, 4, 24, AMBER),
    ], 1330),

    pay: panel(['Pay in', 'one tap'], 'UPI opens your own UPI app with the payee and amount filled in, a laptop shows a QR code, and one sheet adds anything you pay.', [
      P('pay.png', 960, 90, 280, -4, 24, AMBER), P('add.png', 1260, 120, 270, 5, 22),
    ]),
    'pay-mobile': tall(['Pay in', 'one tap'], 'UPI opens your own UPI app with the payee and amount filled in, and one sheet adds anything you pay.', [
      P('pay.png', 90, 590, 330, -4, 24, AMBER), P('add.png', 590, 620, 330, 5, 22),
    ], 1360),

    calendar: panel(['Every date,', 'at a glance'], 'A month of due dates in the state colours, with what is due, what is paid and what still needs you.', [
      { type: 'pop', src: 'pop-cal.png', x: 640, y: 330, w: 520, rot: -3, radius: 22, z: 30 },
      P('calendar.png', 1190, 90, 290, 4, 24, AMBER),
    ]),
    'calendar-mobile': tall(['Every date,', 'at a glance'], 'A month of due dates in the state colours, with what is due, paid and still needs you.', [
      { type: 'pop', src: 'pop-cal.png', x: 40, y: 760, w: 600, rot: -3, radius: 24, z: 30 },
      P('calendar.png', 650, 560, 340, 4, 24, AMBER),
    ], 1330),
  },
};
