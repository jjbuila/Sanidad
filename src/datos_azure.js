/* =====================================================================
   PLATAFORMA DE DATOS APPSCAMPO (Azure) · módulo común de todas las apps
   Cuando el paquete de acceso (datos/acceso.json) trae  destino:"azure"  y  azure:{url,app,clave cifrada},
   las llamadas que la App, el visor y el admin hacían a la API de GitHub (contenidos, árboles, blobs,
   envíos y escrituras) las atiende la API de la plataforma, con LAS MISMAS RUTAS de archivo.
   Con destino "github" (o sin el campo) todo sigue igual que antes.
   ===================================================================== */
const DAZ={on:false,url:'',app:'',clave:''};
/* Lee la configuración del paquete de acceso. descifrarObj({iv,ct}) -> Uint8Array con la llave de datos de la sesión. */
async function dazConfigurar(acceso,descifrarObj){
  DAZ.on=false;DAZ.url=DAZ.app=DAZ.clave='';
  const z=acceso&&acceso.azure;if(!z||acceso.destino!=='azure'||!z.url||!z.app||!z.clave)return false;
  DAZ.clave=new TextDecoder().decode(await descifrarObj(z.clave));DAZ.url=String(z.url).replace(/\/+$/,'');DAZ.app=String(z.app);DAZ.on=true;return true;}
const dazB64=u8=>{let s='';for(let i=0;i<u8.length;i+=32768)s+=String.fromCharCode.apply(null,u8.subarray(i,i+32768));return btoa(s);};
const dazDeB64=s=>Uint8Array.from(atob(String(s).replace(/\s/g,'')),c=>c.charCodeAt(0));
/* «sha» de la plataforma: az:<versión>:<ruta>. La versión es la huella (etag) del archivo, o la hora para las carpetas
   (así la caché por sha del visor sigue siendo válida: si el archivo cambia, cambia su sha). */
const dazTok=(ruta,ver)=>'az:'+String(ver).replace(/:/g,'')+':'+ruta;
function dazRutaDe(sha){const s=String(sha||'');if(!s.startsWith('az:'))return null;const i=s.indexOf(':',3);return i<0?null:s.slice(i+1);}
const dazResp=(obj,status=200)=>new Response(JSON.stringify(obj),{status,headers:{'Content-Type':'application/json'}});
async function dazApi(metodo,op,params,cuerpo){
  const q=new URLSearchParams(params||{}).toString();
  try{return await fetch(`${DAZ.url}/${encodeURIComponent(DAZ.app)}/${op}${q?'?'+q:''}`,{method:metodo,cache:'no-store',
    headers:{'x-app-clave':DAZ.clave,...(cuerpo?{'Content-Type':'application/octet-stream'}:{})},body:cuerpo});}
  catch(e){return dazResp({message:'No hay conexión con la plataforma de datos.'},503);}
}
/* Guarda un archivo (bytes o texto) en la ruta indicada. Lanza un error con .status si falla. */
async function dazGuardar(ruta,datos){
  const r=await dazApi('PUT','archivo',{ruta},typeof datos==='string'?new TextEncoder().encode(datos):datos);
  if(!r.ok){let m='';try{m=(await r.json()).error||'';}catch(e){}const e=new Error(`Plataforma de datos (${r.status}) ${m}`);e.status=r.status;throw e;}
  return r.json();}
const dazItem=x=>({name:x.name,path:x.path,type:x.type,size:x.size,sha:dazTok(x.path,x.type==='dir'?Date.now():(x.etag||x.modificado||Date.now()))});
/* Atiende una ruta de la API de GitHub (lo que va después de /repos/<dueño>/<repo>) y devuelve una Response como la de GitHub. */
async function dazGh(ruta,{method='GET',body,accept=''}={}){
  const u=new URL(ruta,'https://x');const p=decodeURIComponent(u.pathname);const raw=/raw/.test(accept||'');
  if(p==='/'||p===''){return dazResp({full_name:DAZ.app,permissions:{pull:true,push:true}});}
  if(p==='/contents'||p.startsWith('/contents/')){
    const path=p.slice('/contents'.length).replace(/^\/+|\/+$/g,'');
    if(method==='PUT'){const b=typeof body==='string'?JSON.parse(body):(body||{});
      const r=await dazApi('PUT','archivo',{ruta:path},dazDeB64(b.content||''));if(!r.ok)return r;
      const t=dazTok(path,Date.now());return dazResp({content:{name:path.split('/').pop(),path,sha:t},commit:{sha:t}},201);}
    if(raw)return dazApi('GET','archivo',{ruta:path});
    const l=await dazApi('GET','lista',{ruta:path});
    if(l.ok)return dazResp((await l.json()).map(dazItem));
    if(!path)return l;
    const f=await dazApi('GET','archivo',{ruta:path});if(!f.ok)return f;
    const buf=new Uint8Array(await f.arrayBuffer());
    return dazResp({type:'file',name:path.split('/').pop(),path,size:buf.length,sha:dazTok(path,'c'+buf.length+'-'+Date.now()),encoding:'base64',content:dazB64(buf)});}
  if(p.startsWith('/git/trees/')){const path=dazRutaDe(p.slice(11));if(path==null)return dazResp({message:'Not Found'},404);
    const l=await dazApi('GET','lista',{ruta:path});if(!l.ok)return l.status===404?dazResp({tree:[]}):l;
    return dazResp({tree:(await l.json()).map(x=>{const i=dazItem(x);return {path:x.name,type:x.type==='dir'?'tree':'blob',size:x.size,sha:i.sha};})});}
  if(p.startsWith('/git/blobs/')){const path=dazRutaDe(p.slice(11));if(path==null)return dazResp({message:'Not Found'},404);
    const f=await dazApi('GET','archivo',{ruta:path});if(raw||!f.ok)return f;
    const buf=new Uint8Array(await f.arrayBuffer());return dazResp({sha:p.slice(11),size:buf.length,encoding:'base64',content:dazB64(buf)});} // sin «raw»: como GitHub, contenido en base64
  if(p==='/commits'){ // historial de envíos: jornadas recibidas desde «since»
    if(Number(u.searchParams.get('page')||1)>1)return dazResp([]);
    const r=await dazApi('GET','envios',{desde:u.searchParams.get('since')||''});if(!r.ok)return r;
    return dazResp(((await r.json()).envios||[]).map(x=>({sha:'az:c:'+x.ruta+'|'+(x.archivo_fotos||''),commit:{message:x.mensaje,author:{date:x.t},committer:{date:x.t}}})));}
  if(p.startsWith('/commits/')){const s=p.slice(9);if(!s.startsWith('az:c:'))return dazResp({message:'Not Found'},404);
    const [ruta,zip]=s.slice(5).split('|');const dir=ruta.replace(/[^/]+$/,'');
    const files=[{filename:ruta,sha:dazTok(ruta,'c'),status:'added'}];if(zip)files.push({filename:dir+zip,sha:dazTok(dir+zip,'c'),status:'added'});
    return dazResp({sha:s,files});}
  return dazResp({message:'Operación no disponible en la plataforma de datos: '+p},501);
}
