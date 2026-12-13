/* =====================================================================
   ENVÍO OBLIGATORIO A AZURE (solo en la APK con el plugin nativo «Envio») · módulo común de las Apps de campo
   - Al finalizar la jornada, sincronizar() arma los archivos de siempre (geojson + fotos) y, en vez de subirlos desde
     la página, los deja en la BANDEJA NATIVA del celular (envioEncolar). La APK los sube sola: con cualquier red apenas
     se finaliza, y desde las 12 m cada 30 s, aunque la pantalla esté bloqueada o la App cerrada.
   - Mientras haya algo en la bandeja (y no haya jornada en curso) la App queda fijada y muestra la pantalla de envío;
     Atrás no sale de la App.
   - Cuando la plataforma confirma, la jornada se marca como sincronizada en el celular (envioRevisar).
   En el navegador, o en una APK sin el plugin, todo sigue como antes (envío directo desde la página).
   ===================================================================== */
const ENV={est:null,fijo:false,oculta:0,listo:false,t:null,reloj:null,aviso:'',jor:{}};
function envioP(){try{return NATIVO&&window.Capacitor&&typeof Capacitor.isPluginAvailable==='function'&&Capacitor.isPluginAvailable('Envio')?Capacitor.Plugins.Envio:null;}catch(e){return null;}}
function envioNativo(){return !!(envioP()&&DAZ.on);}
async function envioConfigurar(){const p=envioP();if(!p||!DAZ.on)return;try{await p.configurar({url:DAZ.url,app:DAZ.app,clave:DAZ.clave});}catch(e){}}
/* Deja la jornada en la bandeja nativa. archivos: [{path, texto|b64}] en el orden de sincronizar() (jornada primero):
   se guardan al revés para subir las fotos antes que la jornada, igual que el envío directo. */
async function envioEncolar(j,archivos,mensaje){
  const p=envioP();if(!p)throw new Error('La APK no tiene bandeja de envío.');
  await envioConfigurar();
  const lista=[...archivos].reverse(),T=2*1024*1024; // partes de 2 MB (múltiplo de 4: base64 válido por parte)
  for(let k=0;k<lista.length;k++){const a=lista[k];
    if(a.b64!=null){for(let i=0,parte=0;parte===0||i<a.b64.length;i+=T,parte++)await p.agregar({id:j.id,orden:k,ruta:a.path,b64:a.b64.slice(i,i+T),parte});}
    else await p.agregar({id:j.id,orden:k,ruta:a.path,texto:a.texto,parte:0});}
  ENV.est=await p.cerrar({id:j.id,mensaje:mensaje||''});ENV.oculta=0;envioPintar();return ENV.est;}
/* La plataforma confirmó la jornada: se bloquea en el celular igual que con el envío directo. */
async function envioMarcar(id){
  const j=await dbGet('jornadas',id);if(!j)return;const ahora=new Date().toISOString(),sha='azure-apk-'+Date.now();
  const regs=S.registros.filter(r=>r.jornada_id===id);regs.forEach(r=>{r.sync='sincronizado';r.sync_fecha=ahora;r.sync_commit=sha;});if(regs.length)await dbPutVarios('registros',regs);
  const pts=await puntosTrack(id);pts.forEach(p=>p.s=1);if(pts.length)await dbPutVarios('track',pts);
  j.sync='sincronizado';j.sync_fecha=ahora;j.sync_commit=sha;await dbPut('jornadas',j);}
async function envioRevisar(est){
  const p=envioP();if(!p)return;
  try{est=est||await p.estado();}catch(e){return;}
  ENV.est=est;const ok=[],rech=[];
  // Jornada marcada «en bandeja» que la APK ya no tiene (ni pendiente ni enviada): vuelve a armarse.
  try{const enB=new Set([...(est.pendientes||[]).map(x=>x.id),...(est.enviados||[]),...(est.rechazados||[]).map(x=>x.id)]);let re=0;
    for(const j of (await dbAll('jornadas')).filter(j=>j.sync==='bandeja'&&!enB.has(j.id))){j.sync='pendiente';await dbPut('jornadas',j);re++;}
    if(re&&typeof programarSync==='function')programarSync(1000);}catch(e){}
  for(const id of est.enviados||[]){try{await envioMarcar(id);ok.push(id);}catch(e){}}
  for(const x of est.rechazados||[]){try{const j=await dbGet('jornadas',x.id);if(j){j.sync='rechazado';j.sync_error=x.motivo;await dbPut('jornadas',j);}rech.push(x);}catch(e){}}
  if(ok.length||rech.length){
    try{ENV.est=await p.confirmar({ids:[...ok,...rech.map(x=>x.id)]});}catch(e){}
    try{S.registros=await dbAll('registros');}catch(e){}
    try{if(typeof recalcUltimo==='function')recalcUltimo();}catch(e){}
    try{estadoSync();}catch(e){}try{if(typeof refrescarBD==='function')refrescarBD();}catch(e){}
    if(ok.length)toast(`✅ ${ok.length===1?'Jornada enviada':ok.length+' jornadas enviadas'} a Azure.`,4500);
    if(rech.length)alert('La plataforma de datos rechazó '+(rech.length===1?'una jornada':rech.length+' jornadas')+':\n'+rech.map(x=>x.motivo).join('\n')+'\n\nLa jornada queda guardada en el celular. Avise al administrador.');}
  envioPintar();}
/* ---------- Pantalla de envío ---------- */
const envioFmtMB=b=>(b/1048576).toFixed(b<10485760?1:0).replace('.',',')+' MB';
function envioPend(){return ENV.est&&ENV.est.pendientes?ENV.est.pendientes.length:0;}
function envioPintar(){
  const p=envioP();if(!p)return;
  const n=envioPend(),enJornada=!!S.jornada;
  // Fijación: solo mientras haya pendientes y no haya jornada en curso (la jornada maneja su propia fijación).
  // Con pendientes se pide en cada repaso: la APK solo la vuelve a pedir si se quitó y pasaron 10 min (nunca en ciclo).
  if(enJornada)ENV.fijo=false;
  else if(n>0){ENV.fijo=true;try{p.fijar({on:true});}catch(e){}}
  else if(ENV.fijo){ENV.fijo=false;try{p.fijar({on:false});}catch(e){}}
  let c=document.getElementById('envioCapa');
  if(!n||enJornada||Date.now()<ENV.oculta){if(c)c.remove();envioBanda(n&&!enJornada?n:0);return;}
  envioBanda(0);
  if(!c){c=document.createElement('div');c.id='envioCapa';
    c.style.cssText='position:fixed;inset:0;z-index:99990;background:#06140f;color:#e8f5ee;overflow:auto;padding:max(18px,env(safe-area-inset-top)) 18px 24px;font-family:inherit;display:flex;flex-direction:column;gap:12px';
    document.body.appendChild(c);}
  const e=ENV.est,red={wifi:'WiFi',datos:'Datos móviles',otra:'En línea',sin:'Sin conexión'}[e.red]||e.red;
  const conRed=e.red&&e.red!=='sin';
  const faltan=e.pendientes.filter(x=>!(x.id in ENV.jor));if(faltan.length)envioCargarJornadas(faltan.map(x=>x.id));
  const filas=e.pendientes.map(x=>{const pct=x.bytes?Math.round(100*x.bytesEnviados/x.bytes):0;
    return `<div style="border:1px solid #1d3b30;border-radius:12px;padding:10px 12px">
      <div style="font-weight:600">${esc(String(x.mensaje||x.id).split(' · u:')[0])}</div>
      ${envioResumen(ENV.jor[x.id])}
      <div style="font-size:13px;color:#9fc4b4;margin-top:8px">Envío: ${x.enviados} de ${x.archivos} archivo(s) · ${envioFmtMB(x.bytes)}</div>
      <div style="height:8px;border-radius:4px;background:#11251d;margin-top:6px;overflow:hidden"><div style="width:${pct}%;height:100%;background:#22d39a"></div></div>
      ${ENV.jor[x.id]&&typeof abrirPlay==='function'?`<button class="btn ancho" data-play="${esc(x.id)}" style="margin-top:10px">Ver el recorrido de la jornada</button>`:''}</div>`;}).join('');
  const fijada=e.fijada!==false;
  c.innerHTML=`
    <div style="font-size:12px;color:${fijada?'#9fc4b4':'#ffd77a'}">${fijada?'📌 La App queda fijada hasta terminar el envío':'⚠ La App no quedó fijada. Acepte «Fijar la app» o active «Fijar aplicaciones» en Ajustes › Seguridad.'}</div>
    <div style="font-size:22px;font-weight:700">${n===1?'1 jornada por enviar':n+' jornadas por enviar'} a Azure</div>
    ${ENV.aviso?`<div style="border:1px solid #f0b429;background:#2a2108;color:#ffd77a;border-radius:12px;padding:10px 12px"><b>Todavía no puede salir.</b> ${esc(ENV.aviso)}</div>`:''}
    ${filas}
    <div><span style="display:inline-block;padding:3px 10px;border-radius:8px;font-size:13px;background:${conRed?'#123d2d':'#3d1414'};color:${conRed?'#5ee6b0':'#ff8a8a'}">${conRed?'📶':'⛔'} ${esc(red)}</span>
      ${e.servicio?'':'<span style="font-size:12px;color:#9fc4b4;margin-left:6px">iniciando…</span>'}</div>
    ${e.wifiOn===false&&typeof p.abrirRed==='function'?`<button class="btn ${conRed?'':'prim'} ancho" id="envioWifi">📶 Activar WiFi</button>`:''}
    <div id="envioEstado" style="border:1px solid #1d3b30;border-radius:12px;padding:10px 12px"></div>
    <div style="font-size:13px;color:#9fc4b4">${e.tarde?'Desde las 12 m el celular intenta cada 30 segundos hasta lograrlo.':'Se envía apenas el celular detecte WiFi o datos. Desde las 12 m intentará cada 30 segundos.'}<br>Puede bloquear la pantalla: el envío sigue.</div>
    ${e.ultimoError?`<div style="font-size:12px;color:#ff9b9b">Último error: ${esc(e.ultimoError)}</div>`:''}
    <div style="font-size:12px;color:#9fc4b4">Intentos hoy: ${num(e.intentosHoy||0)}${e.ultimoIntento?' · Último: '+new Date(e.ultimoIntento).toLocaleTimeString('es-CO',{hour:'2-digit',minute:'2-digit'}):''}</div>
    <div style="margin-top:auto;display:flex;flex-direction:column;gap:8px">
      <button class="btn prim ancho grande" id="envioAhora">Enviar ahora</button>
      <button class="btn ancho" id="envioOcultar">Seguir usando la App</button></div>`;
  c.querySelector('#envioAhora').onclick=async()=>{ENV.aviso='';try{ENV.est=await p.enviarAhora();}catch(err){}toast('Intentando enviar…');envioPintar();setTimeout(()=>envioRevisar(),3000);};
  const bw=c.querySelector('#envioWifi');if(bw)bw.onclick=async()=>{ENV.aviso='';
    try{const r=await p.abrirRed({tipo:'wifi'});if(r&&r.wifiOn)toast('El WiFi ya está activo.',3000);}catch(err){toast('Abra los Ajustes del celular y active el WiFi.',5000);}
    [3000,8000,15000].forEach(ms=>setTimeout(()=>envioRevisar(),ms));};
  c.querySelector('#envioOcultar').onclick=()=>{ENV.aviso='';ENV.oculta=Date.now()+3*60000;envioPintar();};
  c.querySelectorAll('[data-play]').forEach(b=>b.onclick=()=>{ENV.aviso='';ENV.oculta=Date.now()+5*60000;envioPintar();try{abrirPlay(b.dataset.play);}catch(err){}});
  envioReloj();}
/* Resumen de la jornada del día (la que se está enviando), leído del celular. */
async function envioCargarJornadas(ids){
  let nuevo=false;
  for(const id of ids){if(id in ENV.jor)continue;ENV.jor[id]=null;
    try{const j=await dbGet('jornadas',id);if(j){ENV.jor[id]={j,n:S.registros.filter(r=>r.jornada_id===id).length};nuevo=true;}}catch(e){}}
  if(nuevo)envioPintar();}
function envioResumen(x){
  if(!x)return '';const j=x.j,v=j.visita||{},h=t=>t?new Date(t).toLocaleTimeString('es-CO',{hour:'2-digit',minute:'2-digit',hour12:false}):'—';
  const dur=j.inicio&&j.fin?Math.max(0,Math.round((Date.parse(j.fin)-Date.parse(j.inicio))/60000)):null;
  const lotes=[...new Set((j.seleccion||[]).map(s=>s.lote).filter(Boolean))];
  const celda=(b,s)=>`<div style="background:#0d1f18;border-radius:8px;padding:6px 8px"><div style="font-weight:700;font-size:15px;white-space:nowrap">${b}</div><div style="font-size:11px;color:#9fc4b4">${s}</div></div>`;
  return `<div style="font-size:13px;color:#cfe7dc;margin-top:4px">${esc(new Date(j.inicio).toLocaleDateString('es-CO',{weekday:'long',day:'numeric',month:'long'}))}</div>
    <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:6px;margin-top:8px">
      ${celda(h(j.inicio)+'–'+h(j.fin),'Inicio – fin')}
      ${celda(dur==null?'—':Math.floor(dur/60)+' h '+String(dur%60).padStart(2,'0')+' min','Duración')}
      ${celda(num(x.n),'Registros')}
      ${celda((j.km||0).toFixed(2).replace('.',','),'Km recorridos')}
      ${celda(v.ha_recorridas!=null?Number(v.ha_recorridas).toFixed(2).replace('.',','):'—','Ha recorridas')}
      ${celda(v.palmas_visitadas!=null?num(v.palmas_visitadas):'—','Palmas visitadas')}
    </div>
    ${lotes.length?`<div style="font-size:12px;color:#9fc4b4;margin-top:6px">Lotes: ${esc(lotes.join(', '))}</div>`:''}`;}
/* Franja superior cuando la pantalla de envío está oculta: recuerda lo pendiente y la vuelve a abrir. */
function envioBanda(n){
  let b=document.getElementById('envioBanda');
  if(!n){if(b)b.remove();return;}
  if(!b){b=document.createElement('div');b.id='envioBanda';
    b.style.cssText='position:fixed;left:0;right:0;top:0;z-index:99980;background:#f0b429;color:#2a2108;font-weight:700;font-size:13px;text-align:center;padding:max(6px,env(safe-area-inset-top)) 10px 6px';
    b.onclick=()=>{ENV.oculta=0;envioPintar();};document.body.appendChild(b);}
  b.textContent=`📤 ${n===1?'1 jornada':n+' jornadas'} por enviar a Azure · Ver`;}
function envioReloj(){
  clearInterval(ENV.reloj);
  const pintar=()=>{const el=document.getElementById('envioEstado');if(!el){clearInterval(ENV.reloj);return;}
    const e=ENV.est||{},seg=e.proximo?Math.max(0,Math.round((e.proximo-Date.now())/1000)):null;
    el.innerHTML=seg==null||seg===0?'<div style="font-weight:600">Enviando…</div>'
      :`<div style="font-size:12px;color:#9fc4b4">Próximo intento en</div><div style="font-size:30px;font-weight:700">${String(Math.floor(seg/60)).padStart(2,'0')}:${String(seg%60).padStart(2,'0')}</div>`;};
  pintar();ENV.reloj=setInterval(pintar,1000);}
/* ---------- Arranque ---------- */
function envioIniciar(){
  const p=envioP();if(!p||ENV.listo||!DAZ.on)return;
  ENV.listo=true;envioConfigurar();
  try{p.addListener('envio',est=>{envioRevisar(est);});}catch(e){}
  try{p.addListener('salida',()=>{ENV.oculta=0;ENV.aviso='Hay datos sin enviar a Azure. La App se libera sola cuando termine el envío.';envioPintar();try{navigator.vibrate&&navigator.vibrate(200);}catch(e){}});}catch(e){}
  document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='visible')envioRevisar();});
  setInterval(()=>{if(document.visibilityState==='visible')envioRevisar();},5000);
  envioRevisar();
  try{if(typeof programarSync==='function')programarSync(1500);}catch(e){} // jornadas finalizadas antes de esta versión: a la bandeja
}
if(envioP())setInterval(()=>{if(!ENV.listo)envioIniciar();},2000);
/* ---------- Vigilancia de la jornada (APK) ----------
   Durante la jornada la APK vuelve a pedir fijar la App cada vez que se regresa a ella, avisa con vibración y notificación
   si se sale a otra App con la pantalla encendida (a los 30 s) y cuenta salidas, minutos fuera y rechazos de la fijación.
   Ese resumen va en la cabecera de la jornada (jornada.vigilancia) y llega a Azure. La cámara, los ajustes de permisos
   y el panel de WiFi son salidas propias de la App: no cuentan. Un supervisor que desbloquea la App la suspende. */
const VIG={id:null,datos:{},escucha:false};
function vigP(){const p=envioP();return p&&typeof p.vigilar==='function'?p:null;}
function vigResumen(v){v=v||{};return {salidas_app:Number(v.salidas||0),min_fuera_app:Math.round(Number(v.seg_fuera||0)/6)/10,
  alertas_fuera:Number(v.alertas||0),pedidos_fijar:Number(v.pedidos_fijar||0),rechazos_fijar:Number(v.rechazos_fijar||0)};}
function vigTick(){
  const p=vigP();if(!p)return;
  if(!VIG.escucha){VIG.escucha=true;try{p.addListener('vigilancia',v=>{VIG.datos[v.id]=v;const j=S.jornada;
    if(j&&j.id===v.id){j.vigilancia=vigResumen(v);try{dbPut('jornadas',j);}catch(e){}}});}catch(e){}}
  const libre=typeof MODO!=='undefined'&&MODO&&MODO.libre;
  const id=S&&S.jornada&&!libre?S.jornada.id:'';
  if(id!==VIG.id){VIG.id=id;p.vigilar({id}).catch(()=>{});}
}
/* Antes de armar el archivo de la jornada se leen los contadores de la APK. */
async function envioVigCargar(){const p=vigP();if(!p)return;try{const r=await p.vigilancias();Object.assign(VIG.datos,(r&&r.items)||{});}catch(e){}}
function envioSello(fc){
  try{const id=fc&&fc.jornada&&fc.jornada.id;if(id&&VIG.datos[id])fc.jornada.vigilancia=vigResumen(VIG.datos[id]);}catch(e){}
  return fc;}
/* Salidas propias: tomar foto o elegir archivo, botones de la guía de permisos, panel de WiFi, enlaces. */
document.addEventListener('click',ev=>{const p=vigP();if(!p||!VIG.id)return;const el=ev.target;
  if(el&&el.closest&&el.closest('input[type=file],[id^="sb"],#envioWifi,a[href],[data-propia]'))p.propia().catch(()=>{});},true);
if(vigP())setInterval(vigTick,3000);
