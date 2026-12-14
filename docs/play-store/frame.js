// Frames the app renders (app/build/screenshots/store_*.png) into 1080x1920 store images.
// Run: NODE_PATH=$(npm root -g) node docs/play-store/frame.js
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
const dataUri = (f, type) => `data:${type};base64,` + fs.readFileSync(f).toString('base64');
const root = path.resolve(__dirname, '../..');
const font = dataUri(root + '/app/src/main/res/font/serif_semibold.ttf', 'font/ttf');
const shots = [
  ['store_1_upcoming', 'light', 'Quiet from candle lighting to havdalah', 'Every week, automatically, named after the parsha.'],
  ['store_2_during_dark', 'dark', 'Back by itself after Shabbat', 'Your alarm still works. Anyone who calls twice gets through.'],
  ['store_3_customs', 'light', "Your community's times", 'Candle lighting, havdalah opinion, early Shabbat and Yom Tov.'],
  ['store_4_cities', 'light', 'Your location, or a city', 'Times are worked out on your phone, even offline.'],
  ['store_5_about_dark', 'dark', 'Private by design', 'No internet access. Nothing ever leaves your phone.'],
];
const themes = {
  light: { bg: 'linear-gradient(160deg,#FFF6E3 0%,#FCE7BF 55%,#F3E3F2 100%)', title: '#3B1F4F', sub: '#6A4A72', bezel: '#2B1A33' },
  dark: { bg: 'linear-gradient(160deg,#1B1F3A 0%,#2C2650 55%,#3A2A3F 100%)', title: '#FFF1D6', sub: '#E8C27A', bezel: '#05060F' },
};
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
  for (const [name, theme, title, sub] of shots) {
    const t = themes[theme];
    const img = dataUri(root + '/app/build/screenshots/' + name + '.png', 'image/png');
    await page.setContent(`<html><head><style>
      @font-face { font-family: Serif; src: url('${font}'); }
      body { margin:0; width:1080px; height:1920px; overflow:hidden; background:${t.bg}; font-family:'Roboto','DejaVu Sans',sans-serif; }
      .cap { position:absolute; top:110px; left:80px; right:80px; text-align:center; }
      h1 { font-family:Serif; font-weight:600; font-size:76px; line-height:1.1; margin:0; color:${t.title}; }
      p { font-size:36px; margin:28px 0 0; color:${t.sub}; line-height:1.35; }
      .phone { position:absolute; top:520px; left:110px; width:860px; height:1600px; border-radius:72px;
               background:${t.bezel}; padding:22px; box-sizing:border-box; box-shadow:0 30px 80px rgba(20,10,40,.35); }
      .screen { width:100%; height:100%; border-radius:52px; overflow:hidden; background:#000; }
      .screen img { width:100%; display:block; }
    </style></head><body>
      <div class="cap"><h1>${title}</h1><p>${sub}</p></div>
      <div class="phone"><div class="screen"><img src="${img}"></div></div>
    </body></html>`, { waitUntil: 'load' });
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: path.join(__dirname, 'screenshots', name.replace('store_', '') + '.png') });
  }
  await browser.close();
})();
