/* Disposable local stack only; synthetic accounts, business and complaint. */
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');
(async()=>{
  const root=process.env.WEB_BASE||'http://localhost:5173',nonce=randomUUID().slice(0,8),password='BrowserFixture!'+nonce;
  const email='v08-customer-'+nonce+'@example.invalid',ownerEmail='v08-owner-'+nonce+'@example.invalid',name='Browser account '+nonce,businessName='Browser admin business '+nonce,subject='Browser case '+nonce,notice='Synthetic service notice '+nonce;
  const context=await request.newContext({baseURL:root});
  async function api(path,method='GET',data,token,status=200){const r=await context.fetch('/api/v1'+path,{method,data,headers:token?{Authorization:'Bearer '+token}:{}});assert.equal(r.status(),status,method+' '+path+' '+await r.text());return r.json()}
  async function register(email,displayName){await api('/auth/register','POST',{email,displayName,password},null,201);return api('/auth/login','POST',{email,password})}
  const customer=await register(email,name),owner=await register(ownerEmail,'Synthetic owner');
  const admin=await api('/auth/login','POST',{email:process.env.APP_ADMIN_EMAIL,password:process.env.APP_ADMIN_PASSWORD});
  const at=admin.accessToken,city=(await api('/cities'))[0].id;
  const business=await api('/businesses','POST',{name:businessName,category:'Shopping',cityId:city,area:'Fixture area',address:'Synthetic public address'},owner.accessToken,201);
  await api('/admin/businesses/'+business.id+'/verification','POST',{decision:'APPROVED'},at);
  const ticket=await api('/complaints','POST',{idempotencyKey:randomUUID(),subject,description:'Synthetic browser support complaint'},customer.accessToken,201);
  const saved=await api('/admin/platform/settings','GET',undefined,at);
  const browser=await chromium.launch({headless:true,...(process.env.CHROME_EXECUTABLE?{executablePath:process.env.CHROME_EXECUTABLE}:{}),...(process.env.CHROME_ARGS_JSON?{args:JSON.parse(process.env.CHROME_ARGS_JSON)}:{})});
  const errors=[];
  try{
    const page=await browser.newPage({viewport:{width:1440,height:900}});page.setDefaultTimeout(15000);
    page.on('pageerror',e=>errors.push(e.message));
    await page.goto(root);await page.getByRole('button',{name:'Sign in',exact:true}).click();
    await page.getByLabel('Email',{exact:true}).fill(process.env.APP_ADMIN_EMAIL);await page.getByLabel('Password',{exact:true}).fill(process.env.APP_ADMIN_PASSWORD);
    await page.getByRole('button',{name:'Sign in',exact:true}).last().click();await page.getByRole('button',{name:'Sign out',exact:true}).waitFor();
    await page.getByRole('button',{name:'Operations',exact:true}).click();await page.getByRole('heading',{name:'Operational overview'}).waitFor();await page.getByRole('heading',{name:'Service health'}).waitFor();
    await page.getByRole('button',{name:'Accounts & roles'}).click();await page.getByLabel('Search accounts').fill(email);await page.getByRole('button',{name:'Search accounts'}).click();
    await page.locator('.platform-admin article').filter({hasText:email}).getByRole('button',{name:'Manage account'}).click();
    const account=page.locator('.platform-admin .split section');
    await account.getByLabel('Action').selectOption('SUSPENDED');await account.getByLabel('Reason',{exact:true}).fill('Synthetic suspension');await account.getByRole('button',{name:'Save change'}).click();
    await account.getByLabel('Action').locator('option[value="ACTIVE"]').waitFor({state:'attached'});
    await api('/users/me','GET',undefined,customer.accessToken,401);
    await account.getByLabel('Reason',{exact:true}).fill('Synthetic restoration');await account.getByRole('button',{name:'Save change'}).click();await account.getByLabel('Action').locator('option[value="SUSPENDED"]').waitFor({state:'attached'});
    await page.getByRole('button',{name:'Business directory'}).click();await page.getByLabel('Business search').fill(businessName);await page.getByRole('button',{name:'Search businesses'}).click();
    await page.locator('.platform-admin article').filter({hasText:businessName}).getByRole('button',{name:'Manage business'}).click();
    const panel=page.locator('.platform-admin .split section');await panel.getByLabel('Reason',{exact:true}).fill('Synthetic directory hold');await panel.getByRole('button',{name:'Save change'}).click();await panel.getByLabel('Action').locator('option[value="APPROVED"]').waitFor({state:'attached'});
    await api('/businesses/'+business.id,'GET',undefined,null,404);await panel.getByLabel('Reason',{exact:true}).fill('Synthetic business restore');await panel.getByRole('button',{name:'Save change'}).click();await panel.getByLabel('Action').locator('option[value="SUSPENDED"]').waitFor({state:'attached'});
    await page.getByRole('button',{name:'Complaint triage'}).click();await page.locator('.platform-admin article').filter({hasText:subject}).getByRole('button',{name:'Open complaint'}).click();
    await panel.getByLabel('Priority').selectOption('URGENT');await panel.getByLabel('Assigned administrator').selectOption(admin.user.id);await panel.getByLabel('Triage reason').fill('Synthetic urgent complaint');await panel.getByRole('button',{name:'Save triage'}).click();await page.getByText('Triage saved.',{exact:true}).waitFor();
    await panel.getByLabel('Complaint status').selectOption('RESOLVED');await panel.getByLabel('Response to reporter').fill('Synthetic browser resolution');await panel.getByRole('button',{name:'Save response'}).click();await page.getByText('Complaint updated.',{exact:true}).waitFor();
    await page.getByRole('button',{name:'Platform settings'}).click();await page.getByLabel('Public service notice').fill(notice);await page.getByLabel('Complaint SLA (hours)').fill('12');await page.getByRole('button',{name:'Save settings'}).click();await page.getByText('Platform settings saved.',{exact:true}).waitFor();
    await page.getByRole('button',{name:'Explore',exact:true}).click();await page.getByText(notice,{exact:true}).waitFor();
    await page.getByRole('button',{name:'Operations',exact:true}).click();await page.getByRole('button',{name:'Audit log',exact:true}).click();await page.getByLabel('Entity ID').fill(customer.user.id);await page.getByRole('button',{name:'Filter audit log'}).click();await page.locator('.admin-table tbody tr').filter({hasText:'Synthetic suspension'}).waitFor();
    assert.equal(errors.length,0,errors.join('\n'));
    console.log('PASS browser — overview, account suspension/revocation/restore, business hold/restore, complaint priority/assignment/resolution, public notice, audit filtering; no page errors.');
  }finally{
    const settings=await api('/admin/platform/settings','GET',undefined,at);
    await api('/admin/platform/settings','PUT',{revision:settings.revision,publicNotice:saved.publicNotice,supportSlaHours:saved.supportSlaHours},at);
    await browser.close();await context.dispose();
  }
})().catch(e=>{console.error(e);process.exit(1)});
