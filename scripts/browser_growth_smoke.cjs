/* Disposable local stack only. All businesses, customers, offers, plans and sales are synthetic. */
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');
(async()=>{
  const root=process.env.WEB_BASE||'http://localhost:5173',nonce=randomUUID().slice(0,8),password='BrowserFixture!'+nonce;
  const ownerEmail='v07-owner-'+nonce+'@example.invalid',buyerEmail='v07-buyer-'+nonce+'@example.invalid',businessName='Browser growth '+nonce,productName='Browser product '+nonce,offerTitle='Browser offer '+nonce;
  const context=await request.newContext({baseURL:root});
  async function api(path,method='GET',data,token,status=200){const r=await context.fetch('/api/v1'+path,{method,data,headers:token?{Authorization:'Bearer '+token}:{}});assert.equal(r.status(),status,method+' '+path+' '+await r.text());return r.json()}
  async function register(email,name){await api('/auth/register','POST',{email,displayName:name,password},null,201);return (await api('/auth/login','POST',{email,password})).accessToken}
  const owner=await register(ownerEmail,'Synthetic growth owner'),buyer=await register(buyerEmail,'Synthetic growth buyer');
  const admin=(await api('/auth/login','POST',{email:process.env.APP_ADMIN_EMAIL,password:process.env.APP_ADMIN_PASSWORD})).accessToken;
  const city=(await api('/cities'))[0].id;
  const b=await api('/businesses','POST',{name:businessName,cityId:city,category:'Shopping',area:'Fixture area',address:'Synthetic public location',description:'Synthetic business'},owner,201);
  await api('/admin/businesses/'+b.id+'/verification','POST',{decision:'APPROVED'},admin);
  const p=await api('/businesses/'+b.id+'/products','POST',{name:productName,category:'Shopping',description:'Synthetic product',price:100,published:true,inStock:true,stockQuantity:5},owner,201);
  const browser=await chromium.launch({headless:true,...(process.env.CHROME_EXECUTABLE?{executablePath:process.env.CHROME_EXECUTABLE}:{}),...(process.env.CHROME_ARGS_JSON?{args:JSON.parse(process.env.CHROME_ARGS_JSON)}:{})});
  const errors=[];
  try{
    const page=await browser.newPage({viewport:{width:1440,height:900},acceptDownloads:true});
    page.setDefaultTimeout(15000);page.on('pageerror',e=>errors.push(e.message));page.on('dialog',d=>d.accept());
    async function signIn(email,pw=password){await page.goto(root);await page.getByRole('button',{name:'Sign in',exact:true}).click();await page.getByLabel('Email',{exact:true}).fill(email);await page.getByLabel('Password',{exact:true}).fill(pw);await page.getByRole('button',{name:'Sign in',exact:true}).last().click();await page.getByRole('button',{name:'Sign out',exact:true}).waitFor()}
    const signOut=()=>page.getByRole('button',{name:'Sign out',exact:true}).click();
    async function ownerWorkspace(){await signIn(ownerEmail);await page.getByRole('button',{name:'For businesses'}).click()}
    async function growth(){await page.getByRole('button',{name:'Business growth dashboard'}).click()}
    async function adminGrowth(){await signIn(process.env.APP_ADMIN_EMAIL,process.env.APP_ADMIN_PASSWORD);await page.getByRole('button',{name:'Operations',exact:true}).click();await page.getByRole('button',{name:'Business growth',exact:true}).click()}
    async function chooseBusiness(){await page.getByLabel('Search businesses',{exact:true}).fill(nonce);await page.getByRole('button',{name:'Search businesses',exact:true}).click();await page.locator('.growth-picker').getByRole('button',{name:businessName+' · Degloor',exact:true}).click()}
    await ownerWorkspace();await growth();await page.getByRole('button',{name:'Promotional offers'}).click();
    await page.getByLabel('Offer title').fill(offerTitle);await page.getByLabel('Offer description').fill('Synthetic browser offer');
    await page.getByLabel('Discount value').fill('20');await page.getByLabel('Minimum merchandise subtotal (INR)').fill('50');
    await page.getByRole('button',{name:'Create offer',exact:true}).click();await page.getByText('Offer created.',{exact:true}).waitFor();await signOut();

    await adminGrowth();await page.getByRole('button',{name:'Featured listings',exact:true}).click();await chooseBusiness();
    await page.getByLabel('Featured target').selectOption(p.id);await page.getByRole('button',{name:'Save featured placement'}).click();await page.getByText('Featured placement saved.').waitFor();
    await page.getByRole('button',{name:'Subscription plans',exact:true}).click();await chooseBusiness();
    await page.getByLabel('Assign plan').selectOption('GROWTH');await page.getByRole('button',{name:'Assign plan',exact:true}).click();await page.getByText('Manual plan assignment saved.').waitFor();await signOut();

    await signIn(buyerEmail);await page.getByRole('navigation').getByRole('button',{name:'Offers',exact:true}).click();
    const offer=page.locator('.offer-card').filter({has:page.getByRole('heading',{name:offerTitle,exact:true})});await offer.getByText('20% off',{exact:true}).waitFor();
    const feature=page.locator('.featured-card').filter({has:page.getByRole('heading',{name:productName,exact:true})});
    await feature.getByRole('button',{name:'Add featured product'}).click();await feature.getByText('Added to your cart.').waitFor();
    await page.getByRole('button',{name:'Cart',exact:true}).click();await page.getByLabel('Fulfillment').selectOption('PICKUP');
    await page.locator('.checkout .discount-line').filter({hasText:offerTitle}).waitFor();
    assert.match(await page.locator('.checkout .total').innerText(),/80\.00/);
    await page.getByRole('button',{name:'Place cash order'}).click();
    const detail=page.locator('.order-detail');await detail.getByText('Cash on pickup · Pending',{exact:true}).waitFor();
    assert.match(await detail.locator('.total').innerText(),/80\.00/);
    const orderId=(await detail.getByRole('heading',{name:/Order /}).textContent()).split(' ')[1].toLowerCase();await signOut();

    await ownerWorkspace();await page.locator('.owner-orders .order-summary').filter({hasText:orderId}).click();
    const seller=page.locator('.order-detail');
    for(const status of ['Accepted','Preparing','Ready']){await seller.getByRole('button',{name:status,exact:true}).click();await seller.locator('.status').filter({hasText:status}).waitFor()}
    await seller.getByLabel('Confirm the full cash amount was collected').check();await seller.getByRole('button',{name:'Complete order'}).click();await seller.getByText('Cash on pickup · Collected',{exact:true}).waitFor();
    await growth();const cash=page.locator('.growth-metrics .panel').filter({hasText:'Recorded cash incl. fees'});await cash.getByText('₹80.00',{exact:true}).waitFor();
    await page.locator('.growth-metrics .panel').filter({hasText:'Basket discounts'}).getByText('₹20.00',{exact:true}).waitFor();
    await page.locator('.report-table').getByText(productName,{exact:true}).waitFor();await page.locator('.report-table').getByText(offerTitle,{exact:true}).waitFor();
    const downloadPromise=page.waitForEvent('download');await page.getByRole('button',{name:'Export daily CSV'}).click();const download=await downloadPromise;assert.equal(download.suggestedFilename(),'degloor-daily.csv');
    const stream=await download.createReadStream();let csv='';for await(const chunk of stream)csv+=chunk.toString();assert.match(csv,/net_merchandise_inr/);assert.match(csv,/80\.00/);
    await page.getByRole('button',{name:'Subscription',exact:true}).click();await page.getByText('Current plan:',{exact:false}).waitFor();await page.getByText('Growth',{exact:true}).first().waitFor();await signOut();

    await adminGrowth();await page.getByRole('button',{name:'Offer moderation',exact:true}).click();const row=page.locator('.review-row').filter({hasText:offerTitle});await row.getByLabel('Removal reason').fill('Synthetic moderation reason');await row.getByRole('button',{name:'Remove offer'}).click();await page.getByText('Offer removed. Existing orders remain unchanged.').waitFor();
    await signOut();await page.getByRole('navigation').getByRole('button',{name:'Offers',exact:true}).click();
    await page.getByRole('heading',{name:'Local offers',exact:true}).waitFor();assert.equal(await page.locator('.offer-card').filter({hasText:offerTitle}).count(),0);
    assert.deepEqual(errors,[]);
    console.log('PASS browser v0.7: owner offer creation, admin featured product and plan assignment, public discovery, discounted cash checkout, owner completion, reconciled report and CSV download, subscription display and offer removal; no page errors');
  }finally{await browser.close();await context.dispose()}
})().catch(e=>{console.error(e);process.exitCode=1});
