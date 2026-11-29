import { chromium, expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';

const flagship='Innaiku ten customers milk kettanga, stock illa. Ravi 500 rupees kadan vangirukan. Naalaiku 20 milk packets order pannanum.';
async function textCommand(page:Page, transcript:string) {
  await page.getByRole('textbox',{name:'Type a message'}).fill(transcript);
  await page.getByRole('button',{name:'Send',exact:true}).click();
}
async function boot(page:Page, path='/app') {
  await page.goto(path);
  await expect(page.getByRole('complementary',{name:'Shop navigation'})).toBeVisible();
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
  for(const section of ['Money in your shop','Missed sales and stock risk','Stock to check','Sales and missed orders','Recent activity'])
    await expect(page.getByRole('heading',{name:section,exact:true})).toBeVisible();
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
  if(process.env.KADAI_SCREENSHOTS) {
    await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
    await page.screenshot({path:info.outputPath('voice-review.png'),animations:'disabled',fullPage:true});
  }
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
  await expect(page.getByRole('article').filter({hasText:'Available budget'}).getByText('₹1,000',{exact:true})).toBeVisible();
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
  await expect(page.getByRole('article',{name:'Reverse action',exact:true})).toBeVisible();
  await page.getByRole('button',{name:'Confirm all',exact:true}).click();
  await expect.poll(async()=>(await dashboard(page)).missed_revenue).toBe(30000);
});

test('conversation checks stock, reviews orders and updates the dashboard after price confirmation',async({page,context},info)=>{
  await boot(page,'/app/voice');
  const overview=await context.newPage();
  await boot(overview);
  const saved=overview.locator('.saved-activity');
  const log=page.getByRole('log');
  const records=page.getByRole('complementary',{name:'Shop records'});
  await textCommand(page,'Do I still have milk on the shelf?');
  await expect(log.getByText('Milk has 4 saleable units.')).toBeVisible();
  await textCommand(page,'Customer asks for 10');
  await expect(log.getByText(/You’re short by 6/)).toBeVisible();
  await expect(records.getByText('Units short')).toBeVisible();
  await expect(records.getByText('6',{exact:true})).toBeVisible();
  await textCommand(page,'Put the order of 2 milk right now');
  await expect(log.getByText(/Do you mean a customer sale of 2 Milk/)).toBeVisible();
  await expect(page.getByRole('article',{name:'Sale',exact:true})).toHaveCount(0);
  await page.getByRole('button',{name:'Record sale',exact:true}).click();
  const sale=page.getByRole('article',{name:'Sale',exact:true});
  await expect(sale.getByText('Pending')).toBeVisible();
  await expect(records.getByText('4',{exact:true})).toBeVisible();
  await sale.getByRole('button',{name:'Cancel',exact:true}).click();
  await expect(sale.getByText('Cancelled')).toBeVisible();

  await textCommand(page,'பால் விலை ரூபாய் ஐந்து ஏற்றப்படுகிறது');
  await expect(log.getByText(/₹30 \+ ₹5 = ₹35/)).toBeVisible();
  await textCommand(page,'ஏற்கனவே அதனுடைய விலை 28 ரூபாய் இப்பொழுது நான் ஐந்து ரூபாய் 27 ரூபாய் உடன் சேர்கிறேன் அப்போ என்றால் பால்வினை 33 ரூபாய் உனக்கு புரிந்ததா');
  await expect(log.getByText(/₹28 \+ ₹5 = ₹33.*₹27/)).toBeVisible();
  const price=page.locator('#voice-review').getByRole('article',{name:'Selling price change'});
  await expect(price.getByRole('button',{name:'Confirm',exact:true})).toBeDisabled();
  await expect(saved).toHaveCount(0);
  if(process.env.KADAI_SCREENSHOTS)await page.screenshot({path:info.outputPath('grounded-voice.png'),animations:'disabled',fullPage:true});
  await price.getByRole('spinbutton',{name:'New selling price (₹)'}).fill('33');
  await price.getByRole('button',{name:'Save correction'}).click();
  await price.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect(log.getByText('Selling price saved for Milk: ₹33.')).toBeVisible();
  await expect(records.getByText('₹33',{exact:true})).toBeVisible();
  await expect(saved.getByText('₹33',{exact:true})).toBeVisible();
  await overview.close();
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
  if(process.env.KADAI_SCREENSHOTS) {
    await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
    await page.screenshot({path:info.outputPath('voice-mobile.png'),animations:'disabled',fullPage:true});
  }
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

test('media analyser uses a live test stream and stops its tracks after recognition',async()=>{
  const browser=await chromium.launch({executablePath:process.env.KADAI_BROWSER,
    args:['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream']});
  try {
    const context=await browser.newContext({permissions:['microphone']});
    await context.addInitScript(()=>{
      const state=window as Window & { testStream?: MediaStream };
      const original=navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
      navigator.mediaDevices.getUserMedia=async options=>{
        const input=await original(options);state.testStream=input;return input;
      };
      class TestRecognition {
        onresult?: (event:unknown)=>void;
        onend?: ()=>void;
        start() { this.onresult?.({resultIndex:0,results:[{isFinal:false,length:1,0:{transcript:'Check stock',confidence:.97}}]}); }
        stop() {
          this.onresult?.({resultIndex:0,results:[{isFinal:true,length:1,0:{transcript:'Check stock for milk',confidence:.97}}]});
          queueMicrotask(()=>this.onend?.());
        }
        abort() {}
      }
      Object.defineProperty(window,'SpeechRecognition',{value:TestRecognition,configurable:true});
    });
    const page=await context.newPage();
    await page.goto((process.env.KADAI_E2E_URL||'http://localhost:3000')+'/app/voice');
    await page.getByRole('button',{name:'Tap to speak',exact:true}).click();
    await expect(page.getByText('Check stock',{exact:true})).toBeVisible();
    await expect.poll(()=>page.locator('.audio-wave i').evaluateAll(nodes=>
      nodes.some(node=>parseFloat((node as HTMLElement).style.height)>3.5))).toBe(true);
    await page.getByRole('button',{name:'Stop listening',exact:true}).click();
    await expect(page.getByText('Milk has 4 saleable units.',{exact:true})).toBeVisible();
    await page.getByRole('checkbox',{name:'Review words before sending'}).check();
    await page.getByRole('button',{name:'Tap to speak',exact:true}).click();
    await expect(page.getByText('Check stock',{exact:true})).toBeVisible();
    await page.getByRole('button',{name:'Stop listening',exact:true}).click();
    const transcript=page.getByRole('textbox',{name:'Type a message'});
    await expect(transcript).toHaveValue('Check stock for milk');
    await expect(page.getByText('Milk has 4 saleable units.',{exact:true})).toHaveCount(1);
    await transcript.fill('Could you tell me if I still have milk on the shelf?');
    await page.getByRole('button',{name:'Send',exact:true}).click();
    await expect(page.getByText('Milk has 4 saleable units.',{exact:true})).toHaveCount(2);
    expect(await page.evaluate(()=>(window as Window & {testStream?:MediaStream}).testStream?.getTracks().every(track=>track.readyState==='ended'))).toBe(true);
  } finally { await browser.close(); }
});

test('ordinary questions and follow-ups appear in one conversation without saving drafts',async({page})=>{
  await boot(page,'/app/voice');
  const before=await dashboard(page);
  await textCommand(page,'Could you tell me if I still have milk on the shelf?');
  const conversation=page.getByRole('log',{name:'Conversation messages'});
  await expect(conversation.getByText('Milk has 4 saleable units.',{exact:true})).toBeVisible();
  let history:unknown[]=[];
  await page.route('**/api/voice/interpret',async route=>{
    const request=route.request().postDataJSON();
    history=request.history;
    await route.fulfill({json:{
      id:request.request_id,source:'typed',language:'en',transcript:request.transcript,operations:[],queries:[],
      warnings:[],mode:'local-conversation',reply:'Order in smaller batches if the milk is nearing expiry.',
    }});
  });
  await textCommand(page,'How can I avoid wasting it?');
  await expect(conversation.getByText('Order in smaller batches if the milk is nearing expiry.')).toBeVisible();
  expect(history).toEqual([{role:'user',text:'Could you tell me if I still have milk on the shelf?'},
    {role:'assistant',text:'Milk has 4 saleable units.'}]);
  expect(await dashboard(page)).toEqual(before);
  await page.unroute('**/api/voice/interpret');
  await textCommand(page,'Two bread loaves are out of stock.');
  await expect(page.getByRole('button',{name:'Confirm all',exact:true})).toBeEnabled();
  await textCommand(page,'Yes');
  await expect(conversation.getByText('When you’re ready to save these drafts, tap Confirm.')).toBeVisible();
  expect(await dashboard(page)).toEqual(before);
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
  await page.getByRole('link',{name:'Inventory',exact:true}).first().click();
  await expect(page.getByRole('heading',{level:1,name:'Inventory'})).toBeVisible();
  await expect(page.getByText(/The network is unavailable/)).toBeVisible();
  await context.setOffline(false);
  expect((await dashboard(page)).missed_revenue).toBe(6000);
});

test('interactive OpenAPI and PWA assets are same-origin',async({page})=>{
  await page.goto('/api/docs');
  await expect(page.getByRole('heading',{name:/^KadaiMind AI/})).toBeVisible();
  await expect(page.getByRole('link',{name:'/api/health',exact:true})).toBeVisible();
  for(const url of ['/manifest.webmanifest','/icons/kadai-192.png','/icons/kadai-512.png','/icons/kadai-maskable.png']){
    expect((await page.request.get(url)).ok(),url).toBeTruthy();
  }
});

test('catalog add, stock receipt, custom alias and batch damage are functional',async({page})=>{
  await boot(page,'/app/inventory');
  await page.getByRole('button',{name:'Add product',exact:true}).click();
  let dialog=page.getByRole('dialog');
  for(const [label,value] of [['Product','Lime Juice'],['Category','Beverages'],['Brand','Kadai Fresh'],['Size','250 ml'],['Unit','bottle'],['Selling price (₹)','30'],['Unit cost (₹)','20']]){
    await dialog.getByLabel(label,{exact:true}).fill(value);
  }
  await dialog.getByRole('button',{name:'Save',exact:true}).click();
  const item=page.getByRole('row').filter({hasText:'Lime Juice'}).first();
  await expect(item).toBeVisible();
  await item.getByRole('button',{name:'Update stock',exact:true}).click();
  await dialog.getByRole('spinbutton',{name:'Quantity',exact:true}).fill('5');
  await dialog.getByRole('button',{name:'Review actions',exact:true}).click();
  await dialog.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect(item.getByText('5 bottle',{exact:true})).toBeVisible();
  await item.getByRole('button',{name:'Add alias',exact:true}).click();
  await dialog.getByRole('textbox',{name:'Local product name',exact:true}).fill('nimbu drink');
  await dialog.getByRole('button',{name:'Save',exact:true}).click();
  await expect(dialog).toHaveCount(0);
  const batch=page.getByRole('row').filter({hasText:'Lime Juice'}).filter({has:page.getByRole('button',{name:'Record stock loss'})});
  await batch.getByRole('button',{name:'Record stock loss'}).click();
  await dialog.getByRole('spinbutton',{name:'Quantity',exact:true}).fill('2');
  await dialog.getByRole('button',{name:'Review actions',exact:true}).click();
  await dialog.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect(item.getByText('3 bottle',{exact:true})).toBeVisible();
  await page.getByRole('link',{name:'Voice Studio',exact:true}).first().click();
  await textCommand(page,'Check stock for nimbu drink.');
  await expect(page.getByText('Lime Juice has 3 saleable units.',{exact:true})).toBeVisible();
});

test('credit payment, briefing, simulator and required reset confirmation',async({page})=>{
  await boot(page,'/app/credit');
  const before=await dashboard(page);
  await page.getByRole('button',{name:'Repayment',exact:true}).click();
  const dialog=page.getByRole('dialog');
  await dialog.getByLabel('Customer',{exact:true}).fill('Ravi');
  await dialog.getByRole('spinbutton',{name:'Amount (₹)',exact:true}).fill('100');
  await dialog.getByRole('button',{name:'Review actions',exact:true}).click();
  await dialog.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect.poll(async()=>(await dashboard(page)).credit).toBe(before.credit-10000);
  expect((await dashboard(page)).sales).toBe(before.sales);
  await page.getByRole('link',{name:'What-if Simulator',exact:true}).first().click();
  await page.getByRole('combobox',{name:'Product',exact:true}).selectOption({label:'Milk'});
  await page.getByRole('button',{name:'Run simulation'}).click();
  await expect(page.getByText('10 units at ₹25.',{exact:false})).toBeVisible();
  expect(await dashboard(page)).toEqual({...before,credit:before.credit-10000});
  await page.getByRole('link',{name:'Overview',exact:true}).first().click();
  await page.getByRole('button',{name:'Daily briefing',exact:true}).click();
  await expect(page.getByText(/Recorded sales .+ Outstanding credit/)).toBeVisible();
  await page.getByRole('link',{name:'Settings',exact:true}).first().click();
  await page.getByRole('button',{name:'Reset demo data',exact:true}).click();
  await dialog.getByRole('button',{name:'Cancel',exact:true}).click();
  expect((await dashboard(page)).credit).toBe(before.credit-10000);
  await page.getByRole('button',{name:'Reset demo data',exact:true}).click();
  await dialog.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect.poll(async()=>(await dashboard(page)).credit).toBe(before.credit);
});

test('recorded supplier purchase and recommendation decision are reviewable',async({page})=>{
  await boot(page,'/app/suppliers');
  await page.getByRole('button',{name:'Supplier purchase',exact:true}).click();
  const dialog=page.getByRole('dialog');
  await dialog.getByRole('combobox',{name:'Product',exact:true}).selectOption({label:'Rice'});
  await dialog.getByRole('textbox',{name:'Supplier',exact:true}).fill('Kaveri Wholesale');
  await dialog.getByRole('spinbutton',{name:'Quantity',exact:true}).fill('2');
  await dialog.getByRole('spinbutton',{name:'Unit cost (₹)',exact:true}).fill('52');
  await dialog.getByRole('button',{name:'Review actions',exact:true}).click();
  await dialog.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect(page.getByRole('row').filter({hasText:'Kaveri Wholesale'}).filter({hasText:'Rice'}).getByText('₹52',{exact:true})).toBeVisible();
  await page.getByRole('link',{name:'Business Insights',exact:true}).first().click();
  const suggestion=page.locator('.insight').filter({has:page.getByRole('heading',{name:'Restock Milk',exact:true})});
  await suggestion.getByRole('button',{name:'Dismiss',exact:true}).click();
  await dialog.getByRole('button',{name:'Confirm',exact:true}).click();
  await expect(suggestion).toHaveCount(0);
  await page.getByRole('checkbox',{name:'View all'}).check();
  await expect(suggestion.getByText('Dismissed',{exact:true})).toBeVisible();
});
