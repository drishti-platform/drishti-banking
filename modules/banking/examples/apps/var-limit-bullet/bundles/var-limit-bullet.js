// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. Proprietary.
// Code panel of var-limit-bullet: one bullet bar per node, official VaR against its limit, with a marker at the limit. Picking a bar
// emits node-picked. It draws what the server sent and computes no figure beyond bar lengths. It judges no limit status (no colour by
// use): where a limit is near or breached is the server's and the site's to say.
'use strict';
const h = drishti.h;
const WIDTH = 640, ROW = 28, LEFT = 180, BAR = 380;
let rows = [];
let picked = '';

function bar(node, i, max) {
  const y = 8 + i * ROW;
  const width = BAR * Number(node.VAR) / max;
  const mark = LEFT + BAR * Number(node.LIMIT) / max;
  return h('g', { key: node.NODE_ID, role: 'button', tabindex: 0, 'aria-label': String(node.NODE_NAME) + ', VaR ' + node.VAR + ', limit ' + node.LIMIT,
    'aria-pressed': picked === node.NODE_ID, on: { click: () => pick(node.NODE_ID), keydown: (e) => { if (e.key === 'Enter') { pick(node.NODE_ID); } } } },
    h('rect', { x: 0, y: y - 4, width: WIDTH, height: ROW - 2, fill: 'transparent' }),
    h('text', { x: 4, y: y + 12, 'font-size': 12, fill: 'currentColor' }, String(node.NODE_NAME)),
    h('rect', { x: LEFT, y: y, width: width > 0 ? width : 0, height: 14, fill: '#175cd3' }),
    h('line', { x1: mark, y1: y - 3, x2: mark, y2: y + 17, stroke: 'currentColor', 'stroke-width': 2 }));
}

function draw() {
  let max = 1;
  for (const r of rows) { max = Math.max(max, Number(r.VAR) || 0, Number(r.LIMIT) || 0); }
  const height = 16 + rows.length * ROW;
  drishti.render(h('svg', { viewBox: '0 0 ' + WIDTH + ' ' + height, width: WIDTH, height: height, role: 'group', 'aria-label': 'Official VaR against limit by node' },
    rows.map((r, i) => bar(r, i, max))));
  drishti.size(height);
}

function pick(id) {
  picked = id;
  draw();
  drishti.emit('node-picked', { node: id });
}

async function start() {
  const page = await drishti.read('nodes', { start: 0, size: 200 });
  rows = page.rows;
  draw();
  drishti.ready();
}

start();
