// Renders the Kzo IPTV logo to out/*.svg and out/*.png (from this folder: npm install, then npm run render)
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import puppeteer from 'puppeteer';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Mark, Banner, Lockup } from './Logo.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const out = path.join(here, 'out');
fs.mkdirSync(out, { recursive: true });

const h = React.createElement;
const page = (body, bg) =>
  `<!doctype html><meta charset="utf-8"><style>html,body{margin:0;background:${bg}}</style>${body}`;

fs.writeFileSync(path.join(out, 'kzo-icon.svg'), renderToStaticMarkup(h(Mark, { size: 512 })));

const jobs = [
  { file: 'kzo-icon-512.png', el: h(Mark, { size: 512 }), w: 512, h: 512, transparent: true },
  { file: 'kzo-icon-192.png', el: h(Mark, { size: 192 }), w: 192, h: 192, transparent: true },
  { file: 'kzo-banner-640x360.png', el: h(Banner, { width: 640 }), w: 640, h: 360 },
  { file: 'kzo-banner-1280x720.png', el: h(Banner, { width: 1280 }), w: 1280, h: 720 },
  { file: 'kzo-lockup.png', el: h(Lockup), w: 760, h: 290, transparent: true },
];

const browser = await puppeteer.launch({ headless: true });
try {
  for (const j of jobs) {
    const p = await browser.newPage();
    await p.setViewport({ width: j.w, height: j.h, deviceScaleFactor: 1 });
    await p.setContent(page(renderToStaticMarkup(j.el), j.transparent ? 'transparent' : '#0C0D10'));
    await p.screenshot({ path: path.join(out, j.file), omitBackground: !!j.transparent });
    await p.close();
    console.log('wrote', j.file);
  }
} finally {
  await browser.close();
}
