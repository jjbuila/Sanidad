"""Usuarios sin archivos: con el sitio conectado a la plataforma Appscampo (datos/plataforma.json), el admin inicia sesión,
carga el paquete de acceso de la plataforma y publica los cambios directamente (PUT /api/<app>/paquete/acceso.json con la
clave de administración). La plataforma se simula aquí. Verifica: llave de publicación cifrada solo para cuentas privilegiadas,
control de cambios simultáneos (409) y que la App y el visor toman el paquete publicado."""
import os as _os, sys as _sys
_sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
from comun import CANAL
import os
BASE = os.environ.get('PRUEBAS_URL', 'http://127.0.0.1:8765').rstrip('/')
import sys, json, hashlib
sys.stdout.reconfigure(encoding='utf-8')
from playwright.sync_api import sync_playwright
ok = True
def check(n, c, x=''):
    global ok
    print(('OK   ' if c else 'FALLA') + ' ' + n + (' · ' + str(x) if x != '' else '')); ok = ok and bool(c)
API = 'https://plataforma.prueba/api'
APP = {'n': ''}   # se toma del formato del paquete de la página (polinizacion, cosecha, sanidad…)
CLAVE_ADMIN = 'clave-admin-de-prueba-123'
STORE = {}       # nombre -> bytes publicados
PUTS = []        # (nombre, base)
CORS = {'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Headers': '*', 'Access-Control-Allow-Methods': 'GET,PUT,OPTIONS'}
def api(route):
    req = route.request; ruta = req.url.split('/api/', 1)[1].split('?')[0]
    if req.method == 'OPTIONS':
        return route.fulfill(status=204, headers=CORS)
    j = lambda s, o: route.fulfill(status=s, body=json.dumps(o), headers={**CORS, 'Content-Type': 'application/json'})
    if ruta == APP['n'] + '/paquete':
        return j(200, {'ok': True}) if req.headers.get('x-admin-clave') == CLAVE_ADMIN else j(401, {'ok': False})
    if ruta.startswith(APP['n'] + '/paquete/'):
        n = ruta.rsplit('/', 1)[1]
        if req.method == 'GET':
            return route.fulfill(status=200, body=STORE[n], headers=CORS) if n in STORE else j(404, {'ok': False})
        if req.headers.get('x-admin-clave') != CLAVE_ADMIN:
            return j(401, {'ok': False})
        base = req.headers.get('x-base-sha256'); PUTS.append((n, base))
        if base == 'nuevo' and n in STORE or base and base != 'nuevo' and (n not in STORE or hashlib.sha256(STORE[n]).hexdigest() != base):
            return j(409, {'ok': False, 'conflicto': True})
        STORE[n] = req.post_data_buffer; return j(200, {'ok': True})
    return j(404, {'ok': False})
errores = []
with sync_playwright() as p:
    nav = p.chromium.launch(**CANAL, headless=True)
    ctx = nav.new_context(service_workers='block', viewport={'width': 1200, 'height': 900}, accept_downloads=True)
    ctx.route('https://api.github.com/**', lambda r: r.fulfill(status=404, body='{}'))
    ctx.route(API + '/**', api)
    ctx.route('**/datos/plataforma.json', lambda r: r.fulfill(status=200, body=json.dumps({'url': API, 'app': APP['n']}), content_type='application/json'))
    descargas = []
    ad = ctx.new_page(); ad.on('pageerror', lambda e: errores.append('admin: ' + str(e)[:200])); ad.on('dialog', lambda d: d.accept()); ad.on('download', lambda d: descargas.append(d.suggested_filename))
    ad.goto(BASE + '/admin.html'); ad.wait_for_function("typeof entradaUsuario==='function'", timeout=20000)
    APP['n'] = ad.evaluate("FORMATO.split('-')[0]")
    # Paquete inicial (el del sitio, sin llaves de publicación): super administrador jefe, administrador admin1 y operarios
    paquete = ad.evaluate("""async()=>{const dkRaw=rnd(32),dk=await llaveDatos(dkRaw);const U=[];
      for(const [u,n,r] of [['jefe','Jefe Total','superadmin'],['admin1','Ana Admin','admin'],['op1','Pedro Pérez','operario'],['op2','Luis Gómez','operario']])
        U.push(await entradaUsuario(dk,dkRaw,u,n,r,'Clave1234',{labores:typeof LABOR_APP!=='undefined'?[LABOR_APP]:[]}));
      return {formato:FORMATO,id:'prueba-'+Date.now(),creado:new Date().toISOString(),repo:{owner:'x',repo:'y',rama:'main'},kdf:{alg:'PBKDF2-SHA256',iter:ITER},
        token:await cifrar(dk,enc.encode('github_pat_prueba')),carto:{archivo:'carto.enc',version:'v1'},usuarios:U};}""")
    ctx.route('**/datos/acceso.json*', lambda r: r.fulfill(status=200, body=json.dumps(paquete), content_type='application/json'))
    ad.reload(); ad.wait_for_function("ED.plat&&ED.plat.app===FORMATO.split('-')[0]", timeout=20000)
    check('Sitio conectado: entra directo a «Usuarios y configuración», sin pedir archivo',
          ad.inner_text('#tabs button.on') == 'Usuarios y configuración' and not ad.is_visible('#eArchivo') and 'sin archivos' in ad.inner_text('#eAbrirTxt'), ad.inner_text('#tabs button.on'))
    # 1) Super administrador sin llave: la escribe una sola vez
    ad.fill('#eUser', 'jefe'); ad.fill('#eClave', 'Clave1234'); ad.click('#eAbrir'); ad.wait_for_selector('#ePanel:not([hidden])', timeout=60000)
    check('Carga los usuarios del sitio (primera vez) y pide la clave de administración', ad.evaluate('ED.fuente') == 'sitio' and ad.is_visible('#ePubClaveFila') and ad.inner_text('#eGuardar') == 'GUARDAR Y PUBLICAR')
    ad.fill('#ePubClave', 'otra'); ad.click('#ePubProbar'); ad.wait_for_function("document.querySelector('#ePubMsg').textContent.includes('❌')")
    check('Rechaza una clave de administración incorrecta', not ad.evaluate('ED.claveAdmin'))
    ad.fill('#ePubClave', CLAVE_ADMIN); ad.click('#ePubProbar'); ad.wait_for_function('!!ED.claveAdmin')
    check('Acepta la clave correcta', not ad.is_visible('#ePubClaveFila') and '🔑' in ad.inner_text('#ePubTxt'))
    check('Cuenta privilegiada sin llave marcada', any('admin1' in r and 'SIN LLAVE' in r for r in ad.evaluate("[...document.querySelectorAll('#eLista tr')].map(t=>t.innerText)")))
    # Nuevo administrador y nuevo operario
    for u, n, rol in [('adm2', 'Andrés Dos', 'admin'), ('op9', 'Operario Nueve', 'operario')]:
        ad.click('#eAgregar'); ad.fill('#fU', u); ad.fill('#fNombre', n); ad.select_option('#fRol', rol); ad.fill('#fClave', 'Nueva4567')
        ad.evaluate("()=>{const l=document.querySelector('input[name=fLab]');if(l&&!document.querySelector('input[name=fLab]:checked'))l.checked=true;}"); ad.click('#fOk')
    ad.click('#eGuardar'); ad.wait_for_selector('#eOk:not([hidden])', timeout=60000)
    pub = json.loads(STORE.get('acceso.json', b'{}'))
    us = {x['u']: x for x in pub.get('usuarios', [])}
    check('Publicado directo en la plataforma (sin descargas)', 'publicados en la plataforma' in ad.inner_text('#eOk') and not descargas and PUTS[-1] == ('acceso.json', 'nuevo'), (PUTS, descargas))
    check('Usuarios nuevos publicados', 'adm2' in us and 'op9' in us, sorted(us))
    check('Llave de publicación: el super (su propia contraseña) y el nuevo administrador; nunca operarios',
          'adm' in us['jefe'] and 'adm' in us['adm2'] and 'adm' not in us['op9'] and 'adm' not in us['op1'] and 'adm' not in us['admin1'])
    check('La clave de administración no queda en claro en el paquete', CLAVE_ADMIN not in STORE['acceso.json'].decode())
    # 2) El nuevo administrador ingresa: la llave se abre con su contraseña
    ad.reload(); ad.wait_for_function('ED.plat', timeout=20000)
    ad.fill('#eUser', 'adm2'); ad.fill('#eClave', 'Nueva4567'); ad.click('#eAbrir'); ad.wait_for_selector('#ePanel:not([hidden])', timeout=60000)
    check('Administrador con llave: carga de la plataforma y puede publicar sin escribir claves',
          ad.evaluate('ED.fuente') == 'plataforma' and ad.evaluate('ED.claveAdmin') == CLAVE_ADMIN and not ad.is_visible('#ePubClaveFila'))
    ad.click('[data-sus="op9"]')
    # Otro administrador publica entretanto: no se pisan sus cambios
    otro = json.loads(STORE['acceso.json']); otro['modificado'] = 'otro-admin'; STORE['acceso.json'] = json.dumps(otro).encode()
    ad.click('#eGuardar'); ad.wait_for_function("document.querySelector('#eMsg').textContent.length>0", timeout=60000)
    check('Cambios simultáneos: avisa y no publica', 'Otro administrador' in ad.inner_text('#eMsg') and json.loads(STORE['acceso.json'])['modificado'] == 'otro-admin', ad.inner_text('#eMsg'))
    ad.click('#eAbrir'); ad.wait_for_function("ED.base&&ED.base!=='nuevo'&&ED.cambios.size===0", timeout=60000)
    ad.click('[data-sus="op9"]'); ad.click('#eGuardar'); ad.wait_for_selector('#eOk:not([hidden])', timeout=60000)
    us = {x['u']: x for x in json.loads(STORE['acceso.json'])['usuarios']}
    check('Tras volver a ingresar, publica sobre la versión del otro administrador',
          'SUSPENDIDO' in ad.inner_text('#eLista') and json.loads(STORE['acceso.json'])['modificado'] != 'otro-admin' and PUTS[-1][1] not in (None, 'nuevo'), PUTS[-1])
    # 3) El super quita el rol de administrador a adm2: pierde la llave
    ad.reload(); ad.wait_for_function('ED.plat', timeout=20000)
    ad.fill('#eUser', 'jefe'); ad.fill('#eClave', 'Clave1234'); ad.click('#eAbrir'); ad.wait_for_selector('#ePanel:not([hidden])', timeout=60000)
    check('El super ya trae su llave guardada', ad.evaluate('ED.claveAdmin') == CLAVE_ADMIN and ad.evaluate('ED.admPropia'))
    ad.click('[data-ed="adm2"]'); ad.select_option('#fRol', 'operario'); ad.click('#fOk'); ad.click('#eGuardar'); ad.wait_for_selector('#eOk:not([hidden])', timeout=60000)
    us = {x['u']: x for x in json.loads(STORE['acceso.json'])['usuarios']}
    check('Al dejar de ser administrador pierde la llave', 'adm' not in us['adm2'] and 'adm' in us['jefe'])
    # 4) La App y el visor toman el paquete publicado (no el del sitio)
    pg = ctx.new_page(); pg.on('pageerror', lambda e: errores.append('app: ' + str(e)[:200])); pg.on('dialog', lambda d: d.dismiss())
    pg.goto(BASE + '/index.html'); pg.wait_for_function("typeof ingresar==='function'&&ACCESO&&ACCESO.usuarios", timeout=40000)
    r = pg.evaluate("""async()=>{const o={n:ACCESO.usuarios.length};
      for(const [u,c] of [['op9','Nueva4567'],['adm2','Nueva4567'],['op1','Clave1234']]){try{await ingresar(u,c);o[u]={ok:true,rol:SES.rol};}catch(e){o[u]={ok:false,err:e.message};}}
      return o;}""")
    check('App: usa el paquete de la plataforma', r['n'] == 6 and r['adm2']['ok'] and r['adm2']['rol'] == 'operario' and r['op1']['ok'], r)
    check('App: el usuario suspendido desde el admin no ingresa', not r['op9']['ok'] and 'suspendido' in r['op9']['err'], r['op9'])
    vs = ctx.new_page(); vs.on('pageerror', lambda e: errores.append('visor: ' + str(e)[:200]))
    vs.goto(BASE + '/visor.html'); vs.wait_for_function("typeof ACCESO!=='undefined'&&ACCESO&&ACCESO.usuarios", timeout=40000)
    check('Visor: usa el paquete de la plataforma', vs.evaluate('ACCESO.usuarios.length') == 6 and vs.evaluate("ACCESO.usuarios.some(x=>x.u==='adm2')"))
    check('Sin errores de JavaScript', not errores, errores[:3])
    nav.close()
print('\nRESULTADO:', 'TODO OK' if ok else 'HAY FALLAS'); sys.exit(0 if ok else 1)
