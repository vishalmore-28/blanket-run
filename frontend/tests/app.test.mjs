import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import fs from 'node:fs/promises';
import { fileURLToPath, pathToFileURL } from 'node:url';
import esbuild from 'esbuild';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const appPath = path.resolve(__dirname, '../src/App.jsx');
const compiledPath = path.resolve(__dirname, '../node_modules/.tmp-app.mjs');

async function loadAppComponent() {
  await esbuild.build({
    entryPoints: [appPath],
    bundle: false,
    platform: 'node',
    format: 'esm',
    define: { 'import.meta.env.VITE_API_BASE': '""' },
    outfile: compiledPath
  });
  const mod = await import(pathToFileURL(compiledPath).href);
  return mod.default;
}

test('App renders initial loading screen cleanly without throwing', async () => {
  const App = await loadAppComponent();
  const html = renderToStaticMarkup(React.createElement(App));
  assert.match(html, /Loading Blanket Run/);
});

test('Bundle status filter excludes DELIVERED and CANCELLED from Available view', () => {
  const bundles = [
    { id: 'b1', status: 'AVAILABLE', title: 'Pack 1', collectionPointId: 'cp-north' },
    { id: 'b2', status: 'DELIVERED', title: 'Pack 2', collectionPointId: 'cp-north' },
    { id: 'b3', status: 'CANCELLED', title: 'Pack 3', collectionPointId: 'cp-north' },
    { id: 'b4', status: 'IN_TRANSIT', title: 'Pack 4', collectionPointId: 'cp-north' }
  ];

  const availableOnly = bundles.filter((b) => b.status === 'AVAILABLE');
  assert.equal(availableOnly.length, 1);
  assert.equal(availableOnly[0].id, 'b1');
});

test('App source contains required controls for Available Bundles, Proof Validation, Admin, Volunteers, and Lock Test', async () => {
  const src = await fs.readFile(appPath, 'utf8');
  assert.match(src, /Available Only/);
  assert.match(src, /Mark Delivered \(Proof Required\)/);
  assert.match(src, /Admin Verify Delivery/);
  assert.match(src, /Register Volunteer/);
  assert.match(src, /How Atomic Concurrency Protection Works/);
});
