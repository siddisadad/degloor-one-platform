#!/usr/bin/env python3
"""Against a disposable local stack only. Creates uniquely named test accounts and listings."""
import json, os, time, urllib.request, urllib.error, uuid, struct, zlib
from concurrent.futures import ThreadPoolExecutor
base=os.getenv('API_BASE','http://127.0.0.1:8080/api/v1').rstrip('/')
admin_email=os.environ['APP_ADMIN_EMAIL']; admin_password=os.environ['APP_ADMIN_PASSWORD']
nonce=uuid.uuid4().hex[:12]; password='LocalSmoke!'+nonce

def call(path, method='GET', data=None, token=None, expected=200):
    req=urllib.request.Request(base+path, data=None if data is None else json.dumps(data).encode(), method=method, headers={**({'Content-Type':'application/json'} if data is not None else {}),**({'Authorization':'Bearer '+token} if token else {})})
    try:
        with urllib.request.urlopen(req,timeout=10) as r: status=r.status; raw=r.read()
    except urllib.error.HTTPError as e: status=e.code;raw=e.read()
    assert status in (expected if isinstance(expected,tuple) else (expected,)), f'{method} {path}: expected {expected}, got {status}'
    print(f'PASS {method} {path} ({status})')
    payload=json.loads(raw) if raw else None
    return (status,payload) if isinstance(expected,tuple) else payload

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
# Marketplace v0.3: grouped variants, image upload, cart, order/stock/payment lifecycle.
group='Smoke variants '+nonce
p={**p,'variantGroup':group,'variantLabel':'Small','stockQuantity':7}
call('/products/'+pid,'PUT',p,token)
call('/businesses/'+bid+'/products','POST',{**p,'sku':'EMPTY-'+nonce,'variantLabel':''},token,400)
call('/businesses/'+bid+'/products','POST',{**p,'sku':'DUPE-'+nonce,'variantLabel':'small'},token,409)
variant=call('/businesses/'+bid+'/products','POST',{**p,'sku':'LARGE-'+nonce,'variantLabel':'Large','price':20.50},token,201)
assert variant['variantGroup']==group and variant['variantLabel']=='Large'
assert len([x for x in call('/search?q='+nonce)['products'] if x['variantGroup']==group])==2

# Small legitimate PNG generated from a test pixel; no personal or commercial image.
def chunk(kind,data):
    return struct.pack('!I',len(data))+kind+data+struct.pack('!I',zlib.crc32(kind+data)&0xffffffff)
png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('!2I5B',1,1,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b'\x00\x10\x80\x20'))+chunk(b'IEND',b'')
def image_request(product,method,auth=None,content=None,expected=200):
    headers={'Authorization':'Bearer '+auth} if auth else {}
    payload=None
    if content is not None:
        boundary='smoke'+nonce
        headers['Content-Type']='multipart/form-data; boundary='+boundary
        payload=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="fixture.png"\r\nContent-Type: image/png\r\n\r\n'.encode()+content+f'\r\n--{boundary}--\r\n'.encode())
    req=urllib.request.Request(base+'/products/'+product+'/image',data=payload,headers=headers,method=method)
    try:
        with urllib.request.urlopen(req,timeout=10) as r: status=r.status; raw=r.read(); media=r.headers.get('Content-Type')
    except urllib.error.HTTPError as e: status=e.code;raw=e.read();media=e.headers.get('Content-Type')
    assert status==expected, f'{method} image: expected {expected}, got {status}'
    print(f'PASS {method} /products/{product}/image ({status})')
    return raw,media
image_request(pid,'GET',expected=404)
image_request(pid,'PUT',other,png,403)
image_request(pid,'PUT',token,b'not an image',400)
image_request(pid,'PUT',token,b'x'*(2*1024*1024+1),413)
image_request(pid,'PUT',token,png,204)
raw,media=image_request(pid,'GET');assert media=='image/png' and raw.startswith(b'\x89PNG')
assert next(x for x in call('/businesses/'+bid+'/products') if x['id']==pid)['hasImage']
call('/products/'+pid,'DELETE',token=token,expected=204)
image_request(pid,'GET',expected=404)
call('/cart/items','POST',{'productId':pid,'quantity':1},other,404)
call('/products/'+pid,'PUT',p,token)
image_request(pid,'DELETE',other,expected=403)
image_request(pid,'DELETE',token,expected=204)
image_request(pid,'GET',expected=404)

second_business=call('/businesses','POST',{'name':'Other smoke '+nonce,'cityId':city,'category':'Groceries','area':'Test area','address':'Synthetic fixture','description':''},token,201)
bid2=second_business['id'];call('/admin/businesses/'+bid2+'/verification','POST',{'decision':'APPROVED'},admin)
other_product=call('/businesses/'+bid2+'/products','POST',{**p,'sku':'OTHER-'+nonce,'variantGroup':'','variantLabel':'','stockQuantity':2},token,201)['id']
buyer_address=call('/users/me/addresses','POST',a,other,201)
seller_address=call('/users/me/addresses','POST',a,token,201)
call('/cart',expected=401)
assert call('/cart',token=other)['items']==[]
call('/cart/items','POST',{'productId':pid,'quantity':0},other,400)
call('/cart/items','POST',{'productId':pid,'quantity':8},other,409)
cart=call('/cart/items','POST',{'productId':pid,'quantity':2},other,201)
item=cart['items'][0]['id'];assert cart['subtotal']==20.50 and cart['checkoutReady']
assert call('/cart',token=token)['items']==[]
call('/cart/items/'+item,'PUT',{'quantity':1},token,404)
call('/cart/items/'+item,'DELETE',token=token,expected=404)
call('/cart/items','POST',{'productId':other_product,'quantity':1},other,409)
cart=call('/cart/items/'+item,'PUT',{'quantity':3},other);assert cart['subtotal']==30.75
cart=call('/cart/items','POST',{'productId':pid,'quantity':1},other,201);assert cart['items'][0]['quantity']==4
call('/cart/items/'+item,'PUT',{'quantity':8},other,409)
cart=call('/cart/items/'+item,'PUT',{'quantity':2},other)
def checkout_body(cart,fulfillment='DELIVERY',address=buyer_address['id']):
    return {'idempotencyKey':str(uuid.uuid4()),'quote':cart['quote'],'fulfillment':fulfillment,'addressId':address}
body=checkout_body(cart)
call('/orders','POST',{**body,'addressId':seller_address['id']},other,400)
call('/orders','POST',{**body,'addressId':None},other,400)
call('/orders','POST',{**body,'fulfillment':'PICKUP'},other,400)
# Price changes cannot silently change the amount; rejection leaves stock/cart untouched.
p={**p,'price':12.25}
call('/products/'+pid,'PUT',p,token)
call('/orders','POST',body,other,409)
cart=call('/cart',token=other);assert cart['subtotal']==24.50
body=checkout_body(cart)
order=call('/orders','POST',body,other,201)
oid=order['summary']['id'];assert order['summary']['subtotal']==24.50 and order['summary']['paymentStatus']=='PENDING' and order['summary']['status']=='PLACED'
assert order['deliveryAddress']['line1']==a['line1'] and order['items'][0]['quantity']==2
assert call('/orders','POST',body,other,201)['summary']['id']==oid
call('/orders','POST',{**body,'fulfillment':'PICKUP','addressId':None},other,409)
assert call('/cart',token=other)['items']==[]
assert len(call('/orders',token=other))==1
assert call('/orders',token=token)==[]
assert next(x for x in call('/businesses/'+bid+'/products/mine',token=token) if x['id']==pid)['stockQuantity']==5
call('/products/'+pid,'PUT',{**p,'stockQuantity':None},token,409)
call('/products/'+pid,'PUT',{**p,'stockQuantity':1000000},token,409)
call('/orders/'+oid,token=token,expected=404)
call('/orders/'+oid+'/cancel','POST',token=token,expected=404)
call('/businesses/'+bid+'/orders',token=other,expected=403)
call('/businesses/'+bid2+'/orders/'+oid,token=token,expected=404)
assert call('/businesses/'+bid+'/orders',token=token)[0]['id']==oid
assert call('/businesses/'+bid+'/orders/'+oid,token=token)['deliveryAddress']['line1']==a['line1']
call('/users/me/addresses/'+buyer_address['id'],'DELETE',token=other,expected=204)
assert call('/orders/'+oid,token=other)['deliveryAddress']['line1']==a['line1']
cancel=call('/orders/'+oid+'/cancel','POST',token=other);assert cancel['summary']['paymentStatus']=='CANCELLED' and cancel['summary']['status']=='CANCELLED'
call('/orders/'+oid+'/cancel','POST',token=other)
assert next(x for x in call('/businesses/'+bid+'/products/mine',token=token) if x['id']==pid)['stockQuantity']==7
assert len(call('/orders/'+oid,token=other)['history'])==2

# Pickup with explicit cash collection and terminal states.
cart=call('/cart/items','POST',{'productId':pid,'quantity':1},other,201)
pickup=call('/orders','POST',checkout_body(cart,'PICKUP',None),other,201)
poid=pickup['summary']['id'];assert pickup['deliveryAddress'] is None and pickup['summary']['paymentMethod']=='CASH_ON_PICKUP'
def transition(oid,status,cash=False,auth=token,expected=200,business=bid):
    return call('/businesses/'+business+'/orders/'+oid+'/status','POST',{'status':status,'cashCollected':cash},auth,expected)
transition(poid,'COMPLETED',True,expected=409)
transition(poid,'ACCEPTED',auth=other,expected=403)
transition(poid,'ACCEPTED')
transition(poid,'ACCEPTED') # retry must not add history twice
call('/orders/'+poid+'/cancel','POST',token=other,expected=409)
transition(poid,'PREPARING');transition(poid,'READY')
transition(poid,'OUT_FOR_DELIVERY',expected=409)
transition(poid,'COMPLETED',expected=400)
done=transition(poid,'COMPLETED',True)
assert done['summary']['paymentStatus']=='COLLECTED' and len(done['history'])==5
assert len(transition(poid,'COMPLETED',True)['history'])==5
transition(poid,'CANCELLED',expected=409)

# Delivery requires dispatch before completion. Cash collection is explicit.
buyer_address=call('/users/me/addresses','POST',a,other,201)
cart=call('/cart/items','POST',{'productId':variant['id'],'quantity':1},other,201)
delivery=call('/orders','POST',checkout_body(cart,'DELIVERY',buyer_address['id']),other,201)
doid=delivery['summary']['id']
transition(doid,'ACCEPTED');transition(doid,'PREPARING');transition(doid,'READY')
transition(doid,'COMPLETED',True,expected=409)
transition(doid,'OUT_FOR_DELIVERY');transition(doid,'CANCELLED',expected=409)
assert transition(doid,'COMPLETED',True)['summary']['paymentStatus']=='COLLECTED'

# Simultaneous buyers compete for exactly one tracked unit; only one order succeeds.
race=call('/businesses/'+bid+'/products','POST',{**p,'sku':'RACE-'+nonce,'variantGroup':'','variantLabel':'','stockQuantity':1},token,201)['id']
third=create_customer('racebuyer')['accessToken']
cart_a=call('/cart/items','POST',{'productId':race,'quantity':1},other,201)
cart_b=call('/cart/items','POST',{'productId':race,'quantity':1},third,201)
with ThreadPoolExecutor(max_workers=2) as pool:
    jobs=[pool.submit(call,'/orders','POST',checkout_body(c,'PICKUP',None),t,(201,409)) for c,t in [(cart_a,other),(cart_b,third)]]
    results=[f.result() for f in jobs]
assert sorted(status for status,_ in results)==[201,409]
assert next(x for x in call('/businesses/'+bid+'/products/mine',token=token) if x['id']==race)['stockQuantity']==0
winning=next(payload['summary']['id'] for status,payload in results if status==201)
transition(winning,'CANCELLED')
assert next(x for x in call('/businesses/'+bid+'/products/mine',token=token) if x['id']==race)['stockQuantity']==1
# Cart deletion is scoped and checkout of an empty cart is rejected.
loser=third if results[0][0]==201 else other
remaining=call('/cart',token=loser);assert len(remaining['items'])==1
call('/cart/items/'+remaining['items'][0]['id'],'DELETE',token=loser,expected=204)
empty=call('/cart',token=loser);assert empty['items']==[]
call('/orders','POST',checkout_body(empty,'PICKUP',None),loser,409)
# Same idempotency key submitted simultaneously must create exactly one order.
manual=call('/businesses/'+bid+'/products','POST',{**p,'sku':'MANUAL-'+nonce,'variantGroup':'','variantLabel':'','stockQuantity':None},token,201)['id']
same=call('/cart/items','POST',{'productId':manual,'quantity':1},third,201)
# Unpublishing a product already in a cart prevents checkout, but the row can be removed.
call('/products/'+manual,'DELETE',token=token,expected=204)
call('/orders','POST',checkout_body(same,'PICKUP',None),third,409)
call('/products/'+manual,'PUT',{**p,'sku':'MANUAL-'+nonce,'variantGroup':'','variantLabel':'','stockQuantity':None},token)
same=call('/cart',token=third);assert same['checkoutReady']
request=checkout_body(same,'PICKUP',None)
with ThreadPoolExecutor(max_workers=2) as pool:
    jobs=[pool.submit(call,'/orders','POST',request,third,201) for _ in range(2)]
    repeated=[job.result()['summary']['id'] for job in jobs]
assert repeated[0]==repeated[1]
transition(repeated[0],'CANCELLED')
assert next(x for x in call('/businesses/'+bid+'/products/mine',token=token) if x['id']==manual)['stockQuantity'] is None
assert call('/cart',token=third)['items']==[]
new=call('/auth/refresh','POST',{'refreshToken':owner['refreshToken']});call('/users/me',token=token,expected=401)
call('/auth/refresh','POST',{'refreshToken':owner['refreshToken']},expected=401)
call('/auth/logout','POST',token=new['accessToken'],expected=204);call('/users/me',token=new['accessToken'],expected=401)
print('Smoke checks complete.')
