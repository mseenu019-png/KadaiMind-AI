import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';

const flagship='Innaiku ten customers milk kettanga, stock illa. Ravi 500 rupees kadan vangirukan. Naalaiku 20 milk packets order pannanum.';
async function textCommand(page:Page, transcript:string) {
  await page.getByRole('textbox',{name:'Type a command'}).fill(transcript);
  await page.getByRole('button',{name:'Send',exact:true}).click();
}
async function boot(page:Page, path='/app') {
  await page.goto(path);
  await expect(page.getByRole('navigation',{name:'Shop navigation'})).toBeVisible();
}
async function dashboard(page:Page) {
  const response=await page.request.get('/api/dashboard');
  expect(response.ok()).toBeTruthy();
  return (await response.json()).totals;
}

test('landing assets, guided mixed-language review, confirmation, dashboard and plan', async ({page},info)=>{
  const failures:string[]=[];
  page.on('pageerror',error=>failures.push(error.message));
  page.on('response',response=>{if(response.status()>=500)failures.push(response.status()+' '+response.url());});
  await page.goto('/');
  await expect(page.getByRole('heading',{name:'Discover the revenue your shop never recorded.'})).toBeVisible();
  const image=page.getByAltText('Illustrative Tamil Nadu kirana shopkeeper with a smartphone, speaking with a customer');
  await expect(image).toBeVisible();
  expect(await image.evaluate(node=>(node as HTMLImageElement).naturalWidth)).toBeGreaterThan(1000);
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('landing.png'),animations:'disabled'});
  await page.getByRole('button',{name:'Try interactive demo'}).click();
  await expect(page).toHaveURL(/\/app$/);
  await expect(page.getByRole('heading',{name:'Speak to KadaiMind'})).toBeVisible();
  const before=await dashboard(page);
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('dashboard.png'),animations:'disabled'});
  await page.getByRole('link',{name:'Open Voice Studio'}).click();
  await page.getByRole('button',{name:'Guided demo'}).click();
  await page.getByRole('button',{name:'Use demo text'}).click();
  const demand=page.getByRole('article',{name:'Unmet demand'});
  await expect(demand.getByText('Did each customer request one milk packet?')).toBeVisible();
  await expect(page.getByRole('article',{name:'Credit',exact:true}).getByText(/₹500/)).toBeVisible();
  await expect(page.getByRole('article',{name:'Purchase reminder',exact:true})).toBeVisible();
  await expect(page.getByRole('button',{name:'Confirm all',exact:true})).toBeDisabled();
  expect(await dashboard(page)).toEqual(before);
  await demand.getByRole('button',{name:'One each'}).click();
  await expect(demand.getByText('₹300',{exact:true})).toBeVisible();
  await expect(demand.getByText('₹50',{exact:true})).toBeVisible();
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('voice-review.png'),animations:'disabled',fullPage:true});
  await page.getByRole('button',{name:'Confirm all',exact:true}).click();
  await expect(demand.getByText('Confirmed',{exact:true})).toBeVisible();
  expect((await dashboard(page)).missed_revenue).toBe(30000);
  expect((await dashboard(page)).credit).toBe(before.credit+50000);
  await page.getByRole('link',{name:'Invisible Revenue',exact:true}).first().click();
  await expect(page.getByRole('heading',{name:'Invisible Revenue',exact:true})).toBeVisible();
  await expect(page.getByText('₹50',{exact:true})).toBeVisible();
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('demand.png'),animations:'disabled'});
  await page.getByRole('link',{name:'Open purchase planner'}).click();
  await expect(page.getByRole('heading',{name:'Purchase Planner',exact:true})).toBeVisible();
  await expect(page.getByText('₹2,000',{exact:true})).toBeVisible();
  await page.getByRole('spinbutton',{name:'Budget (₹)'}).fill('1000');
  await page.getByRole('button',{name:'Generate plan'}).click();
  await expect(page.getByText('₹1,000',{exact:true})).toBeVisible();
  expect(failures).toEqual([]);
});

test('real substitution flow records only accepted sales, then undo restores them', async ({page})=>{
  await boot(page,'/app/voice');
  await textCommand(page,'Ten milk packets are out of stock.');
  await page.getByRole('button',{name:'Confirm all',exact:true}).click();
  await expect(page.getByRole('article',{name:'Unmet demand'}).getByText('Confirmed')).toBeVisible();
  await page.getByRole('link',{name:'Invisible Revenue',exact:true}).first().click();
  await page.getByRole('button',{name:'Find substitutes'}).click();
  await expect(page.getByRole('heading',{name:'Toned Milk'})).toBeVisible();
  await page.getByRole('spinbutton',{name:'Quantity'}).fill('2');
  await page.getByRole('button',{name:'Customer accepted',exact:true}).click();
  await page.getByRole('dialog').getByRole('button',{name:'Confirm',exact:true}).click();
  await expect(page.getByText('₹240',{exact:true}).first()).toBeVisible();
  await page.getByRole('link',{name:'Voice Studio',exact:true}).first().click();
  await page.getByRole('button',{name:'Undo last'}).click();
  await expect(page.getByRole('article',{name:'Reverse action'})).toBeVisible();
  await page.getByRole('button',{name:'Confirm all',exact:true}).click();
  await expect.poll(async()=>(await dashboard(page)).missed_revenue).toBe(30000);
});

test('typed onboarding, language and dark theme persist',async({page},info)=>{
  await page.goto('/onboarding');
  await page.getByRole('textbox',{name:'Shop name'}).fill('Anbu Corner');
  await page.getByLabel('Business type').selectOption('grocer');
  await page.getByRole('button',{name:'Open my shop'}).click();
  await expect(page.getByText('Anbu Corner',{exact:true}).first()).toBeVisible();
  await expect(page.getByText('₹0',{exact:true}).first()).toBeVisible();
  await page.getByRole('combobox',{name:'Language',exact:true}).selectOption('ta');
  await expect(page.getByRole('heading',{name:'கண்ணோட்டம்',exact:true})).toBeVisible();
  await page.getByRole('button',{name:'தோற்றம்',exact:true}).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme','dark');
  await page.reload();
  await expect(page.getByRole('heading',{name:'கண்ணோட்டம்',exact:true})).toBeVisible();
  await expect(page.locator('html')).toHaveAttribute('lang','ta');
  await expect(page.locator('html')).toHaveAttribute('data-theme','dark');
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('dashboard-tamil-dark.png'),animations:'disabled'});
});

test('mobile landing, voice review and every app page fit the viewport',async({browser},info)=>{
  const context=await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,deviceScaleFactor:1});
  const page=await context.newPage();
  const overflow=()=>page.evaluate(()=>document.documentElement.scrollWidth>window.innerWidth);
  await page.goto('/');
  await expect(page.locator('h1')).toContainText('Discover the revenue');
  expect(await overflow()).toBe(false);
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('landing-mobile.png'),animations:'disabled'});
  await page.getByRole('button',{name:'Try interactive demo'}).click();
  await expect(page.getByRole('navigation',{name:'Mobile navigation'})).toBeVisible();
  const routes=[['voice','Voice Studio'],['demand','Invisible Revenue'],['inventory','Inventory'],['planner','Purchase Planner'],['ledger','Transactions'],['credit','Customer Credit'],['suppliers','Suppliers'],['forecast','Forecast'],['expiry','Expiry & Waste'],['insights','Business Insights'],['settings','Settings'],['help','Demo & Help'],['simulator','What-if Simulator']];
  for(const [route,heading] of routes){
    await page.goto('/app/'+route);
    await expect(page.getByRole('heading',{name:heading,level:1,exact:true})).toBeVisible();
    await expect(page.locator('main [aria-busy=true]')).toHaveCount(0);
    expect(await overflow(),route).toBe(false);
  }
  await page.getByRole('navigation',{name:'Mobile navigation'}).getByRole('link',{name:'Voice Studio'}).click();
  await textCommand(page,flagship);
  await expect(page.getByRole('article',{name:'Unmet demand'})).toBeVisible();
  expect(await overflow()).toBe(false);
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('voice-mobile.png'),animations:'disabled',fullPage:true});
  await context.close();
});

test('microphone permission error keeps the typed workflow usable',async({page})=>{
  await page.addInitScript(()=>{
    const mock = class { };
    Object.defineProperty(window,'SpeechRecognition',{value:mock,configurable:true});
    Object.defineProperty(navigator.mediaDevices,'getUserMedia',{value:()=>Promise.reject(new DOMException('denied','NotAllowedError'))});
  });
  await boot(page,'/app/voice');
  await page.getByRole('button',{name:'Tap to speak',exact:true}).click();
  await expect(page.getByRole('alert').getByText(/Allow microphone access/)).toBeVisible();
  await textCommand(page,'Check stock for milk');
  await expect(page.getByText('Milk has 4 saleable units.',{exact:true})).toBeVisible();
});

test('offline typed draft and previously approved action synchronize once',async({context,page})=>{
  await boot(page,'/app/voice');
  await page.evaluate(()=>navigator.serviceWorker.ready);
  await expect.poll(()=>page.evaluate(()=>Boolean(navigator.serviceWorker.controller))).toBe(true);
  await context.setOffline(true);
  await textCommand(page,'Two milk packets are out of stock.');
  await expect(page.getByRole('heading',{name:'Queued offline'})).toBeVisible();
  await expect(page.getByRole('article',{name:'Unmet demand'})).toHaveCount(0);
  await context.setOffline(false);
  await expect(page.getByRole('article',{name:'Unmet demand'})).toBeVisible();
  expect((await dashboard(page)).missed_revenue).toBe(0);
  await context.setOffline(true);
  await page.getByRole('button',{name:'Confirm all',exact:true}).click();
  await expect(page.getByRole('heading',{name:'Queued offline'})).toBeVisible();
  await context.setOffline(false);
  await expect(page.getByRole('article',{name:'Unmet demand'}).getByText('Confirmed',{exact:true})).toBeVisible();
  expect((await dashboard(page)).missed_revenue).toBe(6000);
  await context.setOffline(true);
  await page.reload();
  await expect(page.getByRole('heading',{level:1,name:'Voice Studio'})).toBeVisible();
  await context.setOffline(false);
  expect((await dashboard(page)).missed_revenue).toBe(6000);
});

test('interactive OpenAPI and PWA assets are same-origin',async({page})=>{
  await page.goto('/api/docs');
  await expect(page.getByText('KadaiMind AI',{exact:true}).first()).toBeVisible();
  await expect(page.getByText('/api/health',{exact:true}).first()).toBeVisible();
  for(const url of ['/manifest.webmanifest','/icons/kadai-192.png','/icons/kadai-512.png','/icons/kadai-maskable.png']){
    expect((await page.request.get(url)).ok(),url).toBeTruthy();
  }
});
