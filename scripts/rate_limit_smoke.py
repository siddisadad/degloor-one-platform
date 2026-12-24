#!/usr/bin/env python3
"""Disposable fresh API configured APP_RATE_LIMIT_AUTH_PER_MINUTE=2 only."""
import json, os, time, urllib.request, urllib.error
base=os.getenv('API_BASE','http://127.0.0.1:8080/api/v1')
# Ensure the three attempts run within the same fixed window.
if time.time()%60>50: time.sleep(61-time.time()%60)
payload=json.dumps({'email':'synthetic-unknown@example.invalid','password':'synthetic-invalid-password'}).encode()
for i,status in enumerate([401,401,429,429]):
    request=urllib.request.Request(base+'/auth/login',method='POST',data=payload,headers={'Content-Type':'application/json','X-Forwarded-For':f'192.0.2.{i+1}'})
    try:
        with urllib.request.urlopen(request,timeout=10) as r: actual=r.status; headers=r.headers; body=json.load(r)
    except urllib.error.HTTPError as r: actual=r.code; headers=r.headers; body=json.load(r)
    assert actual==status,(actual,status,body)
    if status==429:
        assert body['code']=='RATE_LIMITED' and 1<=int(headers['Retry-After'])<=60 and headers['Cache-Control']=='no-store'
    print(f'PASS login {i+1}: {actual}')
with urllib.request.urlopen(base+'/platform/notice',timeout=10) as r:
    assert r.status==200
print('PASS public API unaffected by authentication bucket; spoofed forwarding headers did not bypass the limit.')
