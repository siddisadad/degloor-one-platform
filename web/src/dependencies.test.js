import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import ReactDOM from 'react-dom';
import { renderToStaticMarkup } from 'react-dom/server';
import { readFileSync } from 'node:fs';

test('React and React DOM use the same exact installed and declared versions', () => {
  const manifest = JSON.parse(readFileSync(new URL('../package.json', import.meta.url)));
  const lock = JSON.parse(readFileSync(new URL('../package-lock.json', import.meta.url)));
  const version = manifest.dependencies.react;
  assert.match(version, /^\d+\.\d+\.\d+$/, 'Pin the same stable React release for both runtime packages');
  assert.equal(manifest.dependencies['react-dom'], version);
  assert.equal(lock.packages['node_modules/react'].version, version);
  assert.equal(lock.packages['node_modules/react-dom'].version, version);
  assert.equal(React.version, version);
  assert.equal(ReactDOM.version, version);
  assert.equal(renderToStaticMarkup(React.createElement('span', null, 'Degloor One')), '<span>Degloor One</span>');
});
