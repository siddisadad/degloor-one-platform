/* Disposable local stack only; local UPI simulation, no real money. */
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');
(async()=>{
  const root=process.env.WEB_BASE||'http://localhost:5173';
  const nonce=randomUUID().slice(0,8),pw='BrowserFixture!'+nonce,pin='431720';
  const ownerEmail='v04-owner-'+nonce+'@example.invalid',buyerEmail='v04-buyer-'+nonce+'@example.invalid',courierEmail='v04-courier-'+nonce+'@example.invalid';
  const context=await request.newContext({baseURL:root});
  async function api(path,method='GET',data,token,status=200){
    const r=await context.fetch('/api/v1'+path,{method,data,headers:token?{Authorization:'Bearer '+token}:{}});
    assert.equal(r.status(),status,method+' '+path+' '+await r.text());return r.json();
  }
  async function register(email,name){await api('/auth/register','POST',{email,displayName:name,password:pw},null,201);return api('/auth/login','POST',{email,password:pw})}
  const owner=await register(ownerEmail,'Browser seller '+nonce),buyer=await register(buyerEmail,'Browser buyer '+nonce),courier=await register(courierEmail,'Browser courier '+nonce);
  const admin=(await api('/auth/login','POST',{email:process.env.APP_ADMIN_EMAIL,password:process.env.APP_ADMIN_PASSWORD})).accessToken;
  const city=(await api('/cities'))[0].id;
  const business=await api('/businesses','POST',{name:'Browser shop '+nonce,cityId:city,category:'Groceries',area:'Fixture area',address:'Synthetic pickup',description:'Test fixture'},owner.accessToken,201);
  await api('/admin/businesses/'+business.id+'/verification','POST',{decision:'APPROVED'},admin);
  const name='Browser delivery product '+nonce;
  await api('/businesses/'+business.id+'/products','POST',{name,category:'Groceries',description:'Synthetic product',price:40,published:true,inStock:true,stockQuantity:5},owner.accessToken,201);
  await api('/users/me/addresses','POST',{cityId:city,label:'Browser home',recipientName:'Fixture buyer',phone:'9000000000',line1:'Synthetic delivery',line2:'',area:'Fixture area',postalCode:pin,isDefault:true},buyer.accessToken,201);
  const chrome=process.env.CHROME_EXECUTABLE;
  const browser=await chromium.launch({headless:true,...(chrome?{executablePath:chrome}:{}),...(process.env.CHROME_ARGS_JSON?{args:JSON.parse(process.env.CHROME_ARGS_JSON)}:{})});
  const errors=[];
  try{
    const page=await browser.newPage({viewport:{width:1440,height:900}});page.on('pageerror',e=>errors.push(e.message));
    async function signIn(email,password=pw){
      await page.goto(root);await page.getByRole('button',{name:'Sign in',exact:true}).click();
      await page.getByLabel('Email',{exact:true}).fill(email);await page.getByLabel('Password',{exact:true}).fill(password);
      await page.getByRole('button',{name:'Sign in',exact:true}).last().click();await page.getByRole('button',{name:'Sign out',exact:true}).waitFor();
    }
    const signOut=()=>page.getByRole('button',{name:'Sign out',exact:true}).click();
    await signIn(courierEmail);await page.getByRole('button',{name:'Deliver',exact:true}).click();
    await page.getByRole('heading',{name:'Register as a delivery partner'}).waitFor();
    await page.getByLabel('City',{exact:true}).selectOption(city);
    await page.getByLabel('Contact mobile').fill('9000000000');await page.getByLabel('Vehicle type').fill('Bicycle fixture');
    await page.getByRole('button',{name:'Submit for verification'}).click();await page.getByText('Profile submitted for review.').waitFor();await signOut();

    await signIn(process.env.APP_ADMIN_EMAIL,process.env.APP_ADMIN_PASSWORD);
    await page.getByRole('button',{name:'Operations',exact:true}).click();await page.getByRole('button',{name:'Delivery zones'}).click();
    await page.getByLabel('City',{exact:true}).selectOption(city);await page.getByLabel('PIN code').fill(pin);
    await page.getByLabel('Zone name').fill('Browser zone '+nonce);await page.getByLabel('Flat delivery fee (₹)').fill('12');
    await page.getByRole('button',{name:'Save zone'}).click();await page.getByText('Delivery zone saved.').waitFor();
    await page.getByRole('button',{name:'Partner verification'}).click();
    const row=page.locator('.review-row').filter({hasText:'Browser courier '+nonce});
    await row.getByRole('button',{name:'Save partner decision'}).click();await page.getByText('Verification recorded.').waitFor();await signOut();

    await signIn(courierEmail);await page.getByRole('button',{name:'Deliver',exact:true}).click();await page.getByRole('button',{name:'Offline — go available'}).click();await page.getByRole('button',{name:'Available — go offline'}).waitFor();await signOut();

    await signIn(buyerEmail);await page.getByLabel('Search local listings').fill(nonce);await page.getByRole('button',{name:'Search',exact:true}).click();
    const card=page.locator('.marketplace-product').filter({has:page.getByRole('heading',{name,exact:true})});
    await card.getByRole('button',{name:'Add to cart'}).click();await card.getByText('Added to your cart.').waitFor();
    await page.getByRole('button',{name:'Cart',exact:true}).click();await page.getByLabel('Fulfillment').selectOption('PLATFORM_DELIVERY');
    await page.getByText('Browser zone '+nonce,{exact:false}).waitFor();await page.getByLabel('Payment method').selectOption('UPI_SANDBOX');
    await page.locator('.checkout .total').getByText('₹52.00',{exact:true}).waitFor();
    await page.getByRole('button',{name:'Place sandbox order'}).click();
    const detail=page.locator('.order-detail');await detail.getByText('Upi sandbox · Pending',{exact:true}).waitFor();
    const order=(await detail.getByRole('heading',{name:/Order /}).textContent()).split(' ')[1].toLowerCase();
    await detail.getByRole('button',{name:'Start sandbox payment'}).click();await detail.getByRole('button',{name:'Simulate failure'}).click();
    await detail.getByText('Upi sandbox · Failed',{exact:true}).waitFor();await detail.getByRole('button',{name:'Retry sandbox payment'}).click();
    await detail.getByRole('button',{name:'Simulate success'}).click();await detail.getByText('Upi sandbox · Success',{exact:true}).waitFor();await signOut();

    await signIn(ownerEmail);await page.getByRole('button',{name:'For businesses'}).click();await page.locator('.owner-orders .order-summary').filter({hasText:order}).click();
    for(const status of ['Accepted','Preparing','Ready']){await detail.getByRole('button',{name:status,exact:true}).click();await detail.locator('.status').filter({hasText:status}).first().waitFor()}
    assert.equal(await detail.getByRole('button',{name:'Complete order'}).count(),0);await signOut();

    await signIn(process.env.APP_ADMIN_EMAIL,process.env.APP_ADMIN_PASSWORD);await page.getByRole('button',{name:'Operations',exact:true}).click();
    await page.getByRole('button',{name:'Dispatch queue'}).click();const dispatch=page.locator('.review-row').filter({hasText:order.toUpperCase()});
    await dispatch.getByLabel('Available partner').selectOption(courier.user.id);
    await dispatch.getByRole('button',{name:'Assign delivery'}).click();await page.getByText('Delivery assigned.').waitFor();await signOut();

    await signIn(courierEmail);await page.getByRole('button',{name:'Deliver',exact:true}).click();
    await page.locator('.order-summary').filter({hasText:order.toUpperCase()}).click();
    assert.equal(await page.getByText('Synthetic delivery',{exact:false}).count(),0);
    await page.getByRole('button',{name:'Accept assignment'}).click();await page.getByText('Synthetic delivery',{exact:false}).waitFor();
    await page.getByRole('button',{name:'Confirm pickup'}).click();await page.getByRole('button',{name:'Mark in transit'}).click();await page.getByRole('button',{name:'Confirm delivery'}).click();
    await page.locator('section.panel .status').filter({hasText:'Delivered'}).first().waitFor();await signOut();

    await signIn(buyerEmail);await page.getByRole('button',{name:'Orders',exact:true}).click();
    await page.locator('.order-summary').filter({hasText:order}).click();await detail.locator('.status').filter({hasText:'Completed'}).waitFor();
    await detail.locator('.tracking .status').filter({hasText:'Delivered'}).waitFor();await detail.getByText('Upi sandbox · Success',{exact:true}).waitFor();
    assert.deepEqual(errors,[]);
    console.log('PASS browser v0.4: courier registration/verification/availability, admin zone fee, customer platform checkout, sandbox fail/retry/success, seller readiness, admin dispatch, courier pickup/transit/delivery, customer tracking; no page errors');
  }finally{await browser.close();await context.dispose()}
})().catch(e=>{console.error(e);process.exitCode=1});
