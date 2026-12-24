/* Run only against a disposable development stack; all records are synthetic. */
const {chromium,request}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
const {randomUUID}=require('node:crypto');
(async()=>{
  const root=process.env.WEB_BASE||'http://localhost:5173',nonce=randomUUID().slice(0,8),pw='BrowserFixture!'+nonce;
  const employerEmail='v06-employer-'+nonce+'@example.invalid',candidateEmail='v06-candidate-'+nonce+'@example.invalid';
  const employerName='Browser employer '+nonce,candidateName='Browser candidate '+nonce,title='Browser vacancy '+nonce,category='Fixture category '+nonce;
  const context=await request.newContext({baseURL:root});
  async function api(path,method='GET',data,token,status=200){const r=await context.fetch('/api/v1'+path,{method,data,headers:token?{Authorization:'Bearer '+token}:{}});assert.equal(r.status(),status,method+' '+path+' '+await r.text());return r.json()}
  async function register(email,name){await api('/auth/register','POST',{email,displayName:name,password:pw},null,201)}
  await register(employerEmail,employerName);await register(candidateEmail,candidateName);
  const city=(await api('/cities'))[0].id;
  const browser=await chromium.launch({headless:true,...(process.env.CHROME_EXECUTABLE?{executablePath:process.env.CHROME_EXECUTABLE}:{}),...(process.env.CHROME_ARGS_JSON?{args:JSON.parse(process.env.CHROME_ARGS_JSON)}:{})});
  const errors=[];
  try{
    const page=await browser.newPage({viewport:{width:1440,height:900}});page.setDefaultTimeout(15000);page.on('pageerror',e=>errors.push(e.message));page.on('dialog',d=>d.accept());
    async function signIn(email,password=pw){await page.goto(root);await page.getByRole('button',{name:'Sign in',exact:true}).click();await page.getByLabel('Email',{exact:true}).fill(email);await page.getByLabel('Password',{exact:true}).fill(password);await page.getByRole('button',{name:'Sign in',exact:true}).last().click();await page.getByRole('button',{name:'Sign out',exact:true}).waitFor()}
    const signOut=()=>page.getByRole('button',{name:'Sign out',exact:true}).click();
    const jobs=()=>page.getByRole('navigation').getByRole('button',{name:'Jobs',exact:true}).click();
    async function admin(){await signIn(process.env.APP_ADMIN_EMAIL,process.env.APP_ADMIN_PASSWORD);await page.getByRole('button',{name:'Operations',exact:true}).click();await page.getByRole('button',{name:'Jobs & employment',exact:true}).click()}
    async function employer(){await signIn(employerEmail);await jobs();await page.getByRole('button',{name:'Employer workspace'}).click()}
    async function find(){await jobs();await page.getByLabel('Search jobs',{exact:true}).fill(nonce);await page.getByRole('button',{name:'Search jobs',exact:true}).click();await page.locator('.job-card').filter({has:page.getByRole('heading',{name:title,exact:true})}).getByRole('button',{name:'View vacancy'}).click();await page.getByRole('heading',{name:title,exact:true}).waitFor()}
    await signIn(candidateEmail);await jobs();await page.getByRole('button',{name:'My job profile'}).click();
    await page.getByLabel('Candidate name').fill(candidateName);await page.getByLabel('City',{exact:true}).selectOption(city);
    await page.getByLabel('Contact phone').fill('9000000002');await page.getByLabel('Skills',{exact:true}).fill('Synthetic browser skill');
    await page.getByLabel('Education',{exact:true}).fill('Synthetic browser education');await page.getByLabel('Years of experience').fill('2');
    await page.getByLabel('Professional summary').fill('Synthetic candidate profile');await page.getByLabel('Notify me when new vacancies in my city are approved').check();
    await page.getByLabel('Alert category (optional exact category)').fill(category);await page.getByRole('button',{name:'Save job profile'}).click();await page.getByText('Job profile saved.').waitFor();await signOut();

    await employer();await page.getByLabel('Employer / organization name').fill(employerName);await page.getByLabel('City',{exact:true}).selectOption(city);
    await page.getByLabel('Area',{exact:true}).fill('Fixture area');await page.getByLabel('Private contact phone').fill('9000000001');
    await page.getByLabel('Organization description').fill('Synthetic employer');await page.getByRole('button',{name:'Submit employer profile'}).click();await page.getByText('Employer profile submitted for review.').waitFor();await signOut();

    await admin();await page.locator('.review-row').filter({hasText:employerName}).getByRole('button',{name:'Save decision'}).click();await page.getByText('Review decision saved.').waitFor();await signOut();
    await employer();await page.getByLabel('Job title').fill(title);await page.getByLabel('Job category').fill(category);await page.getByLabel('Job description').fill('Synthetic role description');await page.getByLabel('Requirements',{exact:true}).fill('Fixture skill');
    await page.getByLabel('Monthly salary minimum').fill('10000');await page.getByLabel('Monthly salary maximum').fill('15000');
    await page.getByLabel('Application deadline (IST)').fill(new Date(Date.now()+10*86400000+330*60000).toISOString().slice(0,10));
    await page.getByRole('button',{name:'Save vacancy draft'}).click();await page.getByText('Vacancy draft saved.',{exact:false}).waitFor();
    await page.locator('.review-row').filter({hasText:title}).getByRole('button',{name:'Submit for approval'}).click();await page.getByText('Vacancy submitted for moderation.').waitFor();await signOut();

    await admin();await page.getByRole('button',{name:'Vacancy moderation'}).click();await page.locator('.review-row').filter({hasText:title}).getByRole('button',{name:'Save decision'}).click();await page.getByText('Review decision saved.').waitFor();await signOut();

    await signIn(candidateEmail);await page.getByRole('button',{name:/^Inbox/}).click();await page.getByText('New local vacancy',{exact:true}).waitFor();
    await find();assert.equal(await page.getByText('9000000001',{exact:false}).count(),0);
    await page.getByLabel('Cover note').fill('Synthetic browser application');await page.getByLabel('I agree to share a snapshot').check();await page.getByRole('button',{name:'Submit application'}).click();await page.getByText('Application submitted.',{exact:false}).waitFor();await signOut();

    await employer();await page.locator('.review-row').filter({hasText:title}).getByRole('button',{name:'View candidates'}).click();
    const candidate=page.locator('.review-row').filter({has:page.getByRole('heading',{name:candidateName,exact:true})});
    await candidate.getByText('Candidate profile snapshot').click();await candidate.getByText('9000000002',{exact:false}).waitFor();
    await candidate.getByRole('button',{name:'Shortlisted',exact:true}).click();await candidate.getByRole('button',{name:'Interview',exact:true}).click();
    await candidate.getByRole('button',{name:'Hired',exact:true}).click();await candidate.locator('.stock').filter({hasText:'Hired'}).waitFor();await signOut();

    await signIn(candidateEmail);await jobs();await page.getByRole('button',{name:'My applications',exact:true}).click();
    await page.locator('.review-row').filter({hasText:title}).locator('.stock').filter({hasText:'Hired'}).waitFor();
    await jobs();await page.getByLabel('Search jobs',{exact:true}).fill(nonce);await page.getByRole('button',{name:'Search jobs',exact:true}).click();await page.getByText('No matching open vacancies.',{exact:false}).waitFor();
    assert.deepEqual(errors,[]);
    console.log('PASS browser v0.6: opted-in job profile, employer application and approval, vacancy creation and moderation, alert, discovery, consented application, private candidate snapshot, shortlist/interview/hire, candidate tracking and filled-vacancy removal; no page errors');
  }finally{await browser.close();await context.dispose()}
})().catch(e=>{console.error(e);process.exitCode=1});
