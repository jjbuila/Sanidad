"""La guía «Registro con la pantalla bloqueada» no insiste cuando todo está habilitado:
sale sola solo si la batería está restringida (máx. una vez cada 3 días) y en Xiaomi una sola vez; desde el menú siempre abre."""
import os as _os, sys as _sys
_sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
from comun import CANAL
import sys, time
sys.stdout.reconfigure(encoding='utf-8')
from playwright.sync_api import sync_playwright
ok = True
def check(n, c, x=''):
    global ok
    print(('OK   ' if c else 'FALLA') + ' ' + n + (' · ' + str(x) if x != '' else '')); ok = ok and bool(c)
UA = sys.argv[1] if len(sys.argv) > 1 else 'SanidadVegetalAPK/1 v1.0.20'
STUB = """
window.__en={sinRestriccion:true,fabricante:'samsung',modelo:'A15',android:34,activo:true};
const L=()=>Promise.resolve({display:'granted'});
window.Capacitor={isNativePlatform:()=>true,isPluginAvailable:n=>n==='Energia',Plugins:{
  Energia:{estado:async()=>Object.assign({},__en),solicitarSinRestriccion:L,abrirInicioAutomatico:L,abrirAhorroBateria:L,abrirAjustesApp:L,mantenerActivo:L},
  LocalNotifications:new Proxy({},{get:(o,k)=>k==='then'?undefined:L}),BackgroundGeolocation:new Proxy({},{get:(o,k)=>k==='then'?undefined:L})}};
"""
with sync_playwright() as p:
    nav = p.chromium.launch(**CANAL, headless=True)
    ctx = nav.new_context(service_workers='block', user_agent='Mozilla/5.0 (Linux; Android 14) Chrome/130 Mobile ' + UA)
    ctx.add_init_script(STUB)
    ctx.route('https://api.github.com/**', lambda r: r.fulfill(status=404, body='{}'))
    pg = ctx.new_page(); errs = []; pg.on('pageerror', lambda e: errs.append(str(e)[:200]))
    pg.goto('http://127.0.0.1:8765/index.html'); pg.wait_for_function("typeof revisarSegundoPlano==='function'&&typeof S!=='undefined'&&S.cfg", timeout=30000); time.sleep(2)
    pg.evaluate("window.__hojas=[];const _ah=abrirHoja;abrirHoja=function(t){__hojas.push(t);return _ah.apply(this,arguments);}")
    abre = """async(o)=>{Object.assign(__en,o.en||{});if(o.reloj)localStorage.setItem('guiaSegPlano',JSON.stringify(o.reloj));
      __hojas=[];await revisarSegundoPlano(!!o.forzar);await new Promise(r=>setTimeout(r,200));try{cerrarHoja();}catch(e){}
      return __hojas.includes('Registro con la pantalla bloqueada');}"""
    pg.evaluate("localStorage.removeItem('guiaSegPlano');S.cfg.miuiOk=0")
    check('Todo habilitado (Samsung): no sale sola', not pg.evaluate(abre, {}))
    check('Todo habilitado: desde el menú sí abre', pg.evaluate(abre, {'forzar': True}))
    check('Batería restringida: sale sola', pg.evaluate(abre, {'en': {'sinRestriccion': False}}))
    check('…y no vuelve a salir en la siguiente jornada', not pg.evaluate(abre, {}))
    check('…pero sí a los 3 días si sigue restringida', pg.evaluate(abre, {'reloj': {'bat': 1}}))
    pg.evaluate("localStorage.removeItem('guiaSegPlano')")
    check('Xiaomi con todo habilitado: sale una sola vez', pg.evaluate(abre, {'en': {'sinRestriccion': True, 'fabricante': 'Xiaomi', 'modelo': 'Redmi Note 13'}}))
    check('Xiaomi: no vuelve a salir aunque la hayan cerrado con la X', not pg.evaluate(abre, {}) and not pg.evaluate(abre, {}))
    check('Sin errores de JavaScript', not errs, errs)
print('RESULTADO: ' + ('TODO OK' if ok else 'HAY FALLAS'))
