// Kzo IPTV logo as React components (no JSX, so it runs with plain Node). Rendered to SVG/PNG by render.mjs.
import React from 'react';

const h = React.createElement;

export const COLORS = {
  room: '#0C0D10',
  roomHigh: '#1B1D24',
  ink: '#ECE8DF',
  inkDim: '#9A9AA3',
  marker: '#F6D44D',
};

// A TV screen with a lightning bolt: "zap" (channel zapping) and "fast" in one shape.
// viewBox 0 0 512 512. `bare` drops the rounded-square background (for use on other surfaces).
export function Mark({ size = 512, bare = false, id = 'k' }) {
  const bolt = 'M 286 148 L 186 272 L 248 272 L 226 350 L 332 214 L 270 214 Z';
  return h(
    'svg',
    { xmlns: 'http://www.w3.org/2000/svg', viewBox: '0 0 512 512', width: size, height: size },
    h(
      'defs',
      null,
      h('linearGradient', { id: `${id}-bg`, x1: 0, y1: 0, x2: 0, y2: 1 },
        h('stop', { offset: '0', stopColor: COLORS.roomHigh }),
        h('stop', { offset: '1', stopColor: COLORS.room })),
      h('radialGradient', { id: `${id}-glow`, cx: '50%', cy: '48%', r: '55%' },
        h('stop', { offset: '0', stopColor: COLORS.marker, stopOpacity: 0.28 }),
        h('stop', { offset: '1', stopColor: COLORS.marker, stopOpacity: 0 })),
      h('linearGradient', { id: `${id}-bolt`, x1: 0, y1: 0, x2: 0, y2: 1 },
        h('stop', { offset: '0', stopColor: '#FFE98A' }),
        h('stop', { offset: '1', stopColor: COLORS.marker })),
    ),
    !bare && h('rect', { x: 0, y: 0, width: 512, height: 512, rx: 116, fill: `url(#${id}-bg)` }),
    // screen glow, then the screen frame
    h('rect', { x: 100, y: 118, width: 312, height: 244, rx: 52, fill: `url(#${id}-glow)` }),
    h('rect', { x: 100, y: 118, width: 312, height: 244, rx: 52, fill: 'none', stroke: COLORS.marker, strokeWidth: 20 }),
    // stand
    h('rect', { x: 192, y: 392, width: 128, height: 20, rx: 10, fill: COLORS.marker }),
    // the bolt
    h('path', { d: bolt, fill: `url(#${id}-bolt)`, stroke: COLORS.marker, strokeWidth: 6, strokeLinejoin: 'round' }),
  );
}

export function Wordmark({ scale = 1 }) {
  const f = "'Segoe UI', 'Roboto', 'Helvetica Neue', Arial, sans-serif";
  return h(
    'div',
    { style: { fontFamily: f, lineHeight: 1, color: COLORS.ink } },
    h('div', { style: { fontSize: 128 * scale, fontWeight: 700, letterSpacing: -3 * scale } }, 'Kzo'),
    h('div', {
      style: {
        fontSize: 46 * scale, fontWeight: 600, letterSpacing: 18 * scale,
        color: COLORS.marker, marginTop: 6 * scale, paddingLeft: 6 * scale,
      },
    }, 'IPTV'),
  );
}

// Android TV home banner (16:9): mark on the left, wordmark on the right.
export function Banner({ width = 1280 }) {
  const s = width / 1280;
  return h(
    'div',
    {
      style: {
        width, height: 720 * s, display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 64 * s,
        background: `radial-gradient(ellipse at 28% 45%, #23262f 0%, ${COLORS.room} 62%)`,
      },
    },
    h(Mark, { size: 430 * s, id: 'b' }),
    h(Wordmark, { scale: s * 1.75 }),
  );
}

// Horizontal logo on transparent background (docs, splash).
export function Lockup() {
  return h(
    'div',
    { style: { display: 'flex', alignItems: 'center', gap: 36, padding: 24 } },
    h(Mark, { size: 200, id: 'l' }),
    h(Wordmark, { scale: 1 }),
  );
}
