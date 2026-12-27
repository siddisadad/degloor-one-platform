import test from 'node:test';import assert from 'node:assert/strict';import {api,getStoredSession,query,saveSession} from './api.js';
import {validateAuthForm} from './authValidation.js';
test('query preserves zero and escapes values',()=>assert.equal(query({q:'a & b',size:0,category:'',city:null}),'q=a+%26+b&size=0'));
test('validates sign-in without imposing registration password rules',()=>{
  assert.deepEqual(validateAuthForm({email:' user@example.invalid ',password:'x'},false),{});
  assert.deepEqual(validateAuthForm({email:'not-an-email',password:''},false),{
    email:'Enter a valid email address.',
    password:'Enter your password.'
  });
});
test('validates registration name and password boundaries',()=>{
  assert.deepEqual(validateAuthForm({
    email:'user@example.invalid',
    displayName:'  ',
    password:'short'
  },true),{
    displayName:'Enter your full name.',
    password:'Password must be at least 12 characters.'
  });
  assert.deepEqual(validateAuthForm({
    email:'user@example.invalid',
    displayName:'Demo User',
    password:'a'.repeat(72)
  },true),{});
  assert.equal(validateAuthForm({
    email:'user@example.invalid',
    displayName:'Demo User',
    password:'é'.repeat(37)
  },true).password,'Password must be at most 72 UTF-8 bytes.');
});

test('refreshes an expired session and retries the original request',async()=>{
  const descriptor=Object.getOwnPropertyDescriptor(globalThis,'sessionStorage');
  const values=new Map();
  Object.defineProperty(globalThis,'sessionStorage',{configurable:true,value:{getItem:key=>values.get(key)||null,setItem:(key,value)=>values.set(key,value),removeItem:key=>values.delete(key)}});
  const originalFetch=globalThis.fetch;
  const calls=[];
  saveSession({accessToken:'expired-access',refreshToken:'valid-refresh',user:{id:'user-1'}});
  globalThis.fetch=async(url,options)=>{
    calls.push({url,options});
    if(url.endsWith('/auth/refresh')){
      assert.deepEqual(JSON.parse(options.body),{refreshToken:'valid-refresh'});
      return Response.json({accessToken:'new-access',refreshToken:'new-refresh',user:{id:'user-1'}});
    }
    if(options.headers.Authorization==='Bearer expired-access')
      return Response.json({message:'Expired'}, {status:401});
    return Response.json({ok:true});
  };
  try{
    assert.deepEqual(await api('/users/me',{token:'expired-access'}),{ok:true});
    assert.equal(calls.length,3);
    assert.equal(calls[2].options.headers.Authorization,'Bearer new-access');
    assert.equal(getStoredSession().refreshToken,'new-refresh');
  }finally{
    globalThis.fetch=originalFetch;
    if(descriptor)Object.defineProperty(globalThis,'sessionStorage',descriptor);
    else delete globalThis.sessionStorage;
  }
});

test('clears a session when its refresh token is rejected',async()=>{
  const descriptor=Object.getOwnPropertyDescriptor(globalThis,'sessionStorage');
  const values=new Map();
  Object.defineProperty(globalThis,'sessionStorage',{configurable:true,value:{getItem:key=>values.get(key)||null,setItem:(key,value)=>values.set(key,value),removeItem:key=>values.delete(key)}});
  const originalFetch=globalThis.fetch;
  saveSession({accessToken:'expired-access-2',refreshToken:'revoked-refresh',user:{id:'user-2'}});
  globalThis.fetch=async()=>Response.json({message:'Invalid or expired credentials'},{status:401});
  try{
    await assert.rejects(api('/users/me',{token:'expired-access-2'}),{status:401});
    assert.equal(getStoredSession(),null);
  }finally{
    globalThis.fetch=originalFetch;
    if(descriptor)Object.defineProperty(globalThis,'sessionStorage',descriptor);
    else delete globalThis.sessionStorage;
  }
});
