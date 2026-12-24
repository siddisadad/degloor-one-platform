import test from 'node:test';import assert from 'node:assert/strict';import {query} from './api.js';
test('query preserves zero and escapes values',()=>assert.equal(query({q:'a & b',size:0,category:'',city:null}),'q=a+%26+b&size=0'));
