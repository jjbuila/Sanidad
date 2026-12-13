"""Vigilancia de la jornada (APK simulada): con jornada activa se pide vigilar a la APK; un supervisor que desbloquea la suspende;
tomar foto no cuenta como salida; el archivo de la jornada lleva el resumen (salidas, minutos fuera, rechazos) que llega a Azure."""
import os as _os, sys as _sys
_sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
from comun import CANAL
import sys, time, json
sys.stdout.reconfigure(encoding='utf-8')
from playwright.sync_api import sync_playwright
ok = True
def check(n, c, x=''):
    global ok
    print(('OK   ' if c else 'FALLA') + ' ' + n + (' · ' + str(x) if x != '' else '')); ok = ok and bool(c)
UA = sys.argv[1] if len(sys.argv) > 1 else 'SanidadVegetalAPK/1 v1.0.20'
src = open(_os.path.join(_os.path.dirname(_os.path.abspath(__file__)), 'prueba_envio_obligatorio.py'), encoding='utf-8').read()
exec(src[src.index('STUB = """'):src.index('errores = []')])  # STUB y DAZ_ON del mismo simulador
STUB = STUB.replace("fijar:async o=>", """vigilar:async o=>{__env.llam.push(['vigilar',o.id]);},propia:async()=>{__env.llam.push(['propia']);},
    vigilancias:async()=>({items:__env.vig||{}}),fijar:async o=>""", 1)
with sync_playwright() as p:
    nav = p.chromium.launch(**CANAL, headless=True)
    ctx = nav.new_context(service_workers='block', viewport={'width': 412, 'height': 900}, user_agent='Mozilla/5.0 (Linux; Android 14) Chrome/130 Mobile ' + UA)
    ctx.add_init_script(STUB)
    for u in ['https://api.github.com/**', 'https://plataforma.prueba/**', 'https://func-appscampo-*.azurewebsites.net/**']:
        ctx.route(u, lambda r: r.fulfill(status=404, body='{}'))
    pg = ctx.new_page(); errs = []; pg.on('pageerror', lambda e: errs.append(str(e)[:200])); pg.on('dialog', lambda d: d.accept())
    pg.goto('http://127.0.0.1:8765/index.html'); pg.wait_for_function("typeof vigTick==='function'&&typeof S!=='undefined'", timeout=30000); time.sleep(2)
    pg.evaluate("document.querySelector('#login').hidden=true;SES={u:'op1',nombre:'Operario Uno',rol:'operario'};" + DAZ_ON)
    time.sleep(2.5)
    jid = pg.evaluate("async()=>{await iniciarJornada([{lote:'IT01'}],'Operario Uno');return S.jornada.id;}")
    time.sleep(3.6)
    v = pg.evaluate("__env.llam.filter(x=>x[0]==='vigilar').map(x=>x[1])")
    check('Al iniciar la jornada se pide a la APK vigilarla', jid in v, v)
    if pg.evaluate("typeof MODO!=='undefined'"):
        pg.evaluate("MODO.libre=true"); time.sleep(3.4)
        v = pg.evaluate("__env.llam.filter(x=>x[0]==='vigilar').map(x=>x[1])")
        check('Si un supervisor desbloquea la App, la vigilancia se suspende', v[-1] == '', v)
        pg.evaluate("MODO.libre=false"); time.sleep(3.4)
        check('Al volver a modo jornada, se reanuda', pg.evaluate("__env.llam.filter(x=>x[0]==='vigilar').map(x=>x[1]).pop()") == jid)
    r = pg.evaluate("()=>{const n=__env.llam.filter(x=>x[0]==='propia').length;const i=document.querySelector('#inFoto');i.addEventListener('click',e=>e.preventDefault(),{once:true});i.click();return __env.llam.filter(x=>x[0]==='propia').length-n;}")
    check('Tomar una foto (abre la cámara) no cuenta como salida de la App', r == 1, r)
    pg.evaluate(f"__env.vig={{'{jid}':{{salidas:3,seg_fuera:425,alertas:2,pedidos_fijar:4,rechazos_fijar:2,t:Date.now()}}}}")
    pg.evaluate("""async()=>{await finalizarJornada(/PolinizacionAPK/.test(navigator.userAgent)?{sinConfirmar:true}:'volumen');
      for(let i=0;i<40&&!__env.llam.some(x=>x[0]==='cerrar');i++)await new Promise(r=>setTimeout(r,250));}""")
    time.sleep(3.5)
    geo = pg.evaluate(f"""()=>{{const k=Object.keys(__env.arch).find(k=>k.startsWith('{jid}|'));const ks=Object.keys(__env.arch).filter(k=>k.startsWith('{jid}|'));
      for(const k of ks){{try{{const d=JSON.parse(__env.arch[k]);if(d.jornada)return d.jornada;}}catch(e){{}}}}return null;}}""")
    vg = (geo or {}).get('vigilancia')
    check('El archivo de la jornada lleva el resumen de vigilancia', vg is not None, geo and list(geo.keys())[:12])
    check('Resumen: salidas, minutos fuera, alertas y rechazos de fijar', vg == {'salidas_app': 3, 'min_fuera_app': 7.1, 'alertas_fuera': 2, 'pedidos_fijar': 4, 'rechazos_fijar': 2}, vg)
    time.sleep(3.4)
    check('Al terminar la jornada la vigilancia se apaga', pg.evaluate("__env.llam.filter(x=>x[0]==='vigilar').map(x=>x[1]).pop()") == '')
    check('Sin errores de JavaScript', not errs, errs)
print('RESULTADO: ' + ('TODO OK' if ok else 'HAY FALLAS'))
