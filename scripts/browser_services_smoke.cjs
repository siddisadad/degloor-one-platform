/* Run only against a disposable local stack. All accounts, addresses and service records are synthetic. */
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');
(async()=>{
  const root=process.env.WEB_BASE||'http://localhost:5173',nonce=randomUUID().slice(0,8),pw='BrowserFixture!'+nonce;
  const providerEmail='v05-provider-'+nonce+'@example.invalid',buyerEmail='v05-buyer-'+nonce+'@example.invalid',reporterEmail='v05-reporter-'+nonce+'@example.invalid';
  const providerName='Browser service '+nonce,subject='Browser support '+nonce,comment='Synthetic completed service '+nonce;
  const context=await request.newContext({baseURL:root});
  async function api(path,method='GET',data,token,status=200){const r=await context.fetch('/api/v1'+path,{method,data,headers:token?{Authorization:'Bearer '+token}:{}});assert.equal(r.status(),status,method+' '+path+' '+await r.text());return r.json()}
  async function register(email,name){await api('/auth/register','POST',{email,displayName:name,password:pw},null,201);return api('/auth/login','POST',{email,password:pw})}
  await register(providerEmail,'Browser worker '+nonce);
  const buyer=await register(buyerEmail,'Browser customer '+nonce);
  await register(reporterEmail,'Browser reporter '+nonce);
  const city=(await api('/cities'))[0].id,category=(await api('/services/categories'))[0];
  await api('/users/me/addresses','POST',{cityId:city,label:'Browser home',recipientName:'Synthetic customer',phone:'9000000000',line1:'Synthetic service destination',line2:'',area:'Fixture area',postalCode:'431717',isDefault:true},buyer.accessToken,201);
  const chrome=process.env.CHROME_EXECUTABLE;
  const browser=await chromium.launch({headless:true,...(chrome?{executablePath:chrome}:{}),...(process.env.CHROME_ARGS_JSON?{args:JSON.parse(process.env.CHROME_ARGS_JSON)}:{})});
  const errors=[];
  try{
    const page=await browser.newPage({viewport:{width:1440,height:900}});page.on('pageerror',e=>errors.push(e.message));
    async function signIn(email,password=pw){await page.goto(root);await page.getByRole('button',{name:'Sign in',exact:true}).click();await page.getByLabel('Email',{exact:true}).fill(email);await page.getByLabel('Password',{exact:true}).fill(password);await page.getByRole('button',{name:'Sign in',exact:true}).last().click();await page.getByRole('button',{name:'Sign out',exact:true}).waitFor()}
    const signOut=()=>page.getByRole('button',{name:'Sign out',exact:true}).click();
    const services=()=>page.getByRole('button',{name:'Services',exact:true}).first().click();
    async function adminCommunity(){await signIn(process.env.APP_ADMIN_EMAIL,process.env.APP_ADMIN_PASSWORD);await page.getByRole('button',{name:'Operations',exact:true}).click();await page.getByRole('button',{name:'Services & support',exact:true}).click()}
    async function findProvider(){await services();await page.getByLabel('Search providers').fill(nonce);await page.getByRole('button',{name:'Search services',exact:true}).click();await page.locator('.service-card').filter({has:page.getByRole('heading',{name:providerName,exact:true})}).getByRole('button',{name:'View provider'}).click();await page.getByRole('heading',{name:providerName,exact:true}).waitFor()}
    await signIn(providerEmail);await services();await page.getByRole('button',{name:'Provider workspace'}).click();
    await page.getByRole('heading',{name:'Register as a service provider'}).waitFor();
    await page.getByLabel('Provider name').fill(providerName);await page.getByLabel('City',{exact:true}).selectOption(city);
    await page.getByLabel('Service area').fill('Fixture area');await page.getByLabel('Contact mobile (private)').fill('9000000000');
    await page.getByLabel('Public description').fill('Synthetic verified service profile');await page.getByLabel(category.name,{exact:true}).check();
    await page.getByRole('button',{name:'Submit service profile'}).click();await page.getByText('Profile submitted for verification.').waitFor();await signOut();

    await adminCommunity();await page.getByRole('button',{name:'Service providers',exact:true}).click();
    const row=page.locator('.review-row').filter({hasText:providerName});await row.getByRole('button',{name:'Save verification'}).click();
    await page.getByText('Service provider verification saved.').waitFor();await signOut();

    await signIn(providerEmail);await services();await page.getByRole('button',{name:'Provider workspace'}).click();
    await page.getByRole('button',{name:'Offline — go available'}).click();await page.getByRole('button',{name:'Available — go offline'}).waitFor();await signOut();

    await signIn(buyerEmail);await findProvider();
    await page.getByLabel('Service category',{exact:true}).selectOption(category.id);await page.getByLabel('Service address',{exact:true}).selectOption({label:'Browser home · Synthetic service destination, Fixture area'});
    await page.getByLabel('Service details').fill('Synthetic appointment request');await page.getByRole('button',{name:'Request service',exact:true}).click();
    const detail=page.locator('.service-detail');await detail.locator('.status').filter({hasText:'Requested'}).waitFor();
    const req=(await detail.getByRole('heading',{name:/Request /}).textContent()).split(' ')[1];
    await signOut();

    await signIn(providerEmail);await services();await page.getByRole('button',{name:'Provider workspace'}).click();
    await page.locator('.order-summary').filter({hasText:req}).click();await detail.getByRole('button',{name:'Accept request'}).waitFor();
    assert.equal(await detail.getByText('Synthetic service destination',{exact:false}).count(),0);
    await detail.getByRole('button',{name:'Accept request'}).click();await detail.getByText('Synthetic service destination',{exact:false}).waitFor();
    await detail.getByRole('button',{name:'Start service'}).click();await detail.getByRole('button',{name:'Mark work finished'}).click();
    await detail.locator('.status').filter({hasText:'Awaiting confirmation'}).waitFor();await signOut();

    await signIn(buyerEmail);await services();await page.getByRole('button',{name:'My bookings'}).click();await page.locator('.order-summary').filter({hasText:req}).click();
    await detail.getByRole('button',{name:'Confirm completion'}).click();
    await detail.locator('.status').filter({hasText:'Completed'}).waitFor();await detail.getByLabel('Review comment').fill(comment);
    await detail.getByRole('button',{name:'Submit review'}).click();await detail.getByText('Review submitted.').waitFor();
    await detail.getByRole('button',{name:'Get support for this request'}).click();await page.getByLabel('Subject',{exact:true}).fill(subject);
    await page.getByLabel('Describe the issue').fill('Synthetic support request');await page.getByRole('button',{name:'Submit complaint'}).click();
    await page.getByText('Support ticket created.').waitFor();
    await page.getByRole('button',{name:/^Inbox/}).click();await page.getByRole('heading',{name:'Notifications'}).waitFor();
    await page.getByText('Service request status: completed.',{exact:true}).waitFor();
    await page.getByRole('button',{name:'Mark all read'}).click();await page.getByText('0 unread',{exact:true}).waitFor();await signOut();

    await signIn(reporterEmail);await findProvider();
    const review=page.locator('.public-reviews .review-row').filter({hasText:comment});await review.getByRole('button',{name:'Report review'}).click();await review.getByLabel('Reason').fill('Synthetic test moderation reason');await review.getByRole('button',{name:'Submit report'}).click();await page.getByText('Review reported for moderation.').waitFor();await signOut();

    await adminCommunity();await page.getByRole('button',{name:'Reported reviews',exact:true}).click();await page.locator('.order-summary').filter({hasText:providerName}).click();
    await page.getByLabel('Moderation decision').selectOption('HIDE');await page.getByLabel('Moderation note').fill('Synthetic moderation decision');
    await page.getByRole('button',{name:'Record moderation'}).click();await page.getByText('Review moderation recorded.').waitFor();
    await page.getByRole('button',{name:'Complaints',exact:true}).click();await page.locator('.order-summary').filter({hasText:subject}).click();
    await page.getByLabel('New ticket status').selectOption('IN_REVIEW');await page.getByLabel('Response to reporter').fill('Synthetic investigation');
    await page.getByRole('button',{name:'Save ticket update'}).click();await page.locator('.complaint-detail .status').filter({hasText:'In review'}).waitFor();
    await page.getByLabel('New ticket status').selectOption('RESOLVED');await page.getByLabel('Response to reporter').fill('Synthetic resolution');
    await page.getByRole('button',{name:'Save ticket update'}).click();await page.locator('.complaint-detail .status').filter({hasText:'Resolved'}).waitFor();await signOut();

    await signIn(buyerEmail);await page.getByRole('button',{name:'Support',exact:true}).click();await page.locator('.order-summary').filter({hasText:subject}).click();
    await page.locator('.complaint-detail').getByText('Synthetic resolution',{exact:true}).waitFor();await findProvider();
    await page.locator('.public-reviews').getByText('No published reviews yet.',{exact:false}).waitFor();assert.equal(await page.locator('.public-reviews').getByText(comment,{exact:true}).count(),0);
    assert.deepEqual(errors,[]);
    console.log('PASS browser v0.5: provider application/admin approval/availability, discovery, scheduled customer request, provider progress and customer confirmation, verified review/report/moderation, private linked complaint/admin resolution, and inbox read-all; no page errors');
  }finally{await browser.close();await context.dispose()}
})().catch(e=>{console.error(e);process.exitCode=1});
