const { chromium } = require('C:/Desarrollo/Proyectos/mi-clima/node_modules/playwright');
const fs = require('fs'), path = require('path');
const dir = process.argv[2];
const laminas = [
  ['c-observa', 'Memoriza la secuencia', 'Los colores se encienden uno a uno'],
  ['c-turno4',  'Repítela sin fallar',   'Toca los colores en el mismo orden'],
  ['c-turno8',  'De 3 a 8 colores',      'Tú eliges la dificultad'],
  ['c-fin',     'Bate tu récord',        'Cada nivel añade un color más'],
  ['c-inicio',  'Se aprende en segundos', 'Sin registro y sin conexión'],
];
const html = (img, t, s) => `<!doctype html><html><body style="margin:0;width:1080px;height:1920px;overflow:hidden;
  background:radial-gradient(circle 1500px at 540px 1150px,#1259c9 0%,#0a357f 45%,#071a3d 100%);
  font-family:'Segoe UI',Roboto,Arial,sans-serif;color:#fff;text-align:center">
  <div style="padding-top:112px;font-size:88px;font-weight:800;letter-spacing:-2px;line-height:1">${t}</div>
  <div style="margin-top:30px;font-size:42px;color:#cfe0ff">${s}</div>
  <div style="margin:0 auto;margin-top:38px;display:flex;gap:26px;justify-content:center">
    ${['#338833','#FF3333','#FFFF77','#7777FF'].map(c => `<span style="width:26px;height:26px;border-radius:50%;background:${c}"></span>`).join('')}
  </div>
  <img src="data:image/png;base64,${fs.readFileSync(path.join(dir, img + '.png')).toString('base64')}"
    style="position:absolute;left:138px;top:420px;width:780px;height:1387px;border-radius:54px;border:12px solid #0b1f47;
    box-shadow:0 30px 70px rgba(2,10,28,.65),0 0 0 2px rgba(207,224,255,.18)">
</body></html>`;
(async () => {
  const b = await chromium.launch({ channel: 'chrome' });
  const p = await (await b.newContext({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 })).newPage();
  let i = 1;
  for (const [img, t, s] of laminas) {
    await p.setContent(html(img, t, s)); await p.waitForTimeout(300);
    await p.screenshot({ path: path.join(dir, 'final', (i++) + '.png'), omitBackground: false });
  }
  await b.close();
})().catch(e => { console.error(e); process.exit(1); });
