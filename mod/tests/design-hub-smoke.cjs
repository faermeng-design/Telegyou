const {chromium} = require('playwright-core');
const assert = require('node:assert/strict');
(async () => {
  const browser = await chromium.launch({executablePath:process.argv[3]});
  try {
    const page = await browser.newPage({hasTouch:true});
    const errors=[];
    page.on('pageerror',e=>errors.push(e.message));
    await page.addInitScript(()=>{
      window.calls=[];
      window.Design={translate:s=>s,set:(...args)=>calls.push(args)};
      window.settings={accentNames:['Лаванда','Зелёный'],bgNames:['Светлый'],accentColors:[-11123,-4456],bgColors:[-1],
        dark:true,style:0,accent:0,bg:0,m3:true,speed:.8,size:.6,density:54,blur:8,tabs:0,panel:1,buttons:true,
        icons:['Классика','Зима'],icon:0,colors:[0,0],palettes:[[1,2],[3,4]],labels:['Свои','Чужие'],
        bulbNames:['Классика'],bulbs:0,animation:0,lights:true,notify:0};
    });
    await page.route('https://appassets.androidplatform.net/**',r=>r.abort());
    await page.goto(new URL('design.html',process.argv[2]).href);
    await page.evaluate(()=>syncDesign(settings,''));
    for(const width of [320,390,430]){
      await page.setViewportSize({width,height:780});
      for(const mode of ['dark','light']){
        await page.evaluate(mode=>{if(document.documentElement.dataset.theme!==mode)document.querySelector('#themeToggleBtn').click()},mode);
        for(const k of ['style','effects','palette','other','all']){
          await page.locator('.folder-btn[data-tab='+k+']').click();
          assert.equal(await page.locator('section:not(.is-hidden)').count(),k==='all'?4:1);
          assert.deepEqual(await page.evaluate(()=>Array.from(document.querySelectorAll('.m3-row,.choice-grid,.top-bar,#fps')).filter(e=>e.scrollWidth>e.clientWidth+1).map(e=>e.innerText)),[]);
        }
      }
    }
    await page.evaluate(()=>syncDesign(settings,'fps'));
    for(const rate of [30,60,90,120,144]){
      await page.getByRole('button',{name:String(rate),exact:true}).click();
      assert.deepEqual(await page.evaluate(()=>calls.pop()),['fps',rate,0]);
      await page.evaluate(rate=>syncDesign({...settings,fps:rate},''),rate);
      assert.equal(await page.locator('#fps .is-active').textContent(),String(rate));
    }
    await page.evaluate(()=>syncDesign(settings,'hang'));
    await page.locator('[data-action=hang]').click();
    await page.locator('[data-switch=lights]').click();
    await page.locator('[data-out=val-density]').tap();
    await page.evaluate(()=>syncDesign(settings,'openIconsBtn'));
    await page.locator('#openIconsBtn').click();
    await page.locator('[data-switch=tails]').click();
    assert.deepEqual(await page.evaluate(()=>calls.at(-1)),['tails',1,0]);
    assert.deepEqual(await page.evaluate(()=>calls.map(c=>c[0])),['hang','lights','density','iconsPage','tails']);
    assert.equal(await page.locator('body').innerText().then(s=>s.includes('Предпросмотр звонка')),false);
    assert.deepEqual(errors,[]);
    console.log('Design Hub OK');
  } finally { await browser.close(); }
})().catch(e=>{console.error(e);process.exitCode=1});
