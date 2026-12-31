const assert = require('node:assert/strict');
const { chromium } = require('playwright-core');

async function run() {
    const [url, executablePath] = process.argv.slice(2);
    const browser = await chromium.launch({ executablePath });
    try {
        const page = await browser.newPage();
        const errors = [];
        page.on('pageerror', error => errors.push(error.message));
        await page.goto(url);
        for (const width of [320, 390, 430]) {
            await page.setViewportSize({ width, height: 844 });
            for (const light of [false, true]) {
                await page.evaluate(light => {
                    state.m3e = true;
                    state.m3eDark = !light;
                    switchTab(0);
                }, light);
                for (let i = 0; i < 4; i++) {
                    const target = page.locator('.nav-btn').nth(i);
                    await target.click();
                    assert.equal(await target.evaluate(el => getComputedStyle(el).outlineStyle), 'none');
                    assert.equal(await target.evaluate(el => getComputedStyle(el).webkitTapHighlightColor), 'rgba(0, 0, 0, 0)');
                    await page.evaluate(async () => {
                        const bar = document.querySelector('#dock-bar');
                        bar.getBoundingClientRect();
                        await Promise.all(bar.getAnimations({ subtree: true }).map(a => a.finished));
                    });
                    assert.equal(await page.evaluate(() => state.tab), i === 2 ? 1 : i);
                    assert.equal(await page.locator('.nav-btn.active[aria-pressed=true]').count(), 1);
                    assert.equal(await page.locator('#screen').evaluate(el => el.scrollWidth), width);
                    assert.ok(await page.locator('.nav-btn span').evaluateAll(labels =>
                        labels.every(el => el.scrollWidth <= el.clientWidth)));
                    assert.equal(await page.locator('.nav-btn use').count(), 4);
                    assert.ok(await page.locator('.nav-btn use').evaluateAll(icons =>
                        icons.every(el => el.getBBox().width > 0)));
                    if (i === 3) {
                        assert.equal(await page.locator('.archive-options svg circle').count(), 3);
                        await page.locator('.archive-options').click();
                        assert.ok(await page.locator('#arch-menu').isVisible());
                        await page.locator('.archive-options').click();
                        for (const scale of [1, 1.25]) {
                            const failures = await page.evaluate(scale => {
                                const issues = [];
                                const filters = document.querySelector('.archive-filters');
                                const labels = document.querySelectorAll('.archive-filters button, .arch-col-head');
                                if (!filters || !document.querySelector('.arch-col-head')) return ['missing controls'];
                                for (const el of labels) {
                                    el.style.fontSize = parseFloat(getComputedStyle(el).fontSize) * scale + 'px';
                                }
                                for (const el of labels) {
                                    const range = document.createRange();
                                    range.selectNodeContents(el);
                                    if (range.getClientRects().length !== 1 || el.scrollWidth > el.clientWidth)
                                        issues.push(el.textContent);
                                    el.style.removeProperty('font-size');
                                }
                                filters.scrollLeft = filters.scrollWidth;
                                if (filters.lastElementChild.getBoundingClientRect().right > filters.getBoundingClientRect().right + 1)
                                    issues.push('last filter unreachable');
                                filters.scrollLeft = 0;
                                return issues;
                            }, scale);
                            assert.deepEqual(failures, []);
                        }
                    }
                    if (i === 1) {
                        await page.locator('[onclick*="deletedView"]').first().click();
                        assert.equal(await page.locator('.mark-pill use').count(), 12);
                        const slider = page.locator('input[type=range]');
                        await slider.press('Home');
                        assert.equal(await page.evaluate(() => state.deletedOpacity), 10);
                        await slider.press('End');
                        assert.equal(await page.evaluate(() => state.deletedOpacity), 100);
                        await page.evaluate(() => goBack());
                    }
                }
                const bar = await page.locator('#dock-bar').boundingBox();
                await page.mouse.move(bar.x + bar.width - 36, bar.y + 30);
                await page.mouse.down();
                await page.mouse.move(bar.x + 20, bar.y + 30, { steps: 8 });
                await page.mouse.up();
                assert.equal(await page.evaluate(() => state.tab), 0);
                console.log(width, light ? 'light' : 'dark', 'OK');
            }
        }
        // Check release notes and search routes through the WebView bridge.
        await page.addInitScript(() => {
            window.TgyNative = {
                load: () => '{}',
                chrome: () => {},
                setFlag: () => {},
                open: destination => { window.testDestination = destination; },
            };
        });
        await page.reload();
        await page.evaluate(() => switchTab(0));
        const privacy = page.locator('#screen .privacy-btn:last-child');
        assert.equal((await privacy.innerText()).trim(), 'Политика конфиденциальности');
        await privacy.click();
        assert.equal(await page.evaluate(() => window.testDestination), 'privacy');
        for (const [selector, target] of [['.streak-entry','streaks'],['.quest-entry','quests'],['.panel-entry','design']]) {
            await page.locator(selector).click();
            assert.equal(await page.evaluate(() => window.testDestination), target);
            assert.ok(await page.locator(selector).evaluate(node => node.getAnimations().length > 0));
        }
        await page.evaluate(() => switchTab(1));
        const row = page.locator('[data-flag=keep_deleted]');
        const previous = await row.elementHandle();
        const checked = await row.getAttribute('aria-checked');
        await row.click();
        assert.notEqual(await row.getAttribute('aria-checked'), checked);
        assert.ok(await previous.evaluate(node => node.isConnected));
        await page.emulateMedia({ reducedMotion: 'reduce' });
        await page.evaluate(() => switchTab(0));
        assert.equal(await page.locator('.streak-entry').evaluate(node => node.getAnimations().length), 0);
        await page.locator('.m3-shortcut').click();
        assert.equal(await page.evaluate(() => window.testDestination), 'release');
        for (const [query, target] of [['данные и память','downloads'],['ускорение загрузки','downloads'],['входящие звонки','hub:buttons'],['нижняя панель','hub:tabs0'],['ttf','hub:font'],['натяжение','hub:hang'],['интенсивность снега','hub:density'],['политика конфиденциальности','privacy'],['СТРИК','streaks'],['размер панели','hub:panel']]) {
            await page.locator('#screen .bell-btn').click();
            await page.locator('#settings-search input').fill(query);
            await page.locator('.search-results button:visible').click();
            assert.equal(await page.evaluate(() => window.testDestination), target);
        }
        await page.locator('#screen .bell-btn').click();
        await page.locator('#settings-search input').fill('неизвестно123');
        assert.equal(await page.locator('.search-results button:visible').count(), 0);
        await page.evaluate(() => goBack());
        assert.equal(await page.locator('#settings-search').isVisible(), false);
        assert.deepEqual(errors, []);
    } finally {
        await browser.close();
    }
}
run().catch(error => { console.error(error); process.exitCode = 1; });
