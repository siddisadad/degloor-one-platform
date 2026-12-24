#!/usr/bin/env python3
"""Against a disposable local stack only. Creates uniquely named test accounts and listings."""
import json, os, time, urllib.request, urllib.error, uuid, struct, zlib, hmac, hashlib
from concurrent.futures import ThreadPoolExecutor
from threading import Lock
from datetime import datetime,timezone,timedelta
print_lock=Lock()
def passed(message):
    with print_lock: print(message,flush=True)
base=os.getenv('API_BASE','http://127.0.0.1:8080/api/v1').rstrip('/')
admin_email=os.environ['APP_ADMIN_EMAIL']; admin_password=os.environ['APP_ADMIN_PASSWORD']
nonce=uuid.uuid4().hex[:12]; password='LocalSmoke!'+nonce

def call(path, method='GET', data=None, token=None, expected=200):
    req=urllib.request.Request(base+path, data=None if data is None else json.dumps(data).encode(), method=method, headers={**({'Content-Type':'application/json'} if data is not None else {}),**({'Authorization':'Bearer '+token} if token else {})})
    try:
        with urllib.request.urlopen(req,timeout=10) as r: status=r.status; raw=r.read()
    except urllib.error.HTTPError as e: status=e.code;raw=e.read()
    assert status in (expected if isinstance(expected,tuple) else (expected,)), f'{method} {path}: expected {expected}, got {status}'
    passed(f'PASS {method} {path} ({status})')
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
    passed(f'PASS {method} /products/{product}/image ({status})')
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
# v0.4 payment and delivery. Sandbox is deliberately opt-in; test fixtures never touch money.
sandbox_enabled=call('/payments/options',token=other)['sandboxEnabled']
pay_product=call('/businesses/'+bid+'/products','POST',{**p,'sku':'PAY-'+nonce,'variantGroup':'','variantLabel':'','stockQuantity':20,'price':35.25},token,201)['id']
def buy(auth=other,mode='PICKUP',method='CASH',fee=0,address=None,product=pay_product,expected=201):
    c=call('/cart/items','POST',{'productId':product,'quantity':1},auth,201)
    body={**checkout_body(c,'PICKUP' if mode=='PICKUP' else 'DELIVERY',address),'deliveryMode':mode,'paymentMethod':method,'expectedDeliveryFee':fee}
    return call('/orders','POST',body,auth,expected),body
def payment_create(order,auth=other,expected=200):
    return call('/payments/create','POST',{'orderId':order},auth,expected)
def signature(raw,at=None):
    at=str(int(time.time()) if at is None else at)
    secret=os.environ['APP_PAYMENT_SANDBOX_SECRET'].encode()
    return at,hmac.new(secret,at.encode()+b'.'+raw,hashlib.sha256).hexdigest()
def webhook(raw,expected=200,sign=True,at=None):
    stamp,sig=signature(raw,at) if sign else (str(int(time.time())),'0'*64)
    req=urllib.request.Request(base+'/payments/webhook',data=raw,method='POST',headers={'Content-Type':'application/json','X-Sandbox-Timestamp':stamp,'X-Sandbox-Signature':sig})
    try:
        with urllib.request.urlopen(req,timeout=10) as r: status=r.status;payload=r.read()
    except urllib.error.HTTPError as e:status=e.code;payload=e.read()
    assert status==expected, f'webhook expected {expected}, got {status}'
    passed(f'PASS POST /payments/webhook ({status})')
    return json.loads(payload)
def event(attempt,outcome='SUCCESS',amount=None):
    return {'eventId':str(uuid.uuid4()),'attemptId':attempt['id'],'providerReference':str(uuid.uuid4()),'outcome':outcome,'amountMinor':attempt['amountMinor'] if amount is None else amount,'currency':'INR'}
if sandbox_enabled:
    upi,_=buy(method='UPI_SANDBOX');uid=upi['summary']['id']
    assert upi['summary']['paymentStatus']=='PENDING' and upi['summary']['total']==35.25
    transition(uid,'ACCEPTED',expected=409)
    payment_create(uid,token,404)
    call('/payments/orders/'+uid,token=token,expected=404)
    with ThreadPoolExecutor(max_workers=2) as pool:
        attempts=[f.result() for f in [pool.submit(payment_create,uid),pool.submit(payment_create,uid)]]
    first=attempts[0];assert first['id']==attempts[1]['id'] and first['amountMinor']==3525
    call('/payments/sandbox/'+first['id']+'/simulate','POST',{'outcome':'SUCCESS'},token,404)
    failed=call('/payments/sandbox/'+first['id']+'/simulate','POST',{'outcome':'FAILED'},other);assert failed['payment']['status']=='FAILED' and len(failed['transactions'])==1
    assert len(call('/payments/sandbox/'+first['id']+'/simulate','POST',{'outcome':'FAILED'},other)['transactions'])==1
    attempt=payment_create(uid);assert attempt['id']!=first['id']
    good=event(attempt);raw=json.dumps(good).encode()
    webhook(raw,401,sign=False);webhook(raw,401,at=int(time.time())-600)
    webhook(b'x'*4097,413)
    webhook(json.dumps(event(attempt,amount=1)).encode(),409)
    webhook(json.dumps({**good,'currency':'USD'}).encode(),400)
    # Concurrent duplicate callback deliveries both acknowledge the same immutable event.
    with ThreadPoolExecutor(max_workers=2) as pool:
        results=[f.result() for f in [pool.submit(webhook,raw),pool.submit(webhook,raw)]]
    assert all(v['payment']['status']=='SUCCESS' and len(v['transactions'])==2 for v in results)
    webhook(json.dumps({**good,'providerReference':str(uuid.uuid4())}).encode(),409)
    webhook(json.dumps(event(first)).encode(),409)
    paid=call('/orders/'+uid,token=other);assert paid['summary']['paymentStatus']=='SUCCESS'
    call('/orders/'+uid+'/cancel','POST',token=other,expected=409)
    transition(uid,'ACCEPTED');transition(uid,'PREPARING');transition(uid,'READY')
    transition(uid,'COMPLETED',True,expected=400)
    assert transition(uid,'COMPLETED',False)['summary']['paymentStatus']=='SUCCESS'
    call('/admin/payments',token=other,expected=403)
    ledger=call('/admin/payments/'+uid,token=admin);assert ledger['payment']['amount']==35.25 and len(ledger['transactions'])==2
    assert any(row['orderId']==uid for row in call('/admin/payments?status=SUCCESS',token=admin))
    pending,_=buy(method='UPI_SANDBOX');pendingid=pending['summary']['id'];attempt=payment_create(pendingid)
    call('/orders/'+pendingid+'/cancel','POST',token=other)
    webhook(json.dumps(event(attempt)).encode(),409)
    assert call('/payments/orders/'+pendingid,token=other)['attempts'][0]['status']=='CANCELLED'
else:
    webhook(b'{}',503,sign=False)
    _,body=buy(method='UPI_SANDBOX',expected=503)
    c=call('/cart',token=other)
    for i in c['items']:call('/cart/items/'+i['id'],'DELETE',token=other,expected=204)

# Create an isolated test zone and approved partner profiles.
zone_pin='431718'
zone_address=call('/users/me/addresses','POST',{**a,'postalCode':zone_pin,'label':'Zone test'},other,201)['id']
outside=call('/users/me/addresses','POST',{**a,'postalCode':'431719','label':'Outside'},other,201)['id']
call('/delivery/options?addressId='+zone_address,token=token,expected=404)
zone_path='/admin/delivery-zones/'+city+'/'+zone_pin
zone_data={'name':'Smoke zone '+nonce,'fee':15.00,'active':True}
call(zone_path,'PUT',zone_data,other,403)
# Deactivate first so previous smoke runs cannot accidentally make the zone available.
call(zone_path,'PUT',{**zone_data,'active':False},admin)
assert not call('/delivery/options?addressId='+zone_address,token=other)['platformAvailable']
call(zone_path,'PUT',zone_data,admin)
assert call('/delivery/options?addressId='+zone_address,token=other)['platformFee']==15
assert not call('/delivery/options?addressId='+outside,token=other)['platformAvailable']
assert any(z['postalCode']==zone_pin for z in call('/admin/delivery-zones',token=admin))
# Check unavailable and changed quotes without consuming cart or inventory.
c=call('/cart/items','POST',{'productId':pay_product,'quantity':1},other,201)
body={**checkout_body(c,'DELIVERY',outside),'deliveryMode':'PLATFORM_DELIVERY','paymentMethod':'CASH','expectedDeliveryFee':15}
call('/orders','POST',body,other,409)
body={**body,'addressId':zone_address}
call(zone_path,'PUT',{**zone_data,'fee':18},admin)
call('/orders','POST',body,other,409)
call('/orders','POST',{**body,'expectedDeliveryFee':None},other,400)
call(zone_path,'PUT',zone_data,admin)
platform_order=call('/orders','POST',body,other,201);platform_id=platform_order['summary']['id'];delivery_id=platform_order['summary']['deliveryId']
assert platform_order['summary']['total']==50.25 and platform_order['summary']['deliveryFee']==15 and platform_order['summary']['deliveryStatus']=='CREATED'
assert call('/orders','POST',body,other,201)['summary']['id']==platform_id
assert call('/payments/orders/'+platform_id,token=other)['payment']['amount']==50.25
assert call('/deliveries/'+delivery_id,token=other)['summary']['status']=='CREATED'
call('/deliveries/'+delivery_id,token=third,expected=404)

def courier(label,reject_first=False):
    account=create_customer(label);auth=account['accessToken'];identifier=account['user']['id']
    data={'cityId':city,'phone':'9000000000','vehicle':'Bicycle fixture'}
    call('/delivery-partners/me',token=auth,expected=404)
    call('/delivery-partners/me/availability','PUT',{'available':True},auth,403)
    assert call('/delivery-partners/me','PUT',data,auth)['status']=='PENDING'
    call('/admin/delivery-partners/'+identifier+'/verification','POST',{'decision':'APPROVED'},auth,403)
    if reject_first:
        call('/admin/delivery-partners/'+identifier+'/verification','POST',{'decision':'REJECTED'},admin,400)
        call('/admin/delivery-partners/'+identifier+'/verification','POST',{'decision':'REJECTED','note':'Synthetic review'},admin)
        call('/delivery-partners/me','PUT',data,auth)
    call('/admin/delivery-partners/'+identifier+'/verification','POST',{'decision':'APPROVED'},admin)
    assert call('/delivery-partners/me/availability','PUT',{'available':True},auth)['available']
    return identifier,auth
courier1,ct1=courier('courier-one',True);courier2,ct2=courier('courier-two')
def assign(delivery,partner,auth=admin,expected=200):return call('/admin/deliveries/'+delivery+'/assign','POST',{'partnerId':partner},auth,expected)
def progress(delivery,status,cash=False,auth=ct2,expected=200):return call('/deliveries/'+delivery+'/status','POST',{'status':status,'cashCollected':cash},auth,expected)
assign(delivery_id,courier1,expected=409)
transition(platform_id,'ACCEPTED')
assign(delivery_id,courier1,auth=other,expected=403)
assign(delivery_id,courier1)
assert call('/deliveries/'+delivery_id,token=ct1)['deliveryAddress'] is None
call('/deliveries/'+delivery_id+'/accept','POST',{'accept':True},ct2,404)
call('/deliveries/'+delivery_id+'/accept','POST',{},ct1,400)
assert call('/deliveries/'+delivery_id+'/accept','POST',{'accept':False},ct1)['summary']['status']=='CREATED'
call('/deliveries/'+delivery_id,token=ct1,expected=404)
assign(delivery_id,courier2)
assert call('/deliveries/'+delivery_id+'/accept','POST',{'accept':True},ct2)['deliveryAddress']['postalCode']==zone_pin
assert call('/delivery-partners/me/assignments',token=ct2)[0]['id']==delivery_id
progress(delivery_id,'PICKED_UP',expected=409)
transition(platform_id,'PREPARING');transition(platform_id,'READY')
transition(platform_id,'OUT_FOR_DELIVERY',expected=409)
progress(delivery_id,'IN_TRANSIT',expected=409)
progress(delivery_id,'PICKED_UP')
assert call('/orders/'+platform_id,token=other)['summary']['status']=='OUT_FOR_DELIVERY'
progress(delivery_id,'IN_TRANSIT')
progress(delivery_id,'DELIVERED',expected=400)
done=progress(delivery_id,'DELIVERED',True);assert done['deliveryAddress'] is None and done['summary']['paymentStatus']=='COLLECTED'
assert progress(delivery_id,'DELIVERED',True)['summary']['status']=='DELIVERED'
assert call('/orders/'+platform_id,token=other)['summary']['status']=='COMPLETED'
assert call('/deliveries/'+delivery_id,token=ct2)['deliveryAddress'] is None
assert call('/deliveries/'+delivery_id,token=other)['deliveryAddress']['postalCode']==zone_pin

# Cancellation before pickup releases courier and restores stock; next assignment can use the same courier.
cancel_order,_=buy(mode='PLATFORM_DELIVERY',fee=15,address=zone_address)
cid=cancel_order['summary']['id'];did=cancel_order['summary']['deliveryId']
transition(cid,'ACCEPTED');assign(did,courier2)
next_order,_=buy(mode='PLATFORM_DELIVERY',fee=15,address=zone_address,method='UPI_SANDBOX' if sandbox_enabled else 'CASH')
nid=next_order['summary']['id'];ndid=next_order['summary']['deliveryId']
if sandbox_enabled:
    transition(nid,'ACCEPTED',expected=409)
    pa=payment_create(nid);assert pa['amountMinor']==5025
    assert call('/payments/sandbox/'+pa['id']+'/simulate','POST',{'outcome':'SUCCESS'},other)['payment']['status']=='SUCCESS'
transition(nid,'ACCEPTED');assign(ndid,courier2,expected=409)
transition(cid,'CANCELLED');assert call('/deliveries/'+did,token=other)['summary']['status']=='CANCELLED'
assign(ndid,courier2);call('/deliveries/'+ndid+'/accept','POST',{'accept':True},ct2)
transition(nid,'PREPARING');transition(nid,'READY')
progress(ndid,'PICKED_UP');progress(ndid,'IN_TRANSIT')
done=progress(ndid,'DELIVERED',not sandbox_enabled)
assert done['summary']['status']=='DELIVERED' and done['summary']['paymentStatus']==('SUCCESS' if sandbox_enabled else 'COLLECTED')
assert any(x['id']==ndid for x in call('/admin/deliveries?status=DELIVERED',token=admin))
call('/admin/deliveries',token=other,expected=403)
# v0.5 Local services, completion-linked reviews, notifications and support.
cats=call('/services/categories');assert len(cats)>=6
seed=cats[0]['id']
custom_name='Smoke skill '+nonce
cat=call('/admin/service-categories','POST',{'name':custom_name,'description':'Synthetic category','active':True},admin,201)
cat_id=cat['id']
call('/admin/service-categories','POST',{'name':custom_name.lower(),'active':True},admin,409)
call('/admin/service-categories','POST',{'name':'Unauthorized '+nonce,'active':True},other,403)
call('/admin/service-categories/'+cat_id,'PUT',{'name':custom_name,'description':'Synthetic category','active':False},admin)
assert all(c['id']!=cat_id for c in call('/services/categories'))
assert any(c['id']==cat_id for c in call('/admin/service-categories',token=admin))
provider_account=create_customer('service-provider');pt=provider_account['accessToken']
provider_user=provider_account['user']['id']
profile={'name':'Smoke service '+nonce,'cityId':city,'area':'Fixture service area','phone':'9000000000','description':'Synthetic service provider','categoryIds':[cat_id,seed]}
call('/services/me',expected=401)
call('/services/me',token=pt,expected=404)
call('/services/me','PUT',profile,pt,400)
call('/admin/service-categories/'+cat_id,'PUT',{'name':custom_name,'description':'Synthetic category','active':True},admin)
call('/services/me','PUT',{**profile,'categoryIds':[seed,seed]},pt,400)
call('/services/me','PUT',{**profile,'phone':'123'},pt,400)
provider=call('/services/me','PUT',profile,pt);provid=provider['id']
assert provider['status']=='PENDING' and not provider['available']
call('/services/providers/'+provid,expected=404)
assert not call('/services/providers?q='+nonce)
call('/services/me/availability','PUT',{'available':True},pt,403)
call('/admin/service-providers/'+provid+'/verification','POST',{'decision':'APPROVED'},pt,403)
call('/admin/service-providers/'+provid+'/verification','POST',{'decision':'REJECTED'},admin,400)
call('/admin/service-providers/'+provid+'/verification','POST',{'decision':'REJECTED','note':'Synthetic review'},admin)
call('/services/me','PUT',profile,pt)
call('/admin/service-providers/'+provid+'/verification','POST',{'decision':'APPROVED'},admin)
assert 'SERVICE_PROVIDER' in call('/users/me',token=pt)['roles']
assert call('/services/me/availability','PUT',{'available':True},pt)['available']
pub=call('/services/providers/'+provid)
assert pub['id']==provid and len(pub['categories'])==2 and 'phone' not in pub and 'userId' not in pub and pub['reviewCount']==0
call('/services/me','PUT',profile,pt,409)
assert any(x['id']==provid for x in call('/services/providers?q='+nonce+'&categoryId='+cat_id+'&availableOnly=true'))
assert not call('/services/providers?q='+nonce+'&minRating=4')
call('/services/providers?minRating=6',expected=400)
service_search=call('/search?type=service&q='+nonce);assert not service_search['businesses'] and not service_search['products'] and any(x['id']==provid for x in service_search['services'])
assert any(x['id']==provid for x in call('/search?q='+nonce)['services'])
assert any(x['id']==provid for x in call('/admin/service-providers?status=APPROVED',token=admin))

# Booking eligibility, privacy, exact retries, actor transitions and scheduling.
service_addr=call('/users/me/addresses','POST',{**a,'label':'Service booking','line1':'Synthetic service destination'},other,201)['id']
third_addr=call('/users/me/addresses','POST',a,third,201)['id']
own_provider_addr=call('/users/me/addresses','POST',a,pt,201)['id']
start=datetime.now(timezone.utc)+timedelta(minutes=60)
def booking(address=service_addr,when=start,category=cat_id):
    return {'idempotencyKey':str(uuid.uuid4()),'providerId':provid,'categoryId':category,'addressId':address,'details':'Synthetic repair request','scheduledStart':when.isoformat(),'durationMinutes':60}
call('/service-requests','POST',booking(seller_address['id']),other,400)
call('/service-requests','POST',booking(when=datetime.now(timezone.utc)-timedelta(minutes=2)),other,400)
call('/service-requests','POST',booking(when=datetime.now(timezone.utc)+timedelta(days=91)),other,400)
call('/service-requests','POST',booking(own_provider_addr),pt,409)
call('/services/me/availability','PUT',{'available':False},pt)
call('/service-requests','POST',booking(),other,409)
call('/services/me/availability','PUT',{'available':True},pt)
call('/admin/service-categories/'+cat_id,'PUT',{'name':custom_name,'active':False},admin)
call('/service-requests','POST',booking(),other,409)
call('/admin/service-categories/'+cat_id,'PUT',{'name':custom_name,'active':True},admin)
breq=booking()
with ThreadPoolExecutor(max_workers=2) as pool:
    results=[f.result() for f in [pool.submit(call,'/service-requests','POST',breq,other,201),pool.submit(call,'/service-requests','POST',breq,other,201)]]
req=results[0];sid=req['summary']['id'];assert results[1]['summary']['id']==sid and req['address']['line1']=='Synthetic service destination'
assert call('/service-requests','POST',breq,other,201)['summary']['id']==sid
call('/service-requests','POST',{**breq,'details':'Modified'},other,409)
assert call('/service-requests/'+sid,token=pt)['address'] is None
call('/service-requests/'+sid,token=third,expected=404)
assert any(r['id']==sid for r in call('/service-requests',token=other))
assert any(r['id']==sid for r in call('/services/me/requests',token=pt))
call('/services/me/requests',token=third,expected=404)
def svc_status(id,status,auth=pt,expected=200):
    return call('/service-requests/'+id+'/status','POST',{'status':status},auth,expected)
svc_status(sid,'ACCEPTED',other,409)
svc_status(sid,'ACCEPTED',third,404)
svc_status(sid,'IN_PROGRESS',pt,409)
call('/reviews','POST',{'serviceRequestId':sid,'rating':5,'comment':'Too early'},other,409)
assert svc_status(sid,'ACCEPTED')['address']['line1']=='Synthetic service destination'
assert len(svc_status(sid,'ACCEPTED')['history'])==2
call('/users/me/addresses/'+service_addr,'PUT',{**a,'label':'Updated service address','line1':'Different address'},other)
assert call('/service-requests/'+sid,token=pt)['address']['line1']=='Synthetic service destination'
overlap=call('/service-requests','POST',booking(third_addr),third,201)['summary']['id']
svc_status(overlap,'ACCEPTED',pt,409)
svc_status(overlap,'DECLINED')
svc_status(sid,'IN_PROGRESS')
svc_status(sid,'COMPLETED',pt,409)
svc_status(sid,'CANCELLED',other,409)
svc_status(sid,'AWAITING_CONFIRMATION')
assert svc_status(sid,'COMPLETED',other)['summary']['status']=='COMPLETED'
assert len(svc_status(sid,'COMPLETED',other)['history'])==5
assert call('/service-requests/'+sid,token=pt)['address'] is None
assert call('/service-requests/'+sid,token=other)['address']['line1']=='Synthetic service destination'
assert any(x['id']==sid for x in call('/admin/service-requests?status=COMPLETED',token=admin))
call('/admin/service-requests',token=other,expected=403)

# Simultaneous acceptance of two overlapping requests for one provider: only one succeeds.
later=start+timedelta(hours=3)
ra=call('/service-requests','POST',booking(when=later),other,201)['summary']['id']
rb=call('/service-requests','POST',booking(third_addr,when=later),third,201)['summary']['id']
with ThreadPoolExecutor(max_workers=2) as pool:
    results=[f.result() for f in [pool.submit(svc_status,ra,'ACCEPTED',pt,(200,409)),pool.submit(svc_status,rb,'ACCEPTED',pt,(200,409))]]
assert sorted(status for status,_ in results)==[200,409]
winner=ra if results[0][0]==200 else rb
loser=rb if winner==ra else ra
svc_status(winner,'CANCELLED',other if winner==ra else third)
svc_status(loser,'DECLINED',pt)
# Customer cancels requested booking; provider cannot later accept.
cx=call('/service-requests','POST',booking(when=later),other,201)['summary']['id']
svc_status(cx,'CANCELLED',other);svc_status(cx,'ACCEPTED',pt,409)

# Reviews derive the target and verify completion/ownership, never trust client target IDs.
call('/reviews','POST',{'orderId':oid,'rating':4,'comment':'Cancelled order'},other,409)
call('/reviews','POST',{'orderId':poid,'rating':4},third,404)
call('/reviews','POST',{'orderId':poid,'serviceRequestId':sid,'rating':4},other,400)
call('/reviews','POST',{'serviceRequestId':sid,'rating':6},other,400)
review=call('/reviews','POST',{'serviceRequestId':sid,'rating':5,'comment':'Synthetic service experience'},other,201)
rid=review['id'];assert call('/reviews','POST',{'serviceRequestId':sid,'rating':5,'comment':'Synthetic service experience'},other,201)['id']==rid
call('/reviews','POST',{'serviceRequestId':sid,'rating':4,'comment':'Different rating'},other,409)
assert call('/reviews/mine?serviceRequestId='+sid,token=other)['id']==rid
call('/reviews/mine?serviceRequestId='+sid,token=third,expected=404)
published=call('/services/providers/'+provid+'/reviews')
assert published['averageRating']==5 and published['reviewCount']==1 and 'customerId' not in published['items'][0] and 'serviceRequestId' not in published['items'][0]
assert any(x['id']==provid and x['reviewCount']==1 for x in call('/services/providers?q='+nonce+'&minRating=4.5'))
br=call('/reviews','POST',{'orderId':poid,'rating':4,'comment':'Synthetic order experience'},other,201)
assert call('/businesses/'+bid+'/reviews')['averageRating']==4
call('/reviews/'+rid+'/reports','POST',{'reason':'Cannot report own review'},other,409)
report=call('/reviews/'+rid+'/reports','POST',{'reason':'Synthetic moderation report'},third,201)
assert call('/reviews/'+rid+'/reports','POST',{'reason':'Synthetic moderation report'},third,201)['id']==report['id']
call('/reviews/'+rid+'/reports','POST',{'reason':'Different report'},third,409)
call('/reviews/'+rid+'/reports','POST',{'reason':'Synthetic second report'},token,201)
call('/admin/reviews/reported',token=third,expected=403)
assert any(r['id']==rid and r['openReports']==2 for r in call('/admin/reviews/reported',token=admin))
call('/admin/reviews/'+rid+'/moderate','POST',{'decision':'HIDE','note':'Synthetic moderation'},third,403)
hide=call('/admin/reviews/'+rid+'/moderate','POST',{'decision':'HIDE','note':'Synthetic moderation'},admin)
assert hide['review']['status']=='HIDDEN' and hide['review']['openReports']==0 and len(hide['history'])==1
assert len(call('/admin/reviews/'+rid+'/moderate','POST',{'decision':'HIDE','note':'Synthetic moderation'},admin)['history'])==1
assert call('/services/providers/'+provid+'/reviews')['reviewCount']==0
assert not call('/services/providers?q='+nonce+'&minRating=4.5')
call('/reviews/'+rid+'/reports','POST',{'reason':'Hidden review'},ct1,404)
call('/reviews/'+br['id']+'/reports','POST',{'reason':'Synthetic report'},third,201)
assert call('/admin/reviews/'+br['id']+'/moderate','POST',{'decision':'KEEP','note':'Synthetic policy decision'},admin)['review']['status']=='PUBLISHED'
assert call('/businesses/'+bid+'/reviews')['reviewCount']==1

# Notifications are authenticated, deduplicated, preference-aware and retain prior history.
inbox=call('/notifications?size=100',token=other)
assert 'ORDER_CREATED' in {x['eventType'] for x in inbox['items']} and 'SERVICE_COMPLETED' in {x['eventType'] for x in inbox['items']}
assert 'DELIVERY_DELIVERED' in {x['eventType'] for x in inbox['items']}
if sandbox_enabled:assert 'PAYMENT_SUCCESS' in {x['eventType'] for x in inbox['items']}
assert len([x for x in inbox['items'] if x['entityId']==sid and x['eventType']=='SERVICE_COMPLETED'])==1
nid=inbox['items'][0]['id']
call('/notifications/'+nid+'/read','PUT',token=third,expected=404)
first_read=call('/notifications/'+nid+'/read','PUT',token=other)
assert call('/notifications/'+nid+'/read','PUT',token=other)['readAt']==first_read['readAt']
call('/notifications/read-all','PUT',token=other,expected=204)
assert call('/notifications?unread=true',token=other)['unreadCount']==0
assert call('/notifications/preferences',token=pt)['inAppEnabled']
call('/notifications/preferences','PUT',{'inAppEnabled':False},pt)
silent=call('/service-requests','POST',booking(when=later),other,201)['summary']['id']
assert not any(n['entityId']==silent for n in call('/notifications?size=100',token=pt)['items'])
call('/notifications/preferences','PUT',{'inAppEnabled':True},pt)
svc_status(silent,'DECLINED')
assert len([n for n in call('/notifications?size=100',token=pt)['items'] if n['entityId']==silent])==1

# Private complaint/support queue and auditable replies.
complaint={'idempotencyKey':str(uuid.uuid4()),'serviceRequestId':sid,'subject':'Synthetic support '+nonce,'description':'Synthetic support ticket; no personal information'}
call('/complaints','POST',complaint,third,404)
call('/complaints','POST',{**complaint,'orderId':poid},other,400)
ticket=call('/complaints','POST',complaint,other,201);tid=ticket['summary']['id']
assert call('/complaints','POST',complaint,other,201)['summary']['id']==tid
call('/complaints','POST',{**complaint,'description':'Changed'},other,409)
call('/complaints/'+tid,token=pt,expected=404)
call('/complaints/'+tid,token=third,expected=404)
assert any(t['id']==tid for t in call('/complaints',token=other))
call('/admin/complaints',token=other,expected=403)
assert any(t['id']==tid for t in call('/admin/complaints?status=OPEN',token=admin))
call('/admin/complaints/'+tid+'/status','POST',{'status':'IN_REVIEW','response':'Synthetic review response'},other,403)
call('/admin/complaints/'+tid+'/status','POST',{'status':'IN_REVIEW','response':'Synthetic review response'},admin)
resolved=call('/admin/complaints/'+tid+'/status','POST',{'status':'RESOLVED','response':'Synthetic resolution'},admin)
assert len(resolved['history'])==3
assert len(call('/admin/complaints/'+tid+'/status','POST',{'status':'RESOLVED','response':'Synthetic resolution'},admin)['history'])==3
call('/admin/complaints/'+tid+'/status','POST',{'status':'OPEN','response':'Invalid reopen'},admin,409)
assert call('/complaints/'+tid,token=other)['history'][-1]['response']=='Synthetic resolution'
assert any(n['entityId']==tid and n['eventType']=='COMPLAINT_RESOLVED' for n in call('/notifications?size=100',token=other)['items'])
general=call('/complaints','POST',{'idempotencyKey':str(uuid.uuid4()),'subject':'General fixture','description':'No linked transaction'},third,201)
assert general['summary']['orderId'] is None and general['summary']['serviceRequestId'] is None
stats=call('/admin/community/summary',token=admin);assert stats['approvedProviders']>=1 and stats['completedServices']>=1 and stats['openComplaints']>=1
call('/admin/community/summary',token=other,expected=403)
# Employment v0.6: employer identity, vacancy approval, consent, privacy, job alerts and hiring.
recruiter=create_customer('recruiter'); rt=recruiter['accessToken']
candidate1=create_customer('candidate-one'); jt1=candidate1['accessToken']
candidate2=create_customer('candidate-two'); jt2=candidate2['accessToken']
candidate3=create_customer('candidate-three'); jt3=candidate3['accessToken']
emp={'name':'Synthetic employer '+nonce,'cityId':city,'area':'Fixture area','phone':'9000000001','description':'Synthetic employer profile'}
call('/employer/me',expected=401)
call('/employer/me',token=rt,expected=404)
call('/employer/me','PUT',{**emp,'phone':'123'},rt,400)
employer=call('/employer/me','PUT',emp,rt); eid=employer['id'];assert employer['status']=='PENDING'
assert 'EMPLOYER' not in call('/users/me',token=rt)['roles']
call('/employer/me',token=jt1,expected=404)
category='Fixture category '+nonce
deadline=(datetime.now(timezone(timedelta(hours=5,minutes=30)))+timedelta(days=20)).date().isoformat()
vacancy={'title':'Synthetic vacancy '+nonce,'category':category,'area':'Fixture area','description':'Synthetic job for automated tests','requirements':'Fixture skill','employmentType':'FULL_TIME','vacancies':1,'salaryMin':10000,'salaryMax':15000,'applyBy':deadline}
call('/employer/jobs','POST',vacancy,rt,403)
call('/admin/employers?status=PENDING',token=rt,expected=403)
assert any(x['id']==eid for x in call('/admin/employers?status=PENDING',token=admin))
call('/admin/employers/'+eid+'/verification','POST',{'decision':'REJECTED'},admin,400)
call('/admin/employers/'+eid+'/verification','POST',{'decision':'REJECTED','note':'Synthetic correction required'},admin)
assert call('/employer/me','PUT',emp,rt)['status']=='PENDING'
assert call('/admin/employers/'+eid+'/verification','POST',{'decision':'APPROVED'},admin)['status']=='APPROVED'
assert 'EMPLOYER' in call('/users/me',token=rt)['roles']
call('/employer/me','PUT',{**emp,'name':'Changed verified employer'},rt,409)

def seeker(name,phone,cat,alerts=True):
    return {'name':name,'cityId':city,'phone':phone,'skills':'Fixture skill','education':'Fixture education','experienceYears':2,'summary':'Synthetic professional summary','alertsEnabled':alerts,'alertCategory':cat}
sp1=seeker('Private one','9000000002',category)
sp2=seeker('Private two','9000000003',category)
sp3=seeker('Private three','9000000004','Not matched '+nonce)
call('/job-seeker/me',expected=401)
call('/job-seeker/me',token=jt1,expected=404)
call('/job-seeker/me','PUT',{**sp1,'experienceYears':-1},jt1,400)
call('/job-seeker/me','PUT',sp1,jt1)
assert 'JOB_SEEKER' in call('/users/me',token=jt1)['roles']
call('/job-seeker/me','PUT',sp2,jt2)
call('/job-seeker/me','PUT',sp3,jt3)
call('/notifications/preferences','PUT',{'inAppEnabled':False},jt2)
call('/employer/jobs','POST',{**vacancy,'salaryMax':None},rt,400)
call('/employer/jobs','POST',{**vacancy,'salaryMin':20000},rt,400)
call('/employer/jobs','POST',{**vacancy,'applyBy':'2001-01-01'},rt,400)
call('/employer/jobs','POST',{**vacancy,'vacancies':0},rt,400)
draft=call('/employer/jobs','POST',vacancy,rt,201); jid=draft['job']['id'];assert draft['status']=='DRAFT'
call('/jobs/'+jid,expected=404)
assert not call('/jobs?q='+nonce)
call('/employer/jobs/'+jid,'PUT',vacancy,token,404)
call('/employer/jobs/'+jid+'/applications',token=jt1,expected=404)
call('/jobs/'+jid+'/applications','POST',{'coverNote':'Fixture','consent':True},jt1,409)
call('/employer/jobs/'+jid+'/submit','POST',token=rt)
call('/employer/jobs/'+jid+'/submit','POST',token=rt)
call('/employer/jobs/'+jid,'PUT',vacancy,rt,409)
call('/admin/jobs/'+jid+'/moderation','POST',{'decision':'PUBLISH'},rt,403)
call('/jobs/'+jid,expected=404)
assert any(x['job']['id']==jid for x in call('/admin/jobs?status=PENDING',token=admin))
call('/admin/jobs/'+jid+'/moderation','POST',{'decision':'REJECT'},admin,400)
call('/admin/jobs/'+jid+'/moderation','POST',{'decision':'REJECT','note':'Synthetic correction'},admin)
assert call('/employer/jobs/'+jid,'PUT',vacancy,rt)['status']=='DRAFT'
call('/employer/jobs/'+jid+'/submit','POST',token=rt)
published=call('/admin/jobs/'+jid+'/moderation','POST',{'decision':'PUBLISH'},admin);assert published['status']=='PUBLISHED'
call('/admin/jobs/'+jid+'/moderation','POST',{'decision':'PUBLISH'},admin)
public=call('/jobs/'+jid);assert public['employerName']==emp['name'] and public['remainingVacancies']==1 and 'phone' not in public and 'userId' not in public
assert [j['id'] for j in call('/jobs?q='+nonce+'&employmentType=FULL_TIME')]==[jid]
assert not call('/jobs?q='+nonce+'&employmentType=INTERNSHIP')
assert any(j['id']==jid for j in call('/search?type=job&q='+nonce)['jobs'])
assert any(j['id']==jid for j in call('/search?q='+nonce)['jobs'])
assert len([n for n in call('/notifications?size=100',token=jt1)['items'] if n['entityId']==jid and n['eventType']=='JOB_ALERT'])==1
assert not any(n['entityId']==jid for n in call('/notifications?size=100',token=jt2)['items'])
assert not any(n['entityId']==jid for n in call('/notifications?size=100',token=jt3)['items'])
call('/notifications/preferences','PUT',{'inAppEnabled':True},jt2)
call('/jobs/'+jid+'/applications','POST',{'coverNote':'Fixture','consent':False},jt1,400)
call('/jobs/'+jid+'/applications','POST',{'coverNote':'Fixture'},jt1,400)
call('/jobs/'+jid+'/applications','POST',{'coverNote':'Fixture','consent':True},rt,409)
call('/jobs/'+jid+'/applications','POST',{'coverNote':'Fixture','consent':True},third,409)
application={'coverNote':'Synthetic introduction','consent':True}
with ThreadPoolExecutor(max_workers=2) as pool:
    results=list(pool.map(lambda _:call('/jobs/'+jid+'/applications','POST',application,jt1,201),range(2)))
aid1=results[0]['id'];assert aid1==results[1]['id'] and results[0]['candidate']['phone']==sp1['phone']
call('/jobs/'+jid+'/applications','POST',{**application,'coverNote':'Different'},jt1,409)
aid2=call('/jobs/'+jid+'/applications','POST',application,jt2,201)['id']
aid3=call('/jobs/'+jid+'/applications','POST',application,jt3,201)['id']
call('/job-seeker/me','PUT',{**sp1,'phone':'9000000005'},jt1)
assert call('/job-applications/'+aid1,token=rt)['candidate']['phone']==sp1['phone']
call('/job-applications/'+aid1,token=jt2,expected=404)
call('/job-applications/'+aid1,token=admin,expected=404)
call('/job-applications/'+aid1,expected=401)
assert len(call('/employer/jobs/'+jid+'/applications',token=rt))==3
assert [a['id'] for a in call('/job-applications',token=jt1)]==[aid1]
assert sum(n['entityId']==aid1 and n['eventType']=='JOB_APPLICATION_UPDATE' for n in call('/notifications?size=100',token=rt)['items'])==1
def job_transition(aid,status,t,expected=200):
    return call('/job-applications/'+aid+'/status','POST',{'status':status},t,expected)
job_transition(aid1,'HIRED',rt,409)
job_transition(aid1,'SHORTLISTED',jt1,409)
job_transition(aid1,'SHORTLISTED',jt2,404)
job_transition(aid1,'SHORTLISTED',rt)
assert len(job_transition(aid1,'SHORTLISTED',rt)['history'])==2
job_transition(aid1,'INTERVIEW',rt)
job_transition(aid2,'SHORTLISTED',rt)
with ThreadPoolExecutor(max_workers=2) as pool:
    hires=list(pool.map(lambda aid:job_transition(aid,'HIRED',rt,(200,409)),[aid1,aid2]))
assert sorted(r[0] for r in hires)==[200,409]
winner=aid1 if hires[0][0]==200 else aid2
loser=aid2 if winner==aid1 else aid1
winner_token=jt1 if winner==aid1 else jt2
assert call('/job-applications/'+winner,token=winner_token)['status']=='HIRED'
job_transition(winner,'WITHDRAWN',winner_token,409)
job_transition(loser,'REJECTED',rt)
withdrawn=job_transition(aid3,'WITHDRAWN',jt3);assert withdrawn['candidate']['name']==sp3['name']
redacted=call('/job-applications/'+aid3,token=rt);assert redacted['candidate'] is None and redacted['coverNote'] is None
job_transition(aid3,'SHORTLISTED',rt,409)
call('/jobs/'+jid,expected=404)
assert not call('/jobs?q='+nonce)
assert call('/jobs/'+jid+'/applications','POST',application,jt1,201)['id']==aid1
call('/employer/jobs/'+jid+'/close','POST',token=rt)
call('/employer/jobs/'+jid+'/close','POST',token=rt)
# Removal freezes hiring while leaving the parties' existing application and withdrawal available.
secondjob=call('/employer/jobs','POST',{**vacancy,'title':'Synthetic moderation vacancy '+nonce},rt,201)['job']['id']
call('/employer/jobs/'+secondjob+'/submit','POST',token=rt)
call('/admin/jobs/'+secondjob+'/moderation','POST',{'decision':'PUBLISH'},admin)
secondapp=call('/jobs/'+secondjob+'/applications','POST',application,jt1,201)['id']
call('/admin/jobs/'+secondjob+'/moderation','POST',{'decision':'REMOVE','note':'Synthetic policy decision'},admin)
call('/jobs/'+secondjob,expected=404)
assert call('/job-applications/'+secondapp,token=jt1)['jobStatus']=='REMOVED'
job_transition(secondapp,'SHORTLISTED',rt,409)
assert any(n['entityId']==secondapp and n['eventType']=='JOB_REMOVED' for n in call('/notifications?size=100',token=jt1)['items'])
job_transition(secondapp,'WITHDRAWN',jt1)
assert call('/job-applications/'+secondapp,token=rt)['candidate'] is None
call('/admin/employment/summary',token=rt,expected=403)
jobstats=call('/admin/employment/summary',token=admin);assert jobstats['approvedEmployers']>=1 and jobstats['applications']>=4 and jobstats['hired']>=1

# Business growth v0.7: actual server-priced discounts, analytics, featured listings and plan metadata.
from decimal import Decimal
def dec(v): return Decimal(str(v))
gb=call('/businesses','POST',{'name':'Growth fixture '+nonce,'cityId':city,'category':'Shopping','area':'Synthetic area','address':'Synthetic growth location','description':'Fixture only'},token,201)
gbid=gb['id']
call('/businesses/'+gbid+'/offers','POST',{},token,400)
call('/admin/businesses/'+gbid+'/verification','POST',{'decision':'APPROVED'},admin)
growth_product={**p,'name':'=SUM(1,2) '+nonce,'sku':'GROWTH-'+nonce,'variantGroup':'','variantLabel':'','stockQuantity':30,'price':100.25}
gpid=call('/businesses/'+gbid+'/products','POST',growth_product,token,201)['id']
gbase='/businesses/'+gbid
assert call(gbase+'/analytics',token=token)['metrics']['orders']==0
call(gbase+'/analytics',token=other,expected=403)
call(gbase+'/analytics',expected=401)
call('/admin/growth/analytics',token=token,expected=403)
call(gbase+'/analytics?from=2000-01-01&to=2000-04-01',token=token,expected=400)
call(gbase+'/analytics?from=2000-01-01',token=token,expected=400)
assert any(b['id']==gbid for b in call('/admin/growth/businesses?q='+nonce,token=admin))
call('/admin/growth/businesses',token=token,expected=403)

# Featured records are admin scheduled, scoped to an approved business, and published products only.
now=datetime.now(timezone.utc)
starts=(now-timedelta(minutes=2)).isoformat(); ends=(now+timedelta(days=5)).isoformat()
feature={'businessId':gbid,'startsAt':starts,'endsAt':ends}
call('/admin/featured','POST',feature,token,403)
call('/admin/featured','POST',{**feature,'productId':pid},admin,400)
call('/admin/featured','POST',{**feature,'endsAt':starts},admin,400)
bf=call('/admin/featured','POST',feature,admin); assert bf['productId'] is None
assert call('/admin/featured','POST',feature,admin)['id']==bf['id']
pf=call('/admin/featured','POST',{**feature,'productId':gpid},admin)
def live_features():return call('/featured?cityId='+city+'&size=100')
assert {bf['id'],pf['id']} <= {f['id'] for f in live_features()}
assert next(f for f in live_features() if f['id']==pf['id'])['price']==100.25
call('/products/'+gpid,'DELETE',token=token,expected=204)
assert pf['id'] not in {f['id'] for f in live_features()}
call('/products/'+gpid,'PUT',growth_product,token)
call('/admin/featured/'+pf['id']+'/status','PUT',{'active':False},admin)
assert pf['id'] not in {f['id'] for f in live_features()}
call('/admin/featured/'+pf['id']+'/status','PUT',{'active':True},admin)
assert pf['id'] in {f['id'] for f in live_features()}
call('/admin/featured/'+bf['id']+'/status','PUT',{'active':False},admin)
assert bf['id'] not in {f['id'] for f in live_features()}

# Only administrative plan metadata/assignment; no real billing or gating.
assert {x['code'] for x in call('/subscription-plans')} >= {'FREE','GROWTH','PRO'}
assert call(gbase+'/subscription',token=token)['effectivePlanCode']=='FREE'
call(gbase+'/subscription',token=other,expected=403)
plan_code='TEST_'+nonce.upper()
plan={'name':'Fixture plan','description':'Synthetic plan only','monthlyPrice':123.45,'active':True}
call('/admin/subscription-plans/'+plan_code,'PUT',plan,token,403)
call('/admin/subscription-plans/FREE','PUT',{**plan,'active':False},admin,400)
call('/admin/subscription-plans/'+plan_code,'PUT',plan,admin)
today=datetime.now(timezone(timedelta(hours=5,minutes=30))).date()
assignment={'planCode':plan_code,'startsOn':today.isoformat(),'endsOn':(today+timedelta(days=20)).isoformat()}
call('/admin/businesses/'+gbid+'/subscription','PUT',assignment,token,403)
call('/admin/businesses/'+gbid+'/subscription','PUT',{**assignment,'endsOn':'2000-01-01'},admin,400)
assigned=call('/admin/businesses/'+gbid+'/subscription','PUT',assignment,admin);assert assigned['effectivePlanCode']==plan_code and assigned['assignment']['monthlyPrice']==123.45
call('/admin/subscription-plans/'+plan_code,'PUT',{**plan,'monthlyPrice':999,'active':False},admin)
assert call(gbase+'/subscription',token=token)['assignment']['monthlyPrice']==123.45
assert plan_code not in {x['code'] for x in call('/subscription-plans')}
call('/admin/businesses/'+gbid+'/subscription','PUT',assignment,admin,400)
assert call('/admin/businesses/'+gbid+'/subscription',token=admin)['effectivePlanCode']==plan_code

# Offer terms are immutable; highest eligible single basket discount, with server quote validation.
offer_body={'title':'Synthetic ten percent '+nonce,'description':'Fixture offer','discountType':'PERCENT','discountValue':10,'minimumSubtotal':0,'startsAt':starts,'endsAt':ends}
call(gbase+'/offers','POST',offer_body,other,403)
call(gbase+'/offers','POST',{**offer_body,'discountValue':91},token,400)
call(gbase+'/offers','POST',{**offer_body,'discountType':'FIXED','discountValue':20,'minimumSubtotal':20},token,400)
call(gbase+'/offers','POST',{**offer_body,'endsAt':starts},token,400)
call(gbase+'/offers/mine',token=other,expected=403)
assert call('/offers?businessId='+gbid)==[]
cart=call('/cart/items','POST',{'productId':gpid,'quantity':1},other,201);assert cart['subtotal']==100.25 and cart['discountAmount']==0 and cart['appliedOffer'] is None
plain_quote=checkout_body(cart,'PICKUP',None)
percent=call(gbase+'/offers','POST',offer_body,token,201);percent_id=percent['id']
fixed=call(gbase+'/offers','POST',{**offer_body,'title':'Synthetic fixed '+nonce,'discountType':'FIXED','discountValue':20,'minimumSubtotal':100},token,201);fixed_id=fixed['id']
future=call(gbase+'/offers','POST',{**offer_body,'title':'Future fixture','discountValue':80,'startsAt':(now+timedelta(days=1)).isoformat()},token,201)
threshold=call(gbase+'/offers','POST',{**offer_body,'title':'Threshold fixture','discountValue':80,'minimumSubtotal':200},token,201)
assert {o['id'] for o in call('/offers?businessId='+gbid)}=={percent_id,fixed_id,threshold['id']}
assert len(call(gbase+'/offers/mine',token=token))==4
call('/orders','POST',plain_quote,other,409)
cart=call('/cart',token=other);assert cart['appliedOffer']['id']==fixed_id and cart['discountAmount']==20 and cart['netSubtotal']==80.25
fixed_quote=checkout_body(cart,'PICKUP',None)
call(gbase+'/offers/'+fixed_id+'/status','PUT',{'status':'PAUSED'},other,403)
call(gbase+'/offers/'+fixed_id+'/status','PUT',{'status':'PAUSED'},token)
call('/orders','POST',fixed_quote,other,409)
cart=call('/cart',token=other);assert cart['appliedOffer']['id']==percent_id and cart['discountAmount']==10.03 and cart['netSubtotal']==90.22
call(gbase+'/offers/'+fixed_id+'/status','PUT',{'status':'ACTIVE'},token)
cart=call('/cart',token=other);assert cart['appliedOffer']['id']==fixed_id
body=checkout_body(cart,'PICKUP',None)
first_growth=call('/orders','POST',body,other,201);goid=first_growth['summary']['id'];s=first_growth['summary']
assert s['offerId']==fixed_id and s['offerTitle']==fixed['title'] and s['subtotal']==100.25 and s['discountAmount']==20 and s['total']==80.25
assert first_growth['items'][0]['unitPrice']==100.25
call(gbase+'/offers/'+fixed_id+'/status','PUT',{'status':'PAUSED'},token)
assert call('/orders','POST',body,other,201)['summary']['id']==goid
assert call('/admin/payments/'+goid,token=admin)['payment']['amount']==80.25
def finish_growth(order_id,cash=True):
    for step in ('ACCEPTED','PREPARING','READY'):transition(order_id,step,business=gbid)
    return transition(order_id,'COMPLETED',cash,business=gbid)
finish_growth(goid)
second_growth,_=buy(auth=other,product=gpid);assert second_growth['summary']['discountAmount']==10.03 and second_growth['summary']['total']==90.22
finish_growth(second_growth['summary']['id'])
if sandbox_enabled:
    prepaid,_=buy(auth=other,product=gpid,method='UPI_SANDBOX');prepaid_id=prepaid['summary']['id'];assert prepaid['summary']['total']==90.22
    attempt=payment_create(prepaid_id,other);assert attempt['amountMinor']==9022
    call('/payments/sandbox/'+attempt['id']+'/simulate','POST',{'outcome':'SUCCESS'},other)
    finish_growth(prepaid_id,False)
# Discount never reduces configured delivery fee. Cancelling restores stock but is excluded from completed analytics.
platform,_=buy(auth=other,product=gpid,mode='PLATFORM_DELIVERY',fee=15,address=zone_address);ps=platform['summary'];assert ps['discountAmount']==10.03 and ps['deliveryFee']==15 and ps['total']==105.22
call('/orders/'+ps['id']+'/cancel','POST',token=other)
# Removal is terminal for owner and leaves historical orders unchanged.
call('/admin/offers/'+percent_id+'/remove','POST',{'note':'Fixture removal'},token,403)
call('/admin/offers/'+percent_id+'/remove','POST',{'note':'Fixture removal'},admin)
call(gbase+'/offers/'+percent_id+'/status','PUT',{'status':'ACTIVE'},token,409)
assert percent_id not in {x['id'] for x in call('/offers?businessId='+gbid)}
assert call('/orders/'+goid,token=other)['summary']['discountAmount']==20
# Serialize checkout vs offer pause: either the locked old quote is honored or stale checkout is rejected.
race=call(gbase+'/offers','POST',{**offer_body,'title':'Race fixture','discountValue':15},token,201)
racecart=call('/cart/items','POST',{'productId':gpid,'quantity':1},third,201);assert racecart['discountAmount']==15.04
racebody=checkout_body(racecart,'PICKUP',None)
with ThreadPoolExecutor(max_workers=2) as pool:
    job=pool.submit(call,'/orders','POST',racebody,third,(201,409))
    pause=pool.submit(call,gbase+'/offers/'+race['id']+'/status','PUT',{'status':'PAUSED'},token,200)
    rs,ro=job.result();assert pause.result()['status']=='PAUSED'
if rs==201:
    assert ro['summary']['discountAmount']==15.04
    call('/orders/'+ro['summary']['id']+'/cancel','POST',token=third)
else:
    assert call('/cart',token=third)['discountAmount']==0
    for i in call('/cart',token=third)['items']:call('/cart/items/'+i['id'],'DELETE',token=third,expected=204)
# Analytics reconcile to paid completed order snapshots, not cancelled orders or simulated transactions as cash.
report_q='?from='+(today-timedelta(days=1)).isoformat()+'&to='+datetime.now(timezone(timedelta(hours=5,minutes=30))).date().isoformat()
dashboard=call(gbase+'/analytics'+report_q,token=token);m=dashboard['metrics'];completed=3 if sandbox_enabled else 2
assert m['completedPaid']==completed and m['cancelled']==(2 if rs==201 else 1) and m['orders']==completed+m['cancelled']
assert m['distinctBuyers']==1 and m['repeatBuyers']==1 and m['openOrders']==0
assert dec(m['grossMerchandise'])==Decimal('100.25')*completed
assert dec(m['discounts'])==Decimal('20')+Decimal('10.03')*(completed-1)
assert dec(m['netMerchandise'])==Decimal('80.25')+Decimal('90.22')*(completed-1)
assert dec(m['recordedCash'])==Decimal('170.47') and dec(m['simulatedUpi'])==Decimal('90.22' if sandbox_enabled else '0')
assert sum(d['completedPaid'] for d in dashboard['daily'])==completed
assert dashboard['products'][0]['productId']==gpid and dashboard['products'][0]['units']==completed
assert {c['offerId'] for c in dashboard['campaigns']}=={fixed_id,percent_id}
assert not dashboard['businesses']
admin_report=call('/admin/growth/analytics'+report_q,token=admin);assert admin_report['metrics']['completedPaid']>=completed
assert any(x['businessId']==gbid for x in admin_report['businesses'])
call(gbase+'/reports/daily.csv',token=other,expected=403)
call(gbase+'/reports/businesses.csv',token=token,expected=400)
def csv_report(path,auth):
    req=urllib.request.Request(base+path+report_q,headers={'Authorization':'Bearer '+auth})
    with urllib.request.urlopen(req,timeout=10) as r:
        assert r.status==200 and 'text/csv' in r.headers.get('Content-Type','') and r.headers.get('Cache-Control')=='no-store'
        result=r.read().decode()
    passed('PASS GET '+path+' (200 CSV)');return result
csv_products=csv_report(gbase+'/reports/products.csv',token)
assert "'=SUM(1,2) "+nonce in csv_products and 'gross_before_basket_discount_inr' in csv_products
assert 'net_merchandise_inr' in csv_report(gbase+'/reports/daily.csv',token)
assert fixed_id in csv_report(gbase+'/reports/campaigns.csv',token)
assert gbid in csv_report('/admin/growth/reports/businesses.csv',admin)

# v0.8 platform operations: account control, role isolation, settings, triage, business access, review recovery.
ops='/admin/platform'
admin_user=call('/users/me',token=admin)
aid=admin_user['id']
super_admin='SUPER_ADMIN' in admin_user['roles']
for route in ('/summary','/settings','/users','/businesses','/cases','/audit'):
    call(ops+route,token=other,expected=403)
    call(ops+route,expected=401)
summary=call(ops+'/summary',token=admin)
assert summary['databaseStatus']=='UP' and summary['accounts']>=1 and summary['approvedBusinesses']>=1 and summary['uptimeSeconds']>=0
settings=call(ops+'/settings',token=admin)
assert call('/platform/notice')['publicNotice']==settings['publicNotice']
new_settings=call(ops+'/settings','PUT',{'revision':settings['revision'],'publicNotice':'Synthetic maintenance notice '+nonce,'supportSlaHours':24},admin)
assert new_settings['revision']==settings['revision']+1
assert call('/platform/notice')['publicNotice']==new_settings['publicNotice']
call(ops+'/settings','PUT',{'revision':settings['revision'],'publicNotice':'Old update','supportSlaHours':48},admin,409)
call(ops+'/settings','PUT',{'revision':new_settings['revision'],'publicNotice':'Bad SLA','supportSlaHours':0},admin,400)
call(ops+'/settings','PUT',{'revision':new_settings['revision'],'publicNotice':settings['publicNotice'],'supportSlaHours':settings['supportSlaHours']},admin)
fixture=create_customer('access-control')
fid=fixture['user']['id']; ft=fixture['accessToken']
account_query=ops+'/users?q='+fixture['user']['email']+'&role=CUSTOMER&active=true'
accounts=call(account_query,token=admin)
assert len(accounts)==1 and accounts[0]['id']==fid and 'passwordHash' not in accounts[0] and 'refreshToken' not in accounts[0]
call(ops+'/users?role=UNKNOWN',token=admin,expected=400)
call(ops+'/users/'+fid+'/access','PUT',{'access':'SUSPENDED','reason':'Synthetic policy'},other,403)
call(ops+'/users/'+aid+'/access','PUT',{'access':'SUSPENDED','reason':'Self'},admin,409)
call(ops+'/users/'+owner['user']['id']+'/access','PUT',{'access':'SUSPENDED','reason':'Has business'},admin,409)
suspended=call(ops+'/users/'+fid+'/access','PUT',{'access':'SUSPENDED','reason':'Synthetic policy'},admin)
assert not suspended['active'] and suspended['activeSessions']==0
call('/users/me',token=ft,expected=401)
call('/auth/refresh','POST',{'refreshToken':fixture['refreshToken']},expected=401)
call('/auth/login','POST',{'email':fixture['user']['email'],'password':password},expected=401)
assert call(account_query,token=admin)==[]
assert call(ops+'/users/'+fid+'/access','PUT',{'access':'ACTIVE','reason':'Synthetic restored'},admin)['active']
fresh_fixture=call('/auth/login','POST',{'email':fixture['user']['email'],'password':password})
call('/users/me',token=ft,expected=401)
call(ops+'/users/'+fid+'/revoke-sessions','POST',{'reason':'Synthetic revocation'},admin)
call('/users/me',token=fresh_fixture['accessToken'],expected=401)
call('/auth/refresh','POST',{'refreshToken':fresh_fixture['refreshToken']},expected=401)
assert call(ops+'/sessions/cleanup','POST',token=admin)['removed']>=0
# Race login against explicit suspension: a successful login before suspension must already be revoked at the end.
with ThreadPoolExecutor(max_workers=2) as pool:
    login_future=pool.submit(call,'/auth/login','POST',{'email':fixture['user']['email'],'password':password},None,(200,401))
    suspend_future=pool.submit(call,ops+'/users/'+fid+'/access','PUT',{'access':'SUSPENDED','reason':'Synthetic race'},admin,200)
    status,attempt=login_future.result();assert not suspend_future.result()['active']
if status==200: call('/users/me',token=attempt['accessToken'],expected=401)
call(ops+'/users/'+fid+'/access','PUT',{'access':'ACTIVE','reason':'Synthetic restore'},admin)
call(ops+'/users/'+fid+'/admin-role','PUT',{'action':'GRANT','reason':'Synthetic delegated administration'},other,403)
if super_admin:
    grant_login=call('/auth/login','POST',{'email':fixture['user']['email'],'password':password})
    granted=call(ops+'/users/'+fid+'/admin-role','PUT',{'action':'GRANT','reason':'Synthetic delegated administration'},admin)
    assert 'ADMIN' in granted['roles'] and 'SUPER_ADMIN' not in granted['roles']
    call('/users/me',token=grant_login['accessToken'],expected=401)
    delegated=call('/auth/login','POST',{'email':fixture['user']['email'],'password':password})['accessToken']
    call(ops+'/summary',token=delegated)
    call(ops+'/users/'+owner['user']['id']+'/admin-role','PUT',{'action':'GRANT','reason':'No escalation'},delegated,403)
    call(ops+'/users/'+aid+'/revoke-sessions','POST',{'reason':'Protected super admin'},delegated,403)
    assert call(ops+'/cases/'+general['summary']['id'],'PUT',{'priority':'NORMAL','assignedAdminId':fid,'reason':'Synthetic delegated queue'},admin)['assignedAdminId']==fid
    call(ops+'/users/'+fid+'/admin-role','PUT',{'action':'REVOKE','reason':'Synthetic end delegation'},admin)
    assert not any(x['id']==general['summary']['id'] for x in call(ops+'/cases?assignedAdminId='+fid,token=admin))
    call('/users/me',token=delegated,expected=401)
    assert 'ADMIN' not in call('/auth/login','POST',{'email':fixture['user']['email'],'password':password})['user']['roles']
else:
    call(ops+'/users/'+fid+'/admin-role','PUT',{'action':'GRANT','reason':'Not super administrator'},admin,403)
# Business suspension is serialized with checkout, and cannot strand an open order.
business_rows=call(ops+'/businesses?q='+nonce+'&status=APPROVED',token=admin)
assert any(x['id']==gbid for x in business_rows)
cart=call('/cart/items','POST',{'productId':gpid,'quantity':1},other,201)
order=call('/orders','POST',checkout_body(cart,'PICKUP',None),other,201)['summary']
business_path=ops+'/businesses/'+gbid+'/access'
call(business_path,'PUT',{'status':'SUSPENDED','reason':'Open-order guard'},admin,409)
call('/orders/'+order['id']+'/cancel','POST',token=other)
call(business_path,'PUT',{'status':'SUSPENDED','reason':'Synthetic listing hold'},other,403)
assert call(business_path,'PUT',{'status':'SUSPENDED','reason':'Synthetic listing hold'},admin)['status']=='SUSPENDED'
call('/businesses/'+gbid,expected=404)
assert not any(x['id']==gpid for x in call('/search?q='+nonce)['products'])
call('/cart/items','POST',{'productId':gpid,'quantity':1},other,404)
assert call(business_path,'PUT',{'status':'APPROVED','reason':'Synthetic restoration'},admin)['status']=='APPROVED'
assert call('/businesses/'+gbid)['verified']
# Race between order creation and suspension: neither a stranded order nor a suspended business with a new order is valid.
racecart=call('/cart/items','POST',{'productId':gpid,'quantity':1},other,201)
with ThreadPoolExecutor(max_workers=2) as pool:
    checkout_future=pool.submit(call,'/orders','POST',checkout_body(racecart,'PICKUP',None),other,(201,409))
    suspend_future=pool.submit(call,business_path,'PUT',{'status':'SUSPENDED','reason':'Synthetic checkout race'},admin,(200,409))
    checkout_status,checkout_result=checkout_future.result()
    suspend_status,_=suspend_future.result()
assert (checkout_status,suspend_status) in [(201,409),(409,200)]
if checkout_status==201:
    call('/orders/'+checkout_result['summary']['id']+'/cancel','POST',token=other)
else:
    for i in call('/cart',token=other)['items']:call('/cart/items/'+i['id'],'DELETE',token=other,expected=204)
    call(business_path,'PUT',{'status':'APPROVED','reason':'Synthetic race recovery'},admin)
# Support triage uses priority, admin-only assignment and current SLA, without leaking on the user response.
case_id=general['summary']['id']
case_input={'priority':'URGENT','assignedAdminId':aid,'reason':'Synthetic escalation'}
call(ops+'/cases/'+case_id,'PUT',case_input,third,403)
call(ops+'/cases/'+case_id,'PUT',{**case_input,'assignedAdminId':fid},admin,400)
case=call(ops+'/cases/'+case_id,'PUT',case_input,admin)
assert case['priority']=='URGENT' and case['assignedAdminId']==aid and not case['overdue']
assert any(x['id']==case_id for x in call(ops+'/cases?priority=URGENT&assignedAdminId='+aid,token=admin))
assert all(x['overdue'] for x in call(ops+'/cases?overdue=true',token=admin))
assert 'assignedAdminId' not in call('/complaints/'+case_id,token=third)['summary']
call(ops+'/cases/'+tid,'PUT',case_input,admin,409)
call(ops+'/cases/'+case_id,'PUT',{'priority':'HIGH','assignedAdminId':None,'reason':'Synthetic unassign'},admin)
# Proactive hide and audited restore, existing review history remains available.
assert any(x['id']==rid for x in call('/admin/reviews?status=HIDDEN',token=admin))
call('/admin/reviews/'+rid+'/moderate','POST',{'decision':'RESTORE','note':'Synthetic successful review appeal'},other,403)
restored=call('/admin/reviews/'+rid+'/moderate','POST',{'decision':'RESTORE','note':'Synthetic successful review appeal'},admin)
assert restored['review']['status']=='PUBLISHED' and len(restored['history'])==2
assert call('/services/providers/'+provid+'/reviews')['reviewCount']==1
assert call('/admin/reviews/'+rid+'/moderate','POST',{'decision':'HIDE','note':'Synthetic proactive moderation'},admin)['review']['status']=='HIDDEN'
assert call('/services/providers/'+provid+'/reviews')['reviewCount']==0
assert any(x['action']=='BUSINESS_ACCESS' for x in call(ops+'/audit?entityId='+gbid,token=admin))
audits=call(ops+'/audit?action=ACCOUNT_ACCESS&entityId='+fid,token=admin)
assert len(audits)>=4 and all(x['actorId']==aid and x['entityId']==fid for x in audits)
assert any(x['action']=='COMPLAINT_TRIAGE' for x in call(ops+'/audit?entityId='+case_id+'&actorId='+aid,token=admin))
assert call(ops+'/summary',token=admin)['databaseStatus']=='UP'

new=call('/auth/refresh','POST',{'refreshToken':owner['refreshToken']});call('/users/me',token=token,expected=401)
call('/auth/refresh','POST',{'refreshToken':owner['refreshToken']},expected=401)
call('/auth/logout','POST',token=new['accessToken'],expected=204);call('/users/me',token=new['accessToken'],expected=401)
print('Smoke checks complete.')
