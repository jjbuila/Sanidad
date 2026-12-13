"""Construye index.html de Sanidad Palma 2.0 incrustando librerías, fuente y logo,
para que la aplicación funcione 100 % sin internet.

Uso:
    python3 src/build.py RUTA/node_modules RUTA/marca
"""
import base64, datetime, os, re, shutil, sys

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NM = sys.argv[1] if len(sys.argv) > 1 else '/root/build/node_modules'
MARCA = sys.argv[2] if len(sys.argv) > 2 else os.path.join(RAIZ, 'src', 'marca')

def leer(p):
    with open(p, encoding='utf-8') as f:
        return f.read()

def b64(p):
    with open(p, 'rb') as f:
        return base64.b64encode(f.read()).decode('ascii')

def seguro(js):
    return js.replace('</script', '<\\/script')

fuentes = ''
for peso in (500, 600, 700):
    ruta = f'{NM}/@fontsource/rajdhani/files/rajdhani-latin-{peso}-normal.woff2'
    fuentes += ("@font-face{font-family:'Rajdhani';font-style:normal;font-display:swap;"
                f"font-weight:{peso};src:url(data:font/woff2;base64,{b64(ruta)}) format('woff2')}}\n")

# Versión = fecha y hora de Colombia (UTC-5) del momento de la construcción: AAAAMMDD:HHMM
VERSION = (datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(hours=5)).strftime('%Y%m%d:%H%M')
html = leer(os.path.join(RAIZ, 'src', 'app.html')).replace('__VERSION__', VERSION)
reemplazos = {
    '/*VIAS_JS*/': leer(os.path.join(RAIZ, 'src', 'vias.js')),
    '/*NUCLEO_JS*/': leer(os.path.join(RAIZ, 'src', 'nucleo.js')),
    '/*LEAFLET_CSS*/': leer(f'{NM}/leaflet/dist/leaflet.css'),
    '/*FUENTES*/': fuentes,
    '/*LIB_LEAFLET*/': seguro(leer(f'{NM}/leaflet/dist/leaflet.js')),
    '/*LIB_JSZIP*/': seguro(leer(f'{NM}/jszip/dist/jszip.min.js')),
}
for k, v in reemplazos.items():
    assert k in html, k
    html = html.replace(k, v, 1)
html = html.replace('__LOGO__', 'data:image/png;base64,' + b64(os.path.join(MARCA, 'logo_900.png')))
html = html.replace('__APPLOGO__', 'data:image/svg+xml;base64,' + b64(os.path.join(MARCA, 'sv_icono.svg')))
html = html.replace('__ISO__', 'data:image/png;base64,' + b64(os.path.join(MARCA, 'isotipo_256.png')))
html = html.replace('/*CIRUGIA_APP_JS*/', leer(os.path.join(RAIZ, 'src', 'cirugia_app.js')), 1)
html = html.replace('/*ERRADICACION_APP_JS*/', leer(os.path.join(RAIZ, 'src', 'erradicacion_app.js')), 1)
html = html.replace('/*RELOJ_APP_JS*/', leer(os.path.join(RAIZ, 'src', 'reloj_app.js')), 1)
html = html.replace('/*MARCACION_APP_JS*/', leer(os.path.join(RAIZ, 'src', 'marcacion_app.js')), 1)
html = html.replace('/*PLAGAS_APP_JS*/', leer(os.path.join(RAIZ, 'src', 'plagas_app.js')), 1)
html = html.replace('/*HOJA_VIDA_APP_JS*/', leer(os.path.join(RAIZ, 'src', 'hoja_vida_app.js')), 1)
DATOS_AZURE = leer(os.path.join(RAIZ, 'src', 'datos_azure.js'))
html = html.replace('/*DATOS_AZURE_JS*/', DATOS_AZURE, 1)
assert '/*ENVIO_APK_JS*/' in html
html = html.replace('/*ENVIO_APK_JS*/', leer(os.path.join(RAIZ, 'src', 'envio_apk.js')), 1)  # envío obligatorio (APK)
with open(os.path.join(RAIZ, 'index.html'), 'w', encoding='utf-8') as f:
    f.write(html)

vis = leer(os.path.join(RAIZ, 'src', 'visor.html')).replace('__VERSION__', VERSION)
for k, v in reemplazos.items():
    assert k in vis, k
    vis = vis.replace(k, v, 1)
vis = vis.replace('__LOGO__', 'data:image/png;base64,' + b64(os.path.join(MARCA, 'logo_900.png')))
vis = vis.replace('__APPLOGO__', 'data:image/svg+xml;base64,' + b64(os.path.join(MARCA, 'sv_icono.svg')))
vis = vis.replace('__ISO__', 'data:image/png;base64,' + b64(os.path.join(MARCA, 'isotipo_256.png')))
vis = vis.replace('/*CIRUGIA_VISOR_JS*/', leer(os.path.join(RAIZ, 'src', 'cirugia_visor.js')), 1)
vis = vis.replace('/*GERENCIA_VISOR_JS*/', leer(os.path.join(RAIZ, 'src', 'gerencia_visor.js')), 1)
vis = vis.replace('/*DATOS_AZURE_JS*/', DATOS_AZURE, 1)
vis = vis.replace('/*ERRADICACION_VISOR_JS*/', leer(os.path.join(RAIZ, 'src', 'erradicacion_visor.js')), 1)
vis = vis.replace('/*PLAGAS_VISOR_JS*/', leer(os.path.join(RAIZ, 'src', 'plagas_visor.js')), 1)
vis = vis.replace('/*ENFERMEDADES_VISOR_JS*/', leer(os.path.join(RAIZ, 'src', 'enfermedades_visor.js')), 1)
vis = vis.replace('/*HOJA_VIDA_VISOR_JS*/', leer(os.path.join(RAIZ, 'src', 'hoja_vida_visor.js')), 1)
with open(os.path.join(RAIZ, 'visor.html'), 'w', encoding='utf-8') as f:
    f.write(vis)

adm = leer(os.path.join(RAIZ, 'src', 'admin.html'))
adm = adm.replace('/*DATOS_AZURE_JS*/', DATOS_AZURE, 1).replace('/*FUENTES*/', fuentes, 1).replace('/*LIB_JSZIP*/', seguro(leer(f'{NM}/jszip/dist/jszip.min.js')), 1)
adm = adm.replace('__LOGO__', 'data:image/png;base64,' + b64(os.path.join(MARCA, 'logo_900.png')))
with open(os.path.join(RAIZ, 'admin.html'), 'w', encoding='utf-8') as f:
    f.write(adm)

# Prueba final de la inducción (maratón por parejas)
# QR con colores corporativos (generado aparte); si no existe, no se muestra.
_qr = os.path.join(MARCA, 'qr_maraton.png')
QR_PRUEBA = 'data:image/png;base64,' + b64(_qr) if os.path.exists(_qr) else ''
pru = leer(os.path.join(RAIZ, 'src', 'prueba.html'))
pru = pru.replace('/*DATOS_AZURE_JS*/', DATOS_AZURE, 1)
pru = pru.replace('__APPLOGO__', 'data:image/svg+xml;base64,' + b64(os.path.join(MARCA, 'sv_icono.svg'))).replace('__QR_PRUEBA__', QR_PRUEBA)
with open(os.path.join(RAIZ, 'prueba.html'), 'w', encoding='utf-8') as f:
    f.write(pru)

# Formulario de diagnóstico incorporado (punto de partida del editor de admin.html)
import json as _json
_app = leer(os.path.join(RAIZ, 'src', 'app.html'))
_i = _app.index('const RAMAS=') + len('const RAMAS='); _ramas = _json.loads(_app[_i:_app.index(';\n', _i)])
_col = dict(re.findall(r"(\w+):'(#[0-9a-fA-F]{6})'", _app[_app.index('const COLOR_N1={'):_app.index('};', _app.index('const COLOR_N1={'))]))
_tipo = lambda c: 'sana' if c == 'SN' else 'faltante' if c == 'EV' else 'novedad' if c in ('ESP', 'YAR', 'RAYO') else 'enferma'
_enf = {c: {'color': _col.get(c, '#9e9e9e'), 'tipo': _tipo(c)} for c in dict.fromkeys(x['c'] for x in _ramas)}
with open(os.path.join(RAIZ, 'ramas_base.json'), 'w', encoding='utf-8') as f:
    _json.dump({'formato': 'sanidad-ramas-1', 'version': 'incorporado', 'ramas': _ramas, 'enfermedades': _enf}, f, ensure_ascii=False, indent=1)

os.makedirs(os.path.join(RAIZ, 'icons'), exist_ok=True)
for f in ('icon-192.png', 'icon-512.png', 'icon-maskable-192.png', 'icon-maskable-512.png', 'apple-touch-icon.png', 'sv_icono.svg'):
    shutil.copy(os.path.join(MARCA, f), os.path.join(RAIZ, 'icons', f))
sw_ruta = os.path.join(RAIZ, 'sw.js')
sw = leer(sw_ruta)
sw = re.sub(r"const APP='[^']*';", "const APP='sanidad-vegetal-" + VERSION.replace(':', '-') + "';", sw, count=1)
with open(sw_ruta, 'w', encoding='utf-8') as f:
    f.write(sw)
with open(os.path.join(RAIZ, 'version.json'), 'w', encoding='utf-8') as f:
    f.write('{"version": "%s"}\n' % VERSION)
print('Versión', VERSION, '| index.html', os.path.getsize(os.path.join(RAIZ, 'index.html')), 'bytes')
