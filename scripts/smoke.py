#!/usr/bin/env python3
"""Against a disposable local stack only. Creates uniquely named test accounts and listings."""
import json, os, time, urllib.request, urllib.error, uuid
base=os.getenv('API_BASE','http://127.0.0.1:8080/api/v1').rstrip('/')
admin_email=os.environ['APP_ADMIN_EMAIL']; admin_password=os.environ['APP_ADMIN_PASSWORD']
nonce=uuid.uuid4().hex[:12]; password='LocalSmoke!'+nonce

def call(path, method='GET', data=None, token=None, expected=200):
    req=urllib.request.Request(base+path, data=None if data is None else json.dumps(data).encode(), method=method, headers={**({'Content-Type':'application/json'} if data is not None else {}),**({'Authorization':'Bearer '+token} if token else {})})
    try:
        with urllib.request.urlopen(req,timeout=10) as r: status=r.status; raw=r.read()
    except urllib.error.HTTPError as e: status=e.code;raw=e.read()
    assert status==expected, f'{method} {path}: expected {expected}, got {status}'
    print(f'PASS {method} {path} ({status})')
    return json.loads(raw) if raw else None

def create_customer(label):
    email=f'{label}-{nonce}@example.invalid'
    call('/auth/register','POST',{'email':email,'displayName':label,'password':password},expected=201)
    return call('/auth/login','POST',{'email':email,'password':password})

owner=create_customer('owner'); outsider=create_customer('outsider'); token=owner['accessToken']; other=outsider['accessToken']
call('/auth/login','POST',{'email':owner['user']['email'],'password':'wrong-password'},expected=401)
call('/users/me',token=token)
call('/users/me',expected=401)
city=call('/cities')[0]['id']; admin=call('/auth/login','POST',{'email':admin_email,'password':admin_password})['accessToken']
# Profile, address defaults, and address ownership (v0.2.0).
updated=call('/users/me','PUT',{'displayName':'Updated smoke owner'},token);assert updated['displayName']=='Updated smoke owner'
assert call('/users/me',token=token)['displayName']=='Updated smoke owner'
call('/users/me','PUT',{'displayName':' '},token,400)
call('/users/me/addresses',expected=401)
assert call('/users/me/addresses',token=token)==[]
a={'label':'Home','recipientName':'Smoke user','phone':'9000000000','line1':'Test house','line2':'Fixture only','area':'Test area','cityId':city,'postalCode':'431717','isDefault':False}
call('/users/me/addresses','POST',{**a,'postalCode':'abc'},token,400)
first=call('/users/me/addresses','POST',a,token,201);assert first['isDefault'] is True
second=call('/users/me/addresses','POST',{**a,'label':'Work','isDefault':True},token,201);assert second['isDefault'] is True
rows=call('/users/me/addresses',token=token);assert sum(x['isDefault'] for x in rows)==1 and rows[0]['id']==second['id']
assert call('/users/me/addresses',token=other)==[]
call('/users/me/addresses/'+first['id'],'PUT',a,other,404)
call('/users/me/addresses/'+first['id']+'/default','PUT',None,other,404)
call('/users/me/addresses/'+first['id'],'DELETE',token=other,expected=404)
changed=call('/users/me/addresses/'+first['id'],'PUT',{**a,'label':'Other'},token);assert changed['label']=='Other'
call('/users/me/addresses/'+first['id']+'/default','PUT',None,token)
call('/users/me/addresses/'+first['id'],'DELETE',token=token,expected=204)
assert call('/users/me/addresses',token=token)[0]['isDefault'] is True
call('/users/me/addresses/'+second['id'],'DELETE',token=token,expected=204)
assert call('/users/me/addresses',token=token)==[]
b=call('/businesses','POST',{'name':'Smoke '+nonce,'cityId':city,'category':'Groceries','area':'Test area','address':'Development fixture (not a real business)','description':'CI smoke test'},token,201)
bid=b['id']; assert b['status']=='PENDING'
call('/businesses/'+bid,expected=404)
call('/admin/businesses/pending',token=token,expected=403)
call('/admin/businesses/'+bid+'/verification','POST',{'decision':'APPROVED'},admin)
assert call('/businesses/'+bid)['verified'] is True
profile={'publicPhone':'9000000000','openingHours':'Mon–Sat 10:00–18:00','description':'Smoke public profile'}
call('/businesses/'+bid+'/profile','PUT',profile,other,403)
call('/businesses/'+bid+'/profile','PUT',{**profile,'publicPhone':'123'},token,400)
call('/businesses/'+bid+'/profile','PUT',profile,token)
public=call('/businesses/'+bid);assert public['publicPhone']=='9000000000' and public['openingHours']==profile['openingHours']
p={'name':'Smoke product '+nonce,'category':'Groceries','description':'Sample','price':10.25,'published':True,'inStock':True,'sku':'SMOKE-'+nonce,'variantLabel':'500 g','stockQuantity':7}
created=call('/businesses/'+bid+'/products','POST',p,token,201);pid=created['id'];assert created['stockQuantity']==7 and created['sku']==p['sku']
call('/businesses/'+bid+'/products','POST',{**p,'sku':p['sku'].lower()},token,409)
call('/businesses/'+bid+'/products','POST',{**p,'sku':'NEG','stockQuantity':-1},token,400)
zero=call('/products/'+pid,'PUT',{**p,'stockQuantity':0},token);assert not zero['inStock'] and zero['stockQuantity']==0
private=call('/businesses/'+bid+'/products/mine',token=token)[0];assert private['stockQuantity']==0
public=call('/businesses/'+bid+'/products')[0];assert public['sku'] is None and public['stockQuantity'] is None and public['variantLabel']=='500 g' and not public['inStock']
call('/products/'+pid,'PUT',p,token)
call('/products/'+pid,'PUT',p,other,403)
result=call('/search?q='+nonce);assert any(a['id']==bid for a in result['businesses']);assert any(a['id']==pid for a in result['products'])
call('/products/'+pid,'DELETE',token=token,expected=204)
assert not any(a['id']==pid for a in call('/search?q='+nonce)['products'])
new=call('/auth/refresh','POST',{'refreshToken':owner['refreshToken']});call('/users/me',token=token,expected=401)
call('/auth/refresh','POST',{'refreshToken':owner['refreshToken']},expected=401)
call('/auth/logout','POST',token=new['accessToken'],expected=204);call('/users/me',token=new['accessToken'],expected=401)
print('Smoke checks complete.')
