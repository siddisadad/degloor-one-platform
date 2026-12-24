#!/usr/bin/env node
// Optional browser regression. Run ONLY against a disposable local installation.
// Install Playwright separately; PLAYWRIGHT_MODULE can point to its module directory.
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const assert = require('node:assert/strict');
const url = process.env.WEB_BASE || 'http://127.0.0.1:5173';
if (!['127.0.0.1', 'localhost'].includes(new URL(url).hostname)) {
  throw new Error('This script creates test accounts and only supports a local development stack.');
}

(async () => {
  const chrome = process.env.CHROME_EXECUTABLE;
  const browser = await chromium.launch({
    headless: true,
    ...(chrome ? { executablePath: chrome } : {}),
  });
  try {
    const page = await browser.newPage({ viewport: { width: 1280, height: 900 } });
    const pageErrors = [];
    page.on('pageerror', error => pageErrors.push(error.message));
    await page.goto(url, { waitUntil: 'domcontentloaded' });
    await page.getByRole('button', { name: 'Sign in', exact: true }).click();
    await page.getByRole('button', { name: 'New to Degloor One? Create an account' }).click();
    const email = `ui-${Date.now()}@example.invalid`;
    const password = 'UITestPassword!123';
    await page.getByLabel('Full name').fill('UI Test User');
    await page.getByLabel('Email', { exact: true }).fill(email);
    await page.getByLabel('Password', { exact: true }).fill(password);
    await page.getByRole('button', { name: 'Create account', exact: true }).click();
    await page.getByText('Account created. Sign in to continue.').waitFor();
    await page.getByLabel('Email', { exact: true }).fill(email);
    await page.getByLabel('Password', { exact: true }).fill(password);
    await page.getByRole('button', { name: 'Sign in', exact: true }).last().click();
    await page.getByRole('button', { name: 'My account' }).click();
    await page.getByRole('heading', { name: 'My account' }).waitFor();
    await page.getByLabel('Display name').fill('Updated UI Test');
    await page.getByRole('button', { name: 'Save profile' }).click();
    await page.getByText('Profile updated.').waitFor();
    await page.getByLabel('Address label').fill('Home');
    await page.getByLabel('Recipient name').fill('UI Test User');
    await page.getByLabel('Mobile number').fill('9000000000');
    await page.getByLabel('House number, street').fill('Example house');
    await page.getByLabel('Area', { exact: true }).fill('Test area');
    await page.getByLabel('City', { exact: true }).selectOption({ label: 'Degloor' });
    await page.getByLabel('PIN code').fill('431717');
    await page.getByRole('button', { name: 'Save address' }).click();
    await page.getByText('Address saved.').waitFor();
    await page.getByRole('heading', { name: 'Home', exact: true }).waitFor();
    await page.getByText('Default', { exact: true }).waitFor();
    await page.getByRole('button', { name: 'Edit', exact: true }).click();
    await page.getByLabel('Address label').fill('Updated Home');
    await page.getByRole('button', { name: 'Save address' }).click();
    await page.getByRole('heading', { name: 'Updated Home', exact: true }).waitFor();
    page.once('dialog', dialog => dialog.accept());
    await page.getByRole('button', { name: 'Remove', exact: true }).click();
    await page.getByText('No saved addresses yet.').waitFor();
    assert.deepEqual(pageErrors, []);
    console.log('PASS browser account smoke: register, login, profile update, address add/edit/delete, no page errors');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
