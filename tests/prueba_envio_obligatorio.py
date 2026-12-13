"""Envío obligatorio a Azure (APK con el complemento «Envio», simulado):
al finalizar la jornada, los archivos quedan en la bandeja nativa aunque no haya internet (sin turnos ni pausas);
la App queda fijada con la pantalla de envío; Atrás muestra «Todavía no puede salir»; cuando la APK confirma,
la jornada queda sincronizada y la App se libera; los archivos grandes van por partes; una jornada «en bandeja»
que la APK perdió se vuelve a armar; sin el complemento todo sigue como antes."""
import os as _os, sys as _sys
_sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
from comun import CANAL
import sys, time, re
sys.stdout.reconfigure(encoding='utf-8')
from playwright.sync_api import sync_playwright
ok = True
def check(n, c, x=''):
    global ok
    print(('OK   ' if c else 'FALLA') + ' ' + n + (' · ' + str(x) if x != '' else '')); ok = ok and bool(c)

UA_APK = sys.argv[1] if len(sys.argv) > 1 else 'SanidadVegetalAPK/1 v1.0.20'
STUB = """
window.__env={llam:[],arch:{},cbs:{},est:{pendientes:[],enviados:[],rechazados:[],red:'sin',tarde:true,proximo:Date.now()+25000,intentosHoy:3,ultimoIntento:Date.now(),servicio:true,ultimoError:''}};
const cp=()=>JSON.parse(JSON.stringify(__env.est));
const L=n=>(...a)=>Promise.resolve({abierto:true,display:'granted'});
const P=new Proxy({},{get:(o,k)=>k==='then'?undefined:L(String(k))});
window.Capacitor={isNativePlatform:()=>true,isPluginAvailable:n=>n==='Envio',Plugins:{
  Envio:{configurar:async o=>{__env.llam.push(['configurar',o.app,!!o.clave]);return cp();},
    agregar:async o=>{__env.llam.push(['agregar',o.ruta,o.parte,o.orden]);const k=o.id+'|'+o.orden;__env.arch[k]=(o.parte?(__env.arch[k]||''):'')+(o.b64!=null?o.b64:o.texto);},
    cerrar:async o=>{__env.llam.push(['cerrar',o.id]);__env.est.pendientes.push({id:o.id,mensaje:o.mensaje,archivos:2,enviados:0,bytes:2048,bytesEnviados:0,creado:Date.now()});return cp();},
    estado:async()=>cp(),
    confirmar:async o=>{__env.llam.push(['confirmar',o.ids]);__env.est.enviados=__env.est.enviados.filter(x=>!o.ids.includes(x));__env.est.rechazados=__env.est.rechazados.filter(x=>!o.ids.includes(x.id));return cp();},
    enviarAhora:async()=>{__env.llam.push(['ahora']);return cp();},
    abrirRed:async o=>{__env.llam.push(['red',o.tipo]);return {abierto:true};},
    fijar:async o=>{__env.llam.push(['fijar',o.on]);return {fijada:o.on};},
    addListener:async(n,cb)=>{__env.cbs[n]=cb;return {remove:async()=>{}};}},
  Energia:{estado:async()=>({sinRestriccion:true,fabricante:'Xiaomi',modelo:'Redmi',android:34,activo:true}),solicitarSinRestriccion:L(),abrirInicioAutomatico:L(),abrirAhorroBateria:L(),abrirAjustesApp:L(),mantenerActivo:L()},
  BackgroundGeolocation:new Proxy({},{get:(o,k)=>k==='then'?undefined:L()}),
  LocalNotifications:new Proxy({checkPermissions:async()=>({display:'granted'})},{get:(o,k)=>k in o?o[k]:k==='then'?undefined:L()}),
  TextToSpeech:P}};
"""
DAZ_ON = "DAZ.on=true;DAZ.url='https://plataforma.prueba/api';DAZ.app='app';DAZ.clave='clave-prueba';"
errores = []
with sync_playwright() as p:
    nav = p.chromium.launch(**CANAL, headless=True)
    ctx = nav.new_context(service_workers='block', viewport={'width': 412, 'height': 900},
                          user_agent='Mozilla/5.0 (Linux; Android 14) Chrome/130 Mobile ' + UA_APK)
    ctx.add_init_script(STUB)
    for u in ['https://api.github.com/**', 'https://plataforma.prueba/**', 'https://func-appscampo-*.azurewebsites.net/**']:
        ctx.route(u, lambda r: r.fulfill(status=404, body='{}'))
    pg = ctx.new_page(); pg.on('pageerror', lambda e: errores.append(str(e)[:200])); pg.on('dialog', lambda d: d.accept())
    pg.goto('http://127.0.0.1:8765/index.html'); pg.wait_for_function("typeof sincronizar==='function'&&typeof envioIniciar==='function'&&typeof S!=='undefined'", timeout=30000); time.sleep(2)
    pg.evaluate("document.querySelector('#login').hidden=true;SES={u:'op1',nombre:'Operario Uno',rol:'operario'};" + DAZ_ON)
    time.sleep(2.5)  # envioIniciar espera a DAZ.on
    r = pg.evaluate("({listo:ENV.listo,cfg:__env.llam.find(x=>x[0]==='configurar'),oy:Object.keys(__env.cbs)})")
    check('Con sesión en Azure se configura la bandeja con la clave de la App', r['listo'] and r['cfg'] and r['cfg'][2], r)
    check('Escucha los avisos de la APK (envío y salida)', 'envio' in r['oy'] and 'salida' in r['oy'], r['oy'])

    # Jornada sin internet: al finalizar va a la bandeja de todas formas
    ctx.set_offline(True)
    r = pg.evaluate("""async()=>{await iniciarJornada([{lote:'IT01'}],'Operario Uno');await new Promise(r=>setTimeout(r,500));const id=S.jornada.id;
      await finalizarJornada(/PolinizacionAPK/.test(navigator.userAgent)?{sinConfirmar:true}:'volumen');
      for(let i=0;i<40&&!__env.llam.some(x=>x[0]==='cerrar');i++)await new Promise(r=>setTimeout(r,250));
      await new Promise(r=>setTimeout(r,600));
      const j=await dbGet('jornadas',id);return {id,sync:j.sync,ag:__env.llam.filter(x=>x[0]==='agregar'),ce:__env.llam.filter(x=>x[0]==='cerrar').map(x=>x[1]),
        capa:!!document.querySelector('#envioCapa'),txt:(document.querySelector('#envioCapa')||{}).innerText||'',fij:__env.llam.filter(x=>x[0]==='fijar').map(x=>x[1])};}""")
    jid = r['id']
    check('Sin internet, la jornada finalizada queda en la bandeja (sin esperar turno ni red)', r['ce'] == [jid] and r['sync'] == 'bandeja', r)
    rutas = [a[1] for a in r['ag']]
    check('Se guarda el archivo de la jornada (.geojson) con su ruta', any(x.endswith(jid + '.geojson') for x in rutas), rutas)
    check('La jornada va de última (fotos primero, como el envío directo)', rutas and rutas[-1].endswith('.geojson'), rutas)
    check('Pantalla de envío visible', r['capa'] and 'por enviar' in r['txt'] and 'Puede bloquear la pantalla' in r['txt'], r['txt'][:160])
    check('Explica el modo de la tarde (cada 30 s)', 'cada 30 segundos' in r['txt'])
    check('La App queda fijada', True in r['fij'], r['fij'])
    ctx.set_offline(False)

    # No se vuelve a armar mientras está en la bandeja
    r = pg.evaluate("async()=>{const n=__env.llam.filter(x=>x[0]==='cerrar').length;await sincronizar(false);await new Promise(r=>setTimeout(r,400));return {n0:n,n1:__env.llam.filter(x=>x[0]==='cerrar').length,l:(await jornadasPorSincronizar()).length};}")
    check('Una jornada en la bandeja no se vuelve a enviar', r['n0'] == r['n1'] and r['l'] == 0, r)

    # Resumen de la jornada del día en la pantalla de envío
    r = pg.evaluate("""async()=>{ENV.oculta=0;envioPintar();await new Promise(r=>setTimeout(r,600));const c=document.querySelector('#envioCapa');
      return {txt:c?c.innerText:'',play:!!(c&&c.querySelector('[data-play]'))};}""")
    check('La pantalla de envío muestra la jornada del día (horas, duración, registros, km, ha, palmas)',
          all(k in r['txt'] for k in ['Inicio – fin', 'Duración', 'Registros', 'Km recorridos', 'Ha recorridas', 'Palmas visitadas']), r['txt'][:300])
    check('Y permite ver el recorrido de la jornada', r['play'])
    r = pg.evaluate("""async()=>{let llamado=null;const o=window.abrirPlay;window.abrirPlay=id=>{llamado=id;};document.querySelector('[data-play]').click();
      await new Promise(r=>setTimeout(r,200));window.abrirPlay=o;return {llamado,capa:!!document.querySelector('#envioCapa'),banda:!!document.querySelector('#envioBanda')};}""")
    check('«Ver el recorrido» abre el recorrido de esa jornada (la franja sigue avisando)', r['llamado'] == jid and not r['capa'] and r['banda'], r)
    r = pg.evaluate("""async()=>{__env.est.fijada=false;ENV.oculta=0;await envioRevisar();const t=document.querySelector('#envioCapa').innerText;__env.est.fijada=true;await envioRevisar();return t;}""")
    check('Si la App no quedó fijada, lo avisa y explica cómo activarlo', 'no quedó fijada' in r and 'Fijar aplicaciones' in r, r[:120])

    # WiFi apagado: botón para activarlo desde la misma pantalla (solo activar: con WiFi encendido no hay botón)
    r = pg.evaluate("""async()=>{const v=[];const ver=async(red,wifiOn)=>{__env.est.red=red;__env.est.wifiOn=wifiOn;ENV.oculta=0;await envioRevisar();
        const c=document.querySelector('#envioCapa');const w=c.querySelector('#envioWifi');return {w:w?w.innerText:'',datos:!!c.querySelector('#envioDatos')};};
      const a=await ver('sin',false);document.querySelector('#envioWifi').click();await new Promise(r=>setTimeout(r,150));
      const b=await ver('datos',false),c=await ver('sin',true),d=await ver('wifi',true);__env.est.wifiOn=undefined;
      return {a,b,c,d,llam:__env.llam.filter(x=>x[0]==='red').map(x=>x[1])};}""")
    check('WiFi apagado y sin red: botón «Activar WiFi»', 'Activar WiFi' in r['a']['w'] and not r['a']['datos'], r['a'])
    check('El botón abre el panel de WiFi de Android', r['llam'] == ['wifi'], r['llam'])
    check('WiFi apagado con datos móviles: también ofrece activarlo', 'Activar WiFi' in r['b']['w'], r['b'])
    check('WiFi encendido (con o sin red): no hay botón (no se puede apagar desde la App)', r['c']['w'] == '' and r['d']['w'] == '', r)

    # Atrás con datos pendientes
    r = pg.evaluate("async()=>{ENV.oculta=Date.now()+60000;envioPintar();const antes=!!document.querySelector('#envioCapa');__env.cbs.salida();await new Promise(r=>setTimeout(r,200));const c=document.querySelector('#envioCapa');return {antes,ahora:!!c,txt:c?c.innerText:''};}")
    check('Al ocultarla queda la franja de aviso', not r['antes'])
    check('Atrás vuelve a mostrar «Todavía no puede salir»', r['ahora'] and 'Todavía no puede salir' in r['txt'], r['txt'][:120])
    r = pg.evaluate("async()=>{document.querySelector('#envioAhora').click();await new Promise(r=>setTimeout(r,300));return __env.llam.some(x=>x[0]==='ahora');}")
    check('«Enviar ahora» pide un intento inmediato a la APK', r)

    # La APK confirma: jornada sincronizada, App liberada
    r = pg.evaluate("""async(jid)=>{__env.est.pendientes=[];__env.est.enviados=[jid];__env.cbs.envio(JSON.parse(JSON.stringify(__env.est)));
      await new Promise(r=>setTimeout(r,800));const j=await dbGet('jornadas',jid);
      return {sync:j.sync,conf:__env.llam.filter(x=>x[0]==='confirmar').map(x=>x[1]),capa:!!document.querySelector('#envioCapa'),banda:!!document.querySelector('#envioBanda'),
        fij:__env.llam.filter(x=>x[0]==='fijar').map(x=>x[1]).slice(-1)[0],toast:document.querySelector('#toast').textContent};}""", jid)
    check('Cuando la APK confirma, la jornada queda sincronizada en el celular', r['sync'] == 'sincronizado', r)
    check('Se le confirma a la APK (se quita de su lista)', [jid] in r['conf'], r['conf'])
    check('Desaparece la pantalla de envío y la franja', not r['capa'] and not r['banda'])
    check('La App se libera (deja de estar fijada)', r['fij'] is False, r['fij'])
    check('Avisa «Jornada enviada a Azure»', 'enviada a Azure' in r['toast'], r['toast'])

    # Archivos grandes por partes (base64 de 5 MB)
    r = pg.evaluate("""async()=>{const b='QUJD'.repeat(1310720);await envioEncolar({id:'grande'},[{path:'jornadas/x/grande.geojson',texto:'{}'},{path:'jornadas/x/grande_fotos.zip',b64:b}],'m');
      const partes=__env.llam.filter(x=>x[0]==='agregar'&&x[1].endsWith('_fotos.zip')).map(x=>x[2]);return {partes,igual:__env.arch['grande|0']===b,geo:__env.arch['grande|1']==='{}'};}""")
    check('Las fotos grandes se pasan por partes de 2 MB', r['partes'] == [0, 1, 2], r['partes'])
    check('Y se reconstruyen idénticas en la bandeja', r['igual'] and r['geo'])

    # Jornada «en bandeja» que la APK ya no tiene: se vuelve a armar
    r = pg.evaluate("""async(jid)=>{__env.est.pendientes=[];const j=await dbGet('jornadas',jid);j.sync='bandeja';await dbPut('jornadas',j);
      await envioRevisar();await new Promise(r=>setTimeout(r,2500));const j2=await dbGet('jornadas',jid);return j2.sync;}""", jid)
    check('Una jornada que la APK perdió se vuelve a dejar en la bandeja', r == 'bandeja', r)

    # Rechazo de la plataforma: no bloquea el celular y queda guardada
    r = pg.evaluate("""async(jid)=>{__env.est.pendientes=[];__env.est.rechazados=[{id:jid,motivo:'La plataforma rechazó el archivo (400)'}];await envioRevisar();await new Promise(r=>setTimeout(r,400));
      const j=await dbGet('jornadas',jid);return {sync:j.sync,capa:!!document.querySelector('#envioCapa'),l:(await jornadasPorSincronizar()).length};}""", jid)
    check('Una jornada rechazada queda guardada y no bloquea la App', r['sync'] == 'rechazado' and not r['capa'] and r['l'] == 0, r)
    ctx.close()

    # Navegador / APK sin el complemento: envío directo como antes
    ctx = nav.new_context(service_workers='block', viewport={'width': 412, 'height': 900})
    ctx.route('https://**', lambda r: r.fulfill(status=404, body='{}'))
    pg = ctx.new_page(); pg.on('pageerror', lambda e: errores.append(str(e)[:200]))
    pg.goto('http://127.0.0.1:8765/index.html'); pg.wait_for_function("typeof envioNativo==='function'", timeout=30000); time.sleep(1)
    pg.evaluate(DAZ_ON)
    check('En el navegador no hay bandeja nativa (envío directo de siempre)', pg.evaluate("envioNativo()===false&&!document.querySelector('#envioCapa')"))
    ctx.close()
    nav.close()

check('Sin errores de JavaScript', not errores, errores[:3])
print('\nRESULTADO:', 'TODO OK' if ok else 'HAY FALLAS')
sys.exit(0 if ok else 1)
