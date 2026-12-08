const { chromium } = require('C:/Desarrollo/Proyectos/mi-clima/node_modules/playwright');
const dir = process.argv[2];
(async () => {
  const b = await chromium.launch({ channel: 'chrome' });
  const c = await b.newContext({ viewport: { width: 360, height: 640 }, deviceScaleFactor: 3, hasTouch: true, isMobile: true, serviceWorkers: 'block' });
  await c.addInitScript(() => { try { localStorage.setItem('ayudaaliniciar', 'true'); localStorage.setItem('record', '14'); localStorage.setItem('conaudio', 'true'); } catch (e) {} });
  const p = await c.newPage();
  await p.goto('http://localhost:8765/');
  await p.waitForTimeout(4000);
  await p.screenshot({ path: dir + '/c-inicio.png' });           // diálogo «Cómo se juega»
  await p.evaluate(() => { Modal.hide(); juego.enDialogo = 0; });
  const estado = async (n, sec, est, lit) => p.evaluate(([n, sec, est, lit]) => {
    if (juego._tApagado) { clearTimeout(juego._tApagado); juego._tApagado = null; }
    juego.numCuadrantes = n; juego.numCuadrantesProx = n; juego.Secuencia = sec; juego.Indice = 0; juego.estado = est; juego.draw(lit);
  }, [n, sec, est, lit]);
  await estado(4, [3, 0, 1, 2, 3], 'mostrando', 3); await p.waitForTimeout(200);
  await p.screenshot({ path: dir + '/c-observa.png' });
  await estado(4, [3, 0, 1, 2, 3, 1, 0], 'turno', 1); await p.evaluate(() => { juego.Indice = 3; juego.draw(1); }); await p.waitForTimeout(200);
  await p.screenshot({ path: dir + '/c-turno4.png' });
  await estado(8, [1, 5, 2, 7, 0, 3, 6, 4, 2], 'turno', 6); await p.waitForTimeout(200);
  await p.screenshot({ path: dir + '/c-turno8.png' });
  await estado(4, [3, 0, 1, 2, 3], 'turno', -1);
  await p.evaluate(() => juego.mostrarConfiguracion()); await p.waitForTimeout(400);
  await p.screenshot({ path: dir + '/c-config.png' });
  await p.evaluate(() => { Modal.hide(); juego.estado = 'fin'; juego.mostrarFin(15, true); }); await p.waitForTimeout(400);
  await p.screenshot({ path: dir + '/c-fin.png' });
  await b.close();
})().catch(e => { console.error(e); process.exit(1); });
