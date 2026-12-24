/* Run only against a disposable local stack. Playwright is an optional separate tooling dependency. */
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');

(async()=>{
  const root=process.env.WEB_BASE||'http://localhost:5173';
  const token=randomUUID().slice(0,8),password='BrowserFixture!'+token;
  const buyerEmail='browser-buyer-'+token+'@example.invalid',ownerEmail='browser-owner-'+token+'@example.invalid';
  const context=await request.newContext({baseURL:root});
  async function api(path,method='GET',data,access,status=200){
    const response=await context.fetch('/api/v1'+path,{method,data,headers:access?{Authorization:'Bearer '+access}:{}});
    assert.equal(response.status(),status,method+' '+path+' '+await response.text());
    return status===204?null:response.json();
  }
  async function register(email,displayName){
    await api('/auth/register','POST',{email,displayName,password},null,201);
    return (await api('/auth/login','POST',{email,password})).accessToken;
  }
  const owner=await register(ownerEmail,'Browser seller '+token);
  await register(buyerEmail,'Browser buyer '+token);
  const admin=(await api('/auth/login','POST',{email:process.env.APP_ADMIN_EMAIL,password:process.env.APP_ADMIN_PASSWORD})).accessToken;
  const city=(await api('/cities'))[0].id;
  const business=await api('/businesses','POST',{name:'Browser store '+token,category:'Groceries',cityId:city,area:'Fixture area',address:'Synthetic fixture',description:'Browser smoke fixture'},owner,201);
  await api('/admin/businesses/'+business.id+'/verification','POST',{decision:'APPROVED'},admin);
  const group='Browser item '+token;
  const product={name:group,category:'Groceries',description:'Test product',price:25,published:true,inStock:true,variantGroup:group,stockQuantity:4};
  await api('/businesses/'+business.id+'/products','POST',{...product,sku:'S-'+token,variantLabel:'Small'},owner,201);
  const large=await api('/businesses/'+business.id+'/products','POST',{...product,sku:'L-'+token,variantLabel:'Large',price:40},owner,201);
  const chrome=process.env.CHROME_EXECUTABLE;
  const browser=await chromium.launch({headless:true,...(chrome?{executablePath:chrome}:{}),...(process.env.CHROME_ARGS_JSON?{args:JSON.parse(process.env.CHROME_ARGS_JSON)}:{})});
  const errors=[];
  try{
    const page=await browser.newPage({viewport:{width:1360,height:900}});
    page.on('pageerror',e=>errors.push(e.message));
    async function signIn(email){
      await page.goto(root);await page.getByRole('button',{name:'Sign in',exact:true}).click();
      await page.getByLabel('Email',{exact:true}).fill(email);await page.getByLabel('Password',{exact:true}).fill(password);
      await page.getByRole('button',{name:'Sign in',exact:true}).last().click();
      await page.getByRole('button',{name:'Sign out',exact:true}).waitFor();
    }
    await signIn(ownerEmail);await page.getByRole('button',{name:'For businesses'}).click();
    const item=page.locator('.catalog-item').filter({hasText:'SKU L-'+token});
    await item.getByText('Product image',{exact:true}).click();
    await item.locator('input[type=file]').setInputFiles({name:'fixture.png',mimeType:'image/png',buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGMQaFAAAAFUALFiU78+AAAAAElFTkSuQmCC','base64')});
    await item.getByRole('button',{name:'Upload image'}).click();
    await item.getByText('Image saved.',{exact:true}).waitFor();
    await item.locator('img').waitFor();
    await page.getByRole('button',{name:'Sign out'}).click();

    await signIn(buyerEmail);
    await page.getByLabel('Search local listings').fill(token);
    await page.getByRole('button',{name:'Search',exact:true}).click();
    const card=page.locator('.marketplace-product').filter({has:page.getByRole('heading',{name:group,exact:true})});
    await card.getByLabel('Choose variant').selectOption(large.id);
    await card.locator('img').waitFor();
    await card.locator('img').evaluate(img=>img.decode());
    await card.getByRole('button',{name:'Add to cart'}).click();
    await card.getByText('Added to your cart.').waitFor();
    await page.getByRole('button',{name:'Cart',exact:true}).click();
    await page.getByRole('heading',{name:'Shopping cart'}).waitFor();
    await page.getByRole('button',{name:'Increase '+group}).click();
    await page.locator('.quantity span').filter({hasText:'2'}).waitFor();
    await page.getByLabel('Fulfillment').selectOption('PICKUP');
    await page.getByRole('button',{name:'Place cash order'}).click();
    const detail=page.locator('.order-detail');
    await detail.getByText('Cash on pickup · Pending',{exact:true}).waitFor();
    const orderId=(await detail.getByRole('heading',{name:/Order /}).textContent()).split(' ')[1].toLowerCase();
    await page.getByRole('button',{name:'Sign out'}).click();

    await signIn(ownerEmail);await page.getByRole('button',{name:'For businesses'}).click();
    const summary=page.locator('.owner-orders .order-summary').filter({hasText:orderId});
    await summary.click();
    const sellerDetail=page.locator('.order-detail');
    for(const status of ['Accepted','Preparing','Ready']){
      await sellerDetail.getByRole('button',{name:status,exact:true}).click();
      await sellerDetail.locator('.status').filter({hasText:status}).waitFor();
    }
    assert.equal(await sellerDetail.getByRole('button',{name:'Complete order'}).isDisabled(),true);
    await sellerDetail.getByLabel('Confirm the full cash amount was collected').check();
    await sellerDetail.getByRole('button',{name:'Complete order'}).click();
    await sellerDetail.getByText('Cash on pickup · Collected',{exact:true}).waitFor();
    await page.getByRole('button',{name:'Sign out'}).click();

    await signIn(buyerEmail);await page.getByRole('button',{name:'Orders',exact:true}).click();
    await page.locator('.order-summary').filter({hasText:orderId}).click();
    await page.locator('.order-detail').getByText('Cash on pickup · Collected',{exact:true}).waitFor();
    assert.deepEqual(errors,[]);
    console.log('PASS browser marketplace: seller upload, public variant/image, cart quantity, pickup cash checkout, seller lifecycle, buyer order history; no page errors');
  }finally{await browser.close();await context.dispose()}
})().catch(e=>{console.error(e);process.exitCode=1});
