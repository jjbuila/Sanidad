# Sanidad Vegetal 3.4 — Guía de instalación y uso

**Palmas de Tumaco S.A.S.** · Censo fitosanitario georreferenciado sin conexión

## 1. Arquitectura

| Repositorio | Visibilidad | Contenido |
|---|---|---|
| `didpalmares/Sanidad` | Público (GitHub Pages) | La aplicación (`index.html`, `admin.html`, `sw.js`, `icons/`, `src/`) y la carpeta **`datos/`** con el paquete de acceso **cifrado** (`acceso.json`) y la cartografía **cifrada** (`carto.enc`). |
| `didpalmares/SanidadData` | **Privado** | `jornadas/`: diagnósticos, recorridos y fotos sincronizados. Opcionalmente, la copia maestra de la cartografía. |

**Cómo funciona el acceso**
- La cartografía y el token de GitHub viajan **cifrados** (AES-256-GCM) dentro de la aplicación, de modo que lotes y palmas vienen **cargados por defecto**.
- Cada operario ingresa con **usuario y contraseña**. La contraseña (PBKDF2-SHA256, 600 000 iteraciones) descifra en el celular la llave de datos, y con ella el token y la cartografía. **No se necesita internet para ingresar.**
- La sesión queda abierta en el dispositivo, protegida con una llave no extraíble, hasta que el operario pulse **Cerrar sesión**. Si la aplicación se cierra durante una jornada, al abrirla continúa sin pedir la contraseña.
- El token nunca se guarda ni se muestra en texto plano.

**Pruebas automáticas:** cada cambio en `src/` o `tests/` dispara en GitHub Actions el flujo **Pruebas** (`.github/workflows/pruebas.yml`): compila la app y ejecuta las pruebas de `tests/` (unas 200 verificaciones con GitHub simulado y datos ficticios). Si algo falla, el flujo queda en rojo antes de que el cambio llegue a los celulares. Ver `tests/README.md`.

**Módulos del visor:**
- **🦠 ENFERMEDADES** (cabecera, antes de ✚ CIRUGÍAS): vuelve al censo de enfermedades en el mapa y cierra los otros módulos. Muestra en rojo cuántas palmas críticas hay.
- **Casos críticos que titilan** en el visor y en la App: **PE PARTIDA** (rojo, «✝ PE PARTIDA · MUERTA»: la palma murió) y **PC CRÁTER** (naranja, «⚠ CRÁTER · ERRADICAR»: próxima a morir). Cuentan las palmas cuyo último diagnóstico es uno de esos y que no tienen existencia 0. Una franja roja sobre el mapa resume cuántas hay; al tocarla, el mapa va a esas palmas. Las de cráter siguen el flujo de 🪓 ERRADICACIÓN.
- **🗄️ DATOS → Palmas pendientes por marcar inexistentes:** las palmas cuyo último diagnóstico es **PE partida** o **Sitio vacío / faltante** (espacio vacío) en las jornadas cargadas (atajos de 30, 90 y 180 días). No aparecen las que la cartografía ya tiene con existencia 0; la tabla dice de qué tipo es cada una. El **analista de datos** o el **super administrador** las aprueban con existencia 0 (quedan en `cartografia/ajustes_existencia.json` con quién y cuándo) o las rechazan con un motivo. Los demás roles solo ven la lista. Al aprobarlas salen de la cartografía activa, de la incidencia y de los conteos en la App, el visor y los reportes.
- **📊 GERENCIA:** Tablero, Reportes y Sincronización. El Tablero incluye los **mapas de PC por lote, sin ortofoto**, al estilo de los mapas oficiales.
  - **Barra de filtros** arriba del Tablero (también en Calidad y Auditoría): fechas con atajos (Hoy, 7, 30, 90 días, Este mes) y **CARGAR**, programa, lote, operario, estado, enfermedad, opción de la enfermedad y tipo de seguimiento. Son los mismos filtros del visor: al cambiar uno se actualizan el tablero, el mapa y las tablas. **✕ Quitar filtros** los limpia.
  - El Tablero tiene tres secciones: **📊 Resumen** (lo de siempre), **🦠 Enfermedades** y **🗺️ Mapa de avance del censo**.
  - **Enfermedades:** palmas por enfermedad (gráfico de barras con % y número de diagnósticos), palmas por semana apiladas por enfermedad, una tarjeta por enfermedad con sus **opciones** (nivel 2) y sus **tipos de seguimiento** (nivel 3) con palmas y porcentaje, y la tabla por lote. Clic en una enfermedad u opción filtra todo por ella.
  - **Mapa de avance del censo:** cada palma según las veces que fue visitada en el periodo cargado: **1ra entrada**, **2da entrada** (días distintos), **3ra o más** si las hay, y **sin intervenir**. Convenciones con hectáreas y porcentaje (proporcionales a las palmas sobre el área oficial de los lotes) y **Total intervenido** en lotes. Respeta programa, lote y operario. **⬇ Descargar imagen (PNG)** genera el mapa con título, convenciones, escala y norte. Las jornadas antiguas sin detalle de palmas no se pueden ubicar y se avisa cuántas palmas son.
  - **Incidencia actual PC:** casos vigentes ÷ palmas del lote. Clases ≤ 1 %, 1–2 %, 2–3 %, 3–4 % y > 4 %.
  - **Casos nuevos PC:** en el periodo cargado. Clases ≤ 3, 3–6, 6–9, 9–12 y > 12.
  - Es una superficie interpolada (IDW) a partir del valor de cada lote, pintada sobre toda la plantación (límite de `cartografia/plantacion.geojson`), con los lotes y sus nombres encima, escala y norte.
  - **Convenciones:** en incidencia, solo el color y el rango. En casos nuevos, el color, el rango y el número de casos de los lotes de cada rango.
  - Al lado aparece la lista de lotes ordenada de mayor a menor (un clic acerca el lote). Al acercar el mapa aparece cada palma con caso.
- **🧭 COORDINACIÓN Y SUPERVISIÓN DE LA LABOR** (gestión del personal): **Programador de censo de enfermedades** (ciclo de censo y asignación del personal), **Programador de cirugías** (abre el programador sobre el mapa; también con el botón ✚ CIRUGÍAS), Cirugía (indicadores), Calidad, Auditoría y Reportes.
- **🗄️ ANÁLISIS DE DATOS** (analistas de datos): Sincronización de los equipos.

Ver la sección 7.4 (reportes diarios, alertas, planificación, panel del día e IA).

## 2. Preparar el repositorio privado de datos

`SanidadData` ya está creado como privado y con README. La aplicación escribe allí la carpeta `jornadas/`. La carpeta `cartografia/` puede quedar como copia maestra; la aplicación ya no la descarga de allí.

## 3. Crear el token de acceso

1. Pulse su foto (arriba a la derecha) y luego **Settings**.
2. Entre a **Developer settings**, luego **Personal access tokens**, **Fine-grained tokens** y pulse **Generate new token**.
3. Complete los campos:
   - *Name*: `Sanidad Vegetal celulares`.
   - *Expiration*: por ejemplo, 1 año.
   - *Repository access*: **Only select repositories** → **`didpalmares/SanidadData`**.
   - *Permissions*: **Contents** con **Read and write**.
4. Pulse **Generate token** y copie el `github_pat_…`. Solo lo necesitará en el paso siguiente.

## 4. Crear usuarios y el paquete cifrado (administrador)

1. Abra **`https://didpalmares.github.io/Sanidad/admin.html`** en el computador. También puede abrir el archivo `admin.html` del paquete directamente en Chrome.
2. En la pestaña **Crear paquete nuevo**:
   1. Verifique el usuario `didpalmares`, el repositorio `SanidadData` y la rama `main`. Pegue el token y pulse **Probar token**.
   2. En **Cartografía**, seleccione a la vez `lotes.geojson` y `palmas.zip`, que están en `sanidad-datos-cartografia.zip`.
   3. En **Usuarios**, registre a cada operario con su usuario (por ejemplo `jperez`), su nombre completo, el rol y su contraseña. El botón 🎲 genera una contraseña segura. Debe existir al menos un **Administrador**.
   4. Pulse **GENERAR ARCHIVOS CIFRADOS**. Se descargan `acceso.json` y `carto.enc`.
   5. Opcional: pulse **Descargar credenciales (CSV)** para entregar las contraseñas. Hágalo de forma personal y borre el archivo después.
3. Suba los dos archivos al repositorio **`Sanidad`**, dentro de una carpeta **`datos/`**:
   1. Pulse **Add file** y luego **Create new file**, y escriba `datos/LEAME.md` con cualquier texto. Pulse **Commit changes**.
   2. Entre a la carpeta `datos`, pulse **Add file** y luego **Upload files**, arrastre `acceso.json` y `carto.enc`, y pulse **Commit changes**.

**Contraseñas:** el paquete cifrado es público, así que su seguridad depende de la contraseña. Use **mínimo 8 caracteres combinando letras y números**; la página de administración no acepta contraseñas más débiles. Las generadas con 🎲 tienen 10 caracteres.

### Modificar usuarios después
1. En `admin.html` entre a la pestaña **Modificar paquete existente**.
2. Cargue el `acceso.json` vigente e ingrese con un usuario administrador.
3. Desde allí puede **agregar usuarios**, **cambiar contraseñas**, **eliminar usuarios**, **cambiar el token** cuando venza, o **reemplazar la cartografía**.
4. Pulse **GENERAR ARCHIVOS ACTUALIZADOS** y suba los archivos a `Sanidad/datos/`, reemplazando los anteriores.

Los celulares toman los cambios la próxima vez que abran la aplicación con internet. Un usuario eliminado pierde la sesión en ese momento.

> **Revocación completa:** si se pierde un celular o una contraseña queda expuesta, haga tres cosas. Primero, **revoque el token** en GitHub y cree uno nuevo. Segundo, en **Crear paquete nuevo**, genere un paquete completo con el token nuevo y contraseñas nuevas; así se crea una llave de datos nueva. Tercero, súbalo a `datos/`. Todas las sesiones anteriores quedarán invalidadas.


**Módulo de usuarios** (`admin.html` → *Modificar paquete existente* → abrir con un usuario administrador): lista de todos los usuarios con resumen por rol y labor, búsqueda (usuario, nombre, cargo, identificación) y filtros. Por usuario: **Editar** (nombre, cargo, identificación, rol, labores censo/cirugía y rol en cirugía), **Contraseña** nueva, **Suspender / Reactivar** (no puede ingresar a la app ni al visor; sus datos se conservan) y **Eliminar**. **＋ Nuevo usuario** con todos los datos y contraseña generada. **Exportar lista (CSV)** sin contraseñas. Los cambios se aplican con **Generar archivos actualizados**: se descarga `acceso.json` (súbalo a `datos/`); las contraseñas que no se cambiaron siguen funcionando.

## 5. Publicar la aplicación y preparar cada celular

1. **Publicar:** suba al repositorio `Sanidad` el contenido de `sanidad-palma-v2-app.zip`: `index.html`, `admin.html`, `sw.js`, `manifest.webmanifest`, `GUIA.md`, `icons` y `src`. Además debe estar la carpeta `datos/` del paso 4.
2. **Abrir por primera vez (con WiFi):** abra `https://didpalmares.github.io/Sanidad/` en **Chrome**. Ingrese con usuario y contraseña. La cartografía se descifra en unos segundos y queda guardada en el celular.
3. **Instalar:** use **Menú → Instalar app**, o el menú ⋮ de Chrome → **Instalar app**.
4. **Voz sin internet:** *Ajustes → Sistema → Idiomas → Salida de texto a voz → Servicios de voz de Google → Instalar datos de voz → Español*.
5. **Mapa sin conexión:** con internet, recorra en el mapa los lotes de trabajo o use **Menú → Mapa sin conexión**.

Desde ese momento el operario trabaja **sin internet**: abre la aplicación, que ya tiene la sesión iniciada, planifica la jornada, censa y finaliza. En cuanto el celular tiene internet (WiFi o datos móviles), la información pendiente se sincroniza sola.

## 6. Trabajo en campo

### Planificar e iniciar la jornada
1. Pulse el botón naranja **INICIAR** de la barra inferior.
2. Elija los lotes. Puede tocarlos en el mapa (se marcan en naranja) o buscarlos por código o programa. Se permiten varios lotes en un mismo día.
3. Para cada lote, ajuste el **rango de líneas** que va a censar. Por defecto vienen todas.
4. Pulse **INICIAR JORNADA**. El evaluador queda registrado automáticamente con el nombre del usuario que ingresó.
   - Desde ese momento se **guarda el recorrido (track)**: aparece el indicador rojo **REC**, el tiempo, los kilómetros y el avance del censo.
   - Solo se cargan las palmas elegidas. En amarillo aparecen las pendientes por censar.

### Censar
- **CERCANA**: muestra un **círculo de 20 m** en el mapa y la **lista de palmas de la jornada dentro de ese radio**, ordenadas por distancia, con filtro por línea y opción «solo pendientes». Toque la palma que va a diagnosticar. El radio lo ajusta el administrador.
- **Elegir la palma a diagnosticar (tres formas):**
  1. **Tocar el punto de la palma** en el mapa.
  2. **Tocar la etiqueta** que aparece sobre cada palma al acercar el mapa (zoom 20: «L3 · P14»; zoom 21: «IT43 · L3 · P14»). Las etiquetas con borde naranja están a 20 m o menos de usted; las tenues, más lejos.
  3. Botón **CERCANA**: lista de palmas a 20 m o menos, con filtro por línea y «solo pendientes».
  - **Regla:** solo se puede **registrar un diagnóstico nuevo** en palmas a **20 m o menos** del operario (radio configurable por el administrador) y con GPS activo. Si la palma está más lejos, la ficha muestra la distancia y el botón «Ver palmas a 20 m o menos».
  - **Editar:** un diagnóstico ya registrado (y no sincronizado) solo se puede **corregir estando a 20 m o menos** de la palma y con GPS. Desde más lejos se abre en **solo lectura** con el aviso «Para editar este diagnóstico debe estar a 20 m o menos de la palma», y la ficha muestra «Ver diagnóstico de hoy · para editar acérquese a 20 m».
- **Secuencias por lote y desplazamientos:** la **labor** empieza con la primera calle trabajada (o el primer diagnóstico) y termina con la última palma. Se distinguen tres desplazamientos:
  - **Desplazamiento inicial:** del inicio de la jornada al inicio de la labor. Se informa aparte; no es tiempo efectivo de un lote.
  - **Desplazamiento entre lotes:** de la última palma de un lote a la primera del siguiente. Se **suma a la secuencia del lote al que llega** (su hora de inicio es el final del lote anterior), se muestra en la columna *Despl. entre lotes* y **cuenta como tiempo efectivo**.
  - **Desplazamiento final:** de la última palma al fin de la jornada. Se informa aparte; no es tiempo efectivo de un lote.
  Cada bloque de trabajo en un lote abre una secuencia (1 RI01, 2 RI02, 3 RI01…), con hora de inicio y fin, tiempo total, desplazamiento entre lotes, paradas, **tiempo efectivo** (total − paradas), **velocidad de caminata**, palmas visitadas, hectáreas y diagnósticos. La barra de la jornada muestra la secuencia, el lote, el tiempo efectivo y la **velocidad de caminata** (km ÷ horas en movimiento, sin paradas). El resumen final, el GeoJSON (`secuencias`, `tiempos`, `velocidad_kmh`) y el visor traen el detalle.
- **Colores de las palmas diagnosticadas:** uno por enfermedad principal (PC rojo, PE morado, DBP naranja, Anillo rojo vino, Cercospora café, Deficiencias lima, Espontánea cian, Hoja pequeña índigo, Mal de juventud rosado, ML negro, MS azul, Palma amarilla oliva, Pestalotia verde azulado, Rayo blanco, Yarumo verde oscuro); si la palma está **de alta**, verde brillante.
- **Reproducción del recorrido:** las palmas visitadas aparecen a medida que avanza el operario, con su contador (app y visor).
- **Fotos:** el botón «📷 Tomar o adjuntar foto» abre la **cámara dentro de la app** (se pueden tomar varias seguidas y pulsar LISTO; 🖼 abre la galería). Las fotos se guardan a 1280 px. Así no se abre la cámara del sistema, que en celulares con poca memoria (por ejemplo Xiaomi Redmi con 4 GB) hacía que Android cerrara el navegador y se perdiera la foto.
- **Segundo plano:** al iniciar la jornada la app muestra el aviso persistente «Jornada en curso» en la barra de notificaciones (tocarlo vuelve a la app). Si la app estuvo más de 1,5 minutos en segundo plano, al volver avisa por voz que el recorrido pudo cortarse. Una aplicación web no puede registrar GPS con la app cerrada o la pantalla apagada: mantenga la app abierta y la pantalla encendida (la app la mantiene encendida sola).
- **Mensajes de voz:** al pulsar **Iniciar jornada** la app dice el mensaje motivacional de Palmas de Tumaco («Buenos días. Hoy inicia una nueva jornada…»), y al **finalizar**: «Muchas gracias por su labor. Feliz resto de día». Mientras suenan, los avisos de la guía no los interrumpen.
- **🔊 Guía por voz** (botón flotante): anuncia «Lote I T 43, línea 3, palma 14» al llegar a 2 m o menos de la palma. Si la palma ya fue censada, también lo dice.
- **REGISTRAR DIAGNÓSTICO** (formulario *Ramificación V6* de la plantación, 30 ramas, en `src/Formulario_Sanidad_RamificacionV6.xlsx`):
  1. **Nivel 1 · Enfermedad principal** (una sola): PC, PE, DBP, Anillo rojo, Cercospora, Deficiencias, Espontánea, Hoja pequeña, Mal de juventud, Marchitez letal, Marchitez sorpresiva, Palma amarilla, Pestalotia, Rayo y Yarumo.
  2. **Nivel 2 · Opción** (una sola), solo si la enfermedad la tiene (por ejemplo PC INICIAL, CRATER, PE PARTIDA, YARUMO EN CALLE).
  3. **Nivel 3 · Enfermedad**: **automático** según los niveles anteriores (caso nuevo o seguimiento). CRATER existe en ambos: si la palma ya tiene un diagnóstico de PC en el celular es *Seguimiento PC*; si no, *PC caso nuevo*.
  4. **Nivel 4 · Síntomas**: la **única selección múltiple**; se muestran solo los de la rama elegida (si hay uno solo, queda marcado).
  5. Campos de la rama, **respuesta única y obligatoria** cuando aplican: estado del hongo (solo PE), cirugía, producción, raíces buenas y transitabilidad. Observación (texto) y fotos. Se muestra la fuente técnica de la rama.
  - El **estado** (color en el mapa) se asigna solo: enferma (caso nuevo o activo), en recuperación, de alta, erradicada u otra novedad (espontánea, yarumo, rayo).
  - En cada jornada hay un diagnóstico por palma, que puede corregirse mientras no se haya sincronizado. Los diagnósticos hechos con el formulario anterior se conservan y se muestran como tales.
- La aplicación **no permite crear palmas ni lotes**: solo se trabaja sobre la cartografía oficial.
- Desde el botón **JORNADA** puede ver el avance por lote, **agregar lotes**, ver el recorrido hasta el momento o **FINALIZAR JORNADA**.
- **FINALIZAR JORNADA** (censo y cirugía) se debe **mantener presionado 2 segundos**: una barra se llena sobre el botón y el celular vibra; un toque corto no finaliza y muestra un aviso. Después se pide la confirmación.
- **Diagnóstico por voz (manos libres, modo dictado):** botón 🎙 (a la derecha, bajo la guía por voz). En la APK usa el motor **Vosk** dentro del celular (la primera vez descarga el modelo de voz en español, unos 40 MB); en el navegador usa el reconocimiento de voz de Chrome. Frente a la palma diga **«realizar diagnóstico»**; la app dice la palma (a 20 m o menos) y «Dicte», y **no pregunta nada**: el operario dicta todo seguido y la app marca el formulario mientras escucha (pitido agudo = entendido; grave = no reconoció ningún campo). Ejemplo: *«Pudrición de cogollo, PC inicial. Síntomas manchas necróticas. Cirugía no. Producción sí. Transitabilidad transitable. Observación hojas amarillas. Tomar foto. Guardar foto. Registrar diagnóstico.»*
  - La **enfermedad** y su **opción** se dicen por su nombre; los **síntomas** después de la palabra «síntomas» (basta el comienzo del nombre); los demás campos con su nombre y la respuesta: «cirugía no», «producción sí», «raíces sí», «hongo …», «transitabilidad poco transitable». Lo que va después de **«observación»** es texto libre.
  - Para **corregir**, se vuelve a decir el campo («cirugía sí»). **«Resumen»** lee lo marcado; **«cancelar»** cierra sin guardar.
  - **«Tomar foto»**, **«guardar foto»**, **«repetir foto»** manejan la cámara sin tocarla.
  - Con **«registrar diagnóstico»** la app **pregunta solo lo que falte** (y la foto si no hay) y, al guardar, dice como validación: «Se registró la palma 14, línea 3, del lote IT01. Enfermedad: …. Diagnóstico: …».
  - El formulario se puede seguir llenando con el dedo en cualquier momento.
- **Solo se inicia jornada dentro de la plantación.** Al tocar **Iniciar** (censo o cirugía) la app verifica con el GPS que el operario esté dentro del límite de la plantación (línea amarilla discontinua en el mapa). Por fuera, muestra y dice: «No se puede iniciar la jornada porque usted está por fuera de la plantación (a X m del límite)». Sin señal GPS pide esperarla. En el borde se tolera la precisión del GPS (entre 5 y 25 m). Si aún no se ha publicado el límite, no hay restricción.
- **Una jornada en curso solo la continúa o la finaliza su dueño.** Si otro usuario ingresa en ese celular, la app le avisa y vuelve a pedir el ingreso con el usuario de la jornada. Solo un **administrador** puede cerrarla, escribiendo **FINALIZAR** (queda registrado como cierre por administrador).

### Marcación por lote, transitabilidad y finalizar (método predeterminado desde la versión de noviembre de 2026)
- **Método «marcación» (lotes con líneas), buffer 10 m (antes 8 m):** con la marcación activa cuentan **solo las palmas de las dos líneas de la calle donde camina el operario**, a **10 m o menos**, con el operario dentro del polígono del lote. La calle se identifica como en el método por calle: la línea más cercana y su vecina del lado del operario; si va casi encima de una línea conserva la calle anterior. **Nunca cuenta las líneas de la calle vecina**, aunque queden dentro de los 10 m. Al cambiar de calle, la nueva se confirma con 2 puntos GPS seguidos (el paso por la cabecera no marca otras líneas). Con 4,5 m (versión anterior) se perdía la línea del frente cuando el operario se corría: en 26 jornadas reales, 8 m por calle cuenta 38.861 palmas frente a 25.596 con 4,5 m (método por calle: 39.415). Las terrazas siguen con su buffer (8 m) y no piden marcación. El buffer se cambia en *Ajustes › Buffer de marcación* (administrador); el método anterior (*por calle*) se puede elegir en *Ajustes*.
- **Entrada al lote:** 3 puntos GPS seguidos dentro del polígono de un lote programado.
- **Transitabilidad:** la primera vez que entra a cada lote se pregunta **una sola vez**: *Transitable / Poco transitable / No transitable*, antes de la marcación. No se pregunta al salir ni al finalizar. **Ya no se pregunta en el diagnóstico**: cada diagnóstico hereda la transitabilidad del lote.
- **Inicio de la marcación (obligatoria):** al entrar al lote sale la ventana *Marcación obligatoria* con **▶ MARCAR** (o diga **«marcar»** con la voz activada). No hay «Todavía no»; si cierran la ventana vuelve a salir a los pocos segundos. Cuenta **desde la entrada al lote**, no desde el toque: lo recorrido antes de tocar queda en espera y se suma al iniciar.
- **Fin de la marcación:** sola a los **90 s fuera del lote**; a mano manteniendo **2 s** el botón **■ MARCANDO** o diciendo **«finalizar marcación»**; sola al finalizar la jornada. Al volver a entrar al lote pide marcar otra vez.
- **Reporte y visor:** cada tramo queda con lote, hora de entrada, hora de inicio de la marcación, hora de fin, minutos, cómo inició (botón / voz / no marcó) y cómo terminó (botón, voz, salió del lote, fin de la jornada). El visor lo muestra en **Marcación por lote** (detalle de la jornada y pestaña *Lotes*), junto con la **Transitabilidad** (lote, transitabilidad y hora de entrada).
- **Finalizar la jornada:** el botón **Finalizar** pide confirmación **dentro de la App** y muestra el avance **paso a paso** (detener el registro, cerrar la marcación, leer el recorrido, calcular palmas, paradas, secuencias, comparativo, acumulado y guardar). Cada paso tiene **tiempo límite**; si un paso falla, la jornada **se cierra igual** y el error queda en el reporte (`errores_cierre`) y en el visor.
- **Bajar volumen sostenido 10 s (APK 1.0.11):** finaliza la jornada aunque la pantalla esté bloqueada, sin confirmación. Vibra al empezar, a los 5 s y al finalizar.
- **Acumulado por línea:** al finalizar se muestra, por cada línea de cada lote, las palmas visitadas, los diagnósticos y su conteo **por enfermedad principal** y **por estado**, más los totales por enfermedad y por estado. Va en el reporte de la jornada (`acumulado_lineas`) y en el visor (detalle de la jornada y pestaña *Lotes*, con CSV).

### Fecha y hora reales (GPS)
- Todo se registra con la **fecha y hora reales**, no con las del celular: inicio y fin de la jornada, puntos del recorrido, diagnósticos, marcación y transitabilidad.
- **APK 1.0.12 en adelante:** la hora sale del **GPS (satélites)**: al abrir la App, cada 5 minutos y con cada punto del recorrido. El recorrido nativo guarda la hora del GPS aunque el celular tenga otra.
- **Sin GPS o en el navegador:** se usa la hora del servidor cuando hay internet.
- **Alerta:** si el celular está **adelantado o atrasado más de 10 minutos**, sale un aviso rojo fijo con la fecha y hora del GPS y cómo corregirla (*Ajustes › Fecha y hora › Fecha y hora automáticas*). **No bloquea la labor**: se puede seguir trabajando normal y todo se guarda con la fecha y hora del GPS. A los 10 s queda como un indicador pequeño con la fecha y hora del GPS y el desfase (tocándolo se ve completa); voz y vibración una sola vez.
- Si la jornada empezó antes de conocer la hora real, su hora de inicio se corrige sola. El desfase queda en el reporte de la jornada (`reloj_desfase_min`, `reloj_fuente`) y el visor lo avisa en el detalle de la jornada.

### Palmas visitadas y hectáreas recorridas (automático)
- **Qué cuenta (método por calle, anterior):** la aplicación identifica en qué **calle** está el operario, es decir, entre qué **par de líneas** camina, y cuenta como **visitadas** las palmas de **esas dos líneas** a la altura por donde pasa (media distancia entre palmas hacia adelante y hacia atrás). No hace falta que el operario las marque; el diagnóstico se registra solo para la sanidad.
- **Cómo identifica la calle:** cada ~2 m del recorrido busca la línea más cercana (distancia perpendicular a la línea, no a la palma) y luego la línea vecina del mismo lote que queda del lado del operario. Si el operario va casi encima de una línea (menos de 1,5 m), conserva la calle anterior para evitar saltos por ruido del GPS. En el borde del lote, donde no hay línea vecina, cuenta solo la línea del borde. Si el operario está a más de 6 m de cualquier línea (vías, canales, zonas sin palma), no cuenta nada.
- **Palmas del inicio y del final de la calle (cambio de calle):** al entrar o salir de una calle por la cabecera, el GPS pasa un momento entre las puntas de las líneas y la primera (o última) palma quedaba asignada a la calle vecina, en espera, y se descartaba. Ahora, si la palma contigua de la **misma línea** (a 1 o 2 posiciones) se trabajó en la calle y el recorrido pasó a **no más del buffer** (8 m en terrazas; dentro del polígono del lote), la palma de la punta también se cuenta, hasta 2 palmas por punta. Por una **vía o sendero** no se marca nada por sí solo: hace falta que la palma contigua de esa línea se haya trabajado. En 35 jornadas reales (23–25 nov.) las palmas que el operario pasó a menos de 5 m sin marcar bajaron de 775 a 114.
- **Tolerancia:** soporta desviaciones laterales del GPS de hasta media calle (unos 3,9 m) sin contar líneas de calles vecinas ni perder la línea del frente. En pruebas con desvíos de 0, 2, 3 y 3,7 m hacia cualquier lado, contó siempre las dos líneas correctas; el buffer de 5 m perdía la línea opuesta desde 2 m de desvío.
- **Tipos de lote:** la aplicación clasifica cada lote automáticamente al cargarlo, según su cartografía:
  - **Lineal:** todas las palmas tienen línea → método por calle.
  - **Terraza** (siembra por curvas de nivel): las palmas no tienen línea (línea 0) o un mismo número de línea agrupa varias filas → se cuentan las palmas a **5 m o menos del recorrido** (buffer), porque no hay un par de líneas que definan la calle.
  - **Mixto:** las palmas con línea válida se cuentan por calle y las de terraza por buffer, en el mismo recorrido.
  - Una línea se considera de terraza cuando, en promedio, cada palma tiene más de 2,6 palmas de la misma línea a 10,5 m o menos (una fila real tiene unas 2). Con la cartografía actual: **268 lotes lineales, 22 de terraza** (RI02–RI07, RI12–RI14, RI19–RI23, RI26–RI33) **y 1 mixto** (IS03, con 79 palmas sin línea). Los lotes con líneas curvas pero numeradas fila por fila (por ejemplo IT33) se tratan como lineales, porque la dirección de la línea se toma localmente de las dos palmas más cercanas.
  - El resumen por lote indica «terraza» o «mixto», y los datos sincronizados lo guardan en `tipo_lote`.
- **Método alternativo (buffer):** cuenta las palmas a 5 m o menos del recorrido. El administrador puede elegirlo en *Configuración*. Para evaluar, **cada jornada guarda también el resultado con buffer** en `comparativo_buffer` (palmas, ha y detalle por lote), y el resumen lo muestra al final de la tabla.
- **Solo cuenta la labor, no los desplazamientos:** una calle se confirma como trabajada cuando el operario avanza **22 m o más a lo largo de ella** (y pasa al menos 3 palmas), **dentro del polígono del lote** (tolerancia de 2 m por el GPS). Las palmas que toma al caminar por senderos o bordes fuera del lote, al cruzar cabeceras de líneas o al desplazarse hacia o entre lotes quedan provisionales 90 s y se descartan; no cuentan como visitadas aunque el lote esté en la programación. Una vez confirmada, la calle sigue abierta 10 min (pausas, ida y vuelta).
- **Solo lotes programados:** se cuentan las palmas de los lotes de la jornada (selección inicial y lotes agregados). Para contar otro lote, agréguelo a la jornada.
- **Regla del 90 % (existencia 0):** los vacíos y palmas muertas (existencia 0) no exigen que el operario llegue a ellos. En cada línea se toma el **tramo entre la primera y la última palma viva visitada**; si en ese tramo visitó el **90 % o más de las palmas vivas**, los sitios de existencia 0 del tramo se completan automáticamente como visitados y suman a la hectárea (`sitios_vacios_regla90`). Si el tramo llega a la primera o a la última palma viva de la línea, también se completan los vacíos de esa punta. En terrazas la regla se aplica al conjunto de palmas sin línea del lote.
- **Aviso de palma saltada:** si en una línea queda una palma viva sin visita y las dos siguientes, en el sentido de la marcha, sí quedan visitadas (con la anterior también visitada, o siendo la primera o la última palma viva de la línea), la App avisa con voz, doble pitido, vibración y mensaje en pantalla: «Atención: palma pendiente por visitar. Lote …, línea …, palma … No se registró la visita, regrese a ella.» El mapa centra la palma. Cada palma se avisa una sola vez por jornada; no aplica a vacíos (existencia 0) ni a terrazas.
- **Formulario de diagnóstico:** las preguntas se agrupan con bandas de color numeradas: 1 Diagnóstico (niveles 1 a 3), 2 Síntomas, 3 Condiciones de la palma, 4 Observación y fotos. Los grupos 2 y 3 aparecen al elegir la enfermedad.
- **Hectáreas recorridas** = palmas visitadas ÷ **115 palmas/ha**, por lote.
- **Avance del lote** = palmas visitadas ÷ **palmas totales del lote** (todos los sitios de la cartografía, existencia 0 y 1). Se ve en la barra de la jornada («AVANCE»), en el panel de la jornada por lote, en el resumen final (columnas *Total lote* y *Avance*) y en la pestaña *Lotes* del visor, donde se cuentan las palmas distintas sin repetir entre jornadas.
- **Incidencia de PC del lote** = casos de PC ÷ palmas totales del lote (existencia 0 y 1). Cuenta el último diagnóstico de cada palma con Nivel 1 = PC y **excluye los casos en recuperación** (y los dados de alta). Está en *Datos › Resumen* de la App y en la pestaña *Lotes* del visor.
- **Desplazamiento entre lotes en la fila del lote:** la secuencia del lote al que llega muestra *Inicio* (fin del lote anterior), *Inicio labor* (primera palma), *Despl. entre lotes*, *T. labor* y *T. total* = desplazamiento + labor.
- **En el mapa:** las palmas se dibujan como puntos con los colores de siempre: amarillo pendiente, **cian** visitada y el color de la enfermedad con diagnóstico. El operario es una **flecha de navegación con haz** que gira hacia donde camina (el rumbo se actualiza cada 3 m; quieto conserva el último). Igual en la reproducción del visor. Las **paradas** se muestran como una etiqueta con el símbolo de pausa y los minutos (naranja sin actividad, azul con diagnóstico).
- **Pantalla en movimiento o fija:** el botón de la persona (encima de los controles del mapa) alterna **SIGUE** (el mapa mantiene centrado al operario mientras camina) y **FIJA** (el mapa no se mueve solo). Si se mueve el mapa con el dedo en modo SIGUE, el seguimiento se pausa 20 s y vuelve solo. La preferencia queda guardada; las jornadas nuevas empiezan en SIGUE. En el visor, la reproducción tiene la casilla **Seguir al operario**.
- **En el panel superior:** hora de **inicio**, palmas **visitadas** y **ha** en vivo.
- **En los resúmenes:** la jornada y su resumen final muestran **hora de inicio y fin**, duración, km, ha y la tabla **por lote** (palmas visitadas, ha y diagnósticos).
- **Ajustes:** el método, la densidad y el buffer los define el administrador en *Configuración* y se aplican a las jornadas nuevas.
- **Saltos del GPS:** los tramos con saltos de más de 50 m no se cuentan como área recorrida.

### Paradas (tiempos de espera)
- **Qué es una parada:** se registra **automáticamente** cuando el operario permanece **5 minutos o más dentro de un radio de 20 m**. El radio absorbe el error normal del GPS.
- **Datos de cada parada:** hora de inicio y fin, **duración**, lote, ubicación y **tipo**:
  - 🔵 **con diagnóstico:** se registraron diagnósticos durante la parada, es decir, trabajo en una palma.
  - 🟠 **sin actividad:** detenido sin registrar diagnósticos.
  - ⚪ **sin señal GPS:** no llegaron puntos durante varios minutos y el operario reapareció en el mismo sitio, por ejemplo con la pantalla apagada.
- **En vivo:** el panel superior muestra el número de paradas y el tiempo acumulado. Mientras el operario está detenido, el panel se resalta en **ámbar** con «⏸ minutos».
- **En el mapa:** las paradas aparecen como marcadores con su duración; al tocarlos se ve el detalle. También aparecen en la **reproducción del recorrido**.
- **En el resumen:** la jornada muestra la **tabla de paradas** y el tiempo **en paradas** frente al tiempo **en movimiento**. La tabla por lote incluye las paradas y sus minutos.
- **Ajustes:** el radio y el tiempo mínimo los define el administrador en *Configuración*.

### Base de datos y recorridos
- **Descargar recorridos:** en *Datos › Jornadas* cada jornada tiene *Descargar recorrido (GeoJSON)* y *KML (Google Earth)*. En *Menú › Exportar › Mis recorridos* se descargan todos los recorridos del usuario registrados en el celular: GeoJSON (trazado, paradas, diagnósticos y resumen), KML o puntos GPS en CSV.
- **Incidencia de PC:** en *Datos › Resumen* (columnas Casos PC e Incid. PC junto al lote) y en el visor (tarjeta en *Resumen* y columnas junto al lote en *Lotes*).
- **DATOS → Diagnósticos**: tabla con filtros por jornada, lote, estado y sincronización, búsqueda y orden por columna. 🔒 indica sincronizado y ⏳ pendiente.
- **DATOS → Jornadas y recorridos**: cada jornada con su duración, kilómetros, puntos y diagnósticos. El botón **▶ Reproducir recorrido** muestra el track animado con hora, distancia y diagnósticos que aparecen en el momento en que se registraron. Tiene velocidades de ×10 a ×300 y una barra para adelantar o retroceder.
- **DATOS → Resumen por lote**: avance e incidencia, calculada como (enfermas + en tratamiento) / evaluadas.

### Batería de la jornada
- La App guarda el **nivel de batería al iniciar y al finalizar** cada jornada (cualquier labor), y si el celular se cargó en el intermedio. Calcula el **consumo** (puntos de %) y el **consumo por hora** (%/h).
- Se ve en el **resumen final** de la jornada, en el **detalle de la jornada del visor** y en el **reporte diario**: columna «Batería» por operario en el PDF y en el reporte interactivo; en el Excel, «Batería inicio %», «Batería fin %», «Consumo batería %» y «Batería %/hora».
- Si el celular se cargó durante la jornada, se marca «(se cargó)» y no se calcula el consumo.

### Modo jornada y modo ahorro (APK 1.0.9 en adelante)
- **Modo jornada:** al iniciar la jornada (cualquier labor):
  - se ocultan los botones que no son de la labor. «Datos» se cambia por **«Ahorro»** y el menú queda solo con *Jornada en curso* y *Pantalla bloqueada*;
  - no se puede abrir otra labor, la sincronización ni otras pantallas hasta finalizar;
  - en la APK la **App queda fijada** (fijación de pantalla de Android): no se puede ir al inicio ni abrir otras apps. La primera vez Android pide confirmar «Fijar la app»; si no aparece, active *Ajustes › Seguridad › Fijar aplicaciones*. Al finalizar la jornada se libera sola. Si alguien la desfija, se vuelve a fijar al regresar a la App.
- **Botón de encendido:** la App se muestra encima de la pantalla de bloqueo. Si el operario presiona el botón de encendido, la pantalla se apaga un instante y se vuelve a encender sola con la App en **modo ahorro**. Si el celular no tiene PIN ni patrón, tampoco queda la pantalla de bloqueo. Android no deja que una App anule el botón de encendido; por eso la App enciende la pantalla de nuevo.
- **Modo ahorro:** pantalla negra con el **brillo al mínimo**, que no responde a toques accidentales. El GPS, el registro del recorrido, la guía por voz, la vigilancia y las alertas siguen funcionando. Muestra el tiempo, los km, las palmas visitadas y la precisión del GPS.
  - **Entra:** solo, a los **60 s sin tocar la pantalla** (no si hay un formulario u hoja abierta), con el botón **«Ahorro»** o al presionar el **botón de encendido**.
  - **Sale:** manteniendo presionado el botón **Desbloquear 2 s** o **subiendo el volumen durante 2 s**. En ahorro el volumen no cambia. Una **alerta de palma pendiente** desbloquea la pantalla sola.

### Registro con la pantalla bloqueada (APK)
- **Registro protegido (APK 1.0.8 en adelante):** el GPS lo graba un servicio propio de la APK (notificación «Jornada en curso», CPU activa) que **guarda cada punto en el celular**. Si Android duerme o cierra la App con la pantalla bloqueada, al volver la App **recupera todos los puntos** con su hora real: el recorrido queda completo, sin líneas rectas.
- **Vigilancia cada minuto:** una alarma del sistema (funciona aun con el celular en reposo) revisa el registro cada 60 s:
  - si pasa **más de 1 minuto sin GPS**, el celular **vibra fuerte, avisa por voz** («el recorrido no se está grabando») y muestra una alerta, aunque esté bloqueado; se repite cada minuto hasta que vuelva el GPS. Si la ubicación del celular está apagada, lo dice;
  - si **Android cerró el registro**, lo **reanuda solo** (requiere ubicación «Permitir todo el tiempo»); si no puede, avisa para que el operario toque la alerta y vuelva a la App.
  - Así un corte se detecta en **1 a 2 minutos**. Mientras haya jornada, Android muestra el ícono de alarma (⏰) en la barra: es la vigilancia.
- **Vibración de confirmación (opcional):** en *Menú › Pantalla bloqueada*, «Vibración corta cada minuto mientras graba»: el celular vibra suave cada minuto solo si el recorrido se está grabando.
- **Cortes y equipo en la jornada:** cada jornada guarda el **equipo** (APK o navegador, marca, modelo, versión de Android, si tiene registro protegido y ubicación «todo el tiempo») y los **cortes del GPS** de más de 90 s con hora, minutos y **causa** (Android cerró el registro, sin señal de GPS, ubicación apagada, sin permiso…). En el **visor** los cortes se dibujan **punteados en gris** (no son camino recorrido) y el detalle de la jornada los lista con su causa y el equipo.
- Límite: si el fabricante **fuerza el cierre** de la App (limpieza de Xiaomi/Samsung sin las exenciones), Android borra también la alarma: por eso siguen siendo necesarias las opciones de *Pantalla bloqueada*.
- Con una APK anterior (sin registro protegido) se mantiene el método anterior: servicio de ubicación en primer plano (notificación «Jornada en curso») y CPU activa (bloqueo parcial) hasta finalizar.
- Al iniciar la jornada, si Android aún limita la App, aparece **«Registro con la pantalla bloqueada»** con botones para: batería **sin restricciones**; en Xiaomi/Redmi/POCO, **Inicio automático**, **Ahorro de batería: Sin restricciones** y **bloquear la App en recientes** (candado); y los permisos de ubicación. También está en *Menú › Pantalla bloqueada*.
- Los huecos de señal de más de 90 s no barren palmas en línea recta.
- En el **navegador** (sin APK), Android detiene el GPS con la pantalla bloqueada; la App lo advierte y ofrece descargar el APK.

## 7. Sincronización y bloqueo

**Regla: una jornada, una sincronización.**
- **La jornada en curso nunca se envía.** Solo se sincronizan jornadas **finalizadas** (con hora de fin) que no sean la jornada activa; justo antes de enviar cada una se vuelve a verificar. Los diagnósticos se pueden corregir mientras la jornada no se haya sincronizado.
- **Al finalizar la jornada**, en cuanto el celular tenga **internet (WiFi o datos móviles)**, se envía la **jornada completa** en un solo envío. Si no hay conexión, se reintenta sola al recuperarla, al abrir la app y cada 5 minutos. El administrador puede limitarlo a WiFi en *Configuración*.
- **Escalonamiento:** para que los 120 celulares no envíen al mismo tiempo, cada uno espera un **turno aleatorio de 0 a 10 minutos**. El botón *Sincronizar ahora* envía de inmediato.
- **Pausas de GitHub:** si GitHub pide esperar por exceso de solicitudes, la aplicación respeta la pausa y **reintenta sola**. El indicador de la cabecera muestra «Espera».
- **Bloqueo:** una vez enviada, la jornada queda **🔒 bloqueada**: sus diagnósticos no se pueden editar ni eliminar.

**Capacidad:** cada jornada usa **5 escrituras** en GitHub (4 si no tiene fotos). Con 120 operarios son unas 600 escrituras al día. El escalonamiento y los reintentos las distribuyen dentro del límite de GitHub de 500 por hora.

### Qué queda en GitHub

```
SanidadData/
└── jornadas/
    └── 2026-11-09/
        ├── 20261109-0816-5aec06.geojson      ← jornada completa (un solo archivo)
        └── 20261109-0816-5aec06_fotos.zip    ← todas las fotos de la jornada
```

**Contenido del `.geojson`:**
- Encabezado `"jornada"`: evaluador, usuario, dispositivo, **fecha, hora_inicio, hora_fin, duracion_min**, km, **ha_recorridas, palmas_visitadas, densidad_palmas_ha, metodo (calle_entre_lineas o buffer), comparativo_buffer, n_paradas, minutos_paradas, minutos_movimiento**, número de diagnósticos y de fotos, nombre del ZIP de fotos y versión de la aplicación. Incluye también **`por_lote`**, con lote, palmas_visitadas, palmas_existentes, sitios_vacios, ha, diagnosticos e ids_palmas_visitadas.
- **Puntos** con `tipo = diagnostico`. Cada uno lleva `palma_id`, `lote`, `linea`, `palma`, `estado`, `problemas`, `p_PC`… (1/0), `grado_pc`, `severidad`, `sintomas`, `accion`, `observaciones`, `fotos` (nombres dentro del ZIP), `gps_precision_m`, `dist_gps_palma_m`, `creado` y `sincronizado`.
- **Línea** con `tipo = recorrido`: el track, con la hora y la precisión de cada vértice.
- **Puntos** con `tipo = parada`: n, hora_inicio, hora_fin, duracion_min, lote, clase (con diagnóstico / sin actividad / sin señal GPS) y diagnosticos.

**Uso en QGIS:** al abrir el `.geojson`, QGIS ofrece dos subcapas, una de puntos (diagnósticos) y otra de líneas (recorrido). Para consolidar varias jornadas, use *Vectorial → Herramientas de gestión de datos → Combinar capas vectoriales*.

**Recuperar mi historial** (menú → *Recuperar mi historial*): si el operario cambia de celular o reinstala la app, descarga a ese celular **sus propias jornadas ya sincronizadas** en `SanidadData` (diagnósticos, recorrido, paradas y, si lo marca, las fotos) para el rango de fechas que elija (máximo un año). Las jornadas descargadas quedan en **solo lectura** y no se vuelven a enviar; las que ya estaban en el celular no se modifican. La app reconoce las jornadas del usuario por el mensaje del envío (desde esta versión incluye `u:usuario`; las anteriores, por el nombre del evaluador) y confirma el usuario dentro de cada archivo.

## 7.1 Visor web (administración)

- **Filtros de selección múltiple:** Programa, Operario, Lote, Estado y **Enfermedad principal, Opción de la enfermedad (si aplica) y Tipo de seguimiento**. Cada filtro abre una lista con buscador, botón *Todos* (quita el filtro), *Marcar los visibles* (marca lo que muestra la búsqueda), casillas para elegir varias opciones y *solo este* para una sola. Sin nada marcado = Todos. Los lotes se limitan al programa elegido; Opción de la enfermedad muestra las de la enfermedad principal elegida y Tipo de seguimiento las de la opción elegida. Los filtros de enfermedad y estado aplican a los diagnósticos; los demás, a jornadas, recorridos, secuencias y diagnósticos.
- **Dirección:** `https://didpalmares.github.io/Sanidad/visor.html` (también desde el menú de la app: **Visor web**, visible para administradores y supervisores).
- **Acceso:** mismo usuario y contraseña de la app. Solo ingresan usuarios con rol **Super administrador**, **Administrador**, **Analista de datos** o **Supervisor**; los operarios reciben un aviso. Los roles se asignan en `admin.html`.
  - *Administrador*, *Analista de datos* y *Supervisor* ven los tres módulos (📊 Gerencia, 🧭 Coordinación y 🗄️ Datos) y ✚ Cirugías. En la app de campo, el supervisor funciona como operario.
  - El *Analista de datos* tiene los **mismos permisos que el administrador** en el visor, en la app y en `admin.html`.
  - El *Super administrador* tiene el **control total**: todos los permisos del administrador y, además, es el único que puede crear, editar, suspender o eliminar las cuentas privilegiadas (administradores, analistas de datos y super administradores), cambiarles la contraseña o asignar esos roles, y cambiar el token o el repositorio.
    - Mientras no exista un super administrador, cualquier administrador puede asignar ese rol, para crear el primero.
    - Siempre debe quedar al menos uno activo. Se recomienda tener **dos**, para no perder el control si uno olvida su contraseña.
- **Qué muestra:** todas las jornadas sincronizadas en el rango de fechas elegido (Hoy, 7 días, 30 días, Este mes o fechas libres, máximo un año):
  - **Mapa:** lotes, recorridos (un color por operario), diagnósticos por estado, paradas y, desde zoom 17, las palmas de la cartografía coloreadas con su último diagnóstico.
  - **Resumen:** jornadas, operarios, lotes, ha recorridas, palmas visitadas, km, diagnósticos, enfermas, fotos, tiempo en paradas, ha por operario-día, diagnósticos por estado, problemas más frecuentes y comparativo *por calle frente a buffer*.
  - **Jornadas:** tabla ordenable; al tocar una se ve su detalle por lote y se **reproduce el recorrido** (×30 a ×600).
  - **Secuencias:** una fila por operario, jornada, secuencia y lote, con inicio, fin, tiempo total, paradas, tiempo efectivo, palmas, ha y diagnósticos; totales del periodo y CSV. Las jornadas sincronizadas antes de esta versión se reconstruyen con el recorrido (sin palmas por secuencia).
  - **Lotes** y **Operarios:** totales del periodo (operarios con tiempo total, paradas y tiempo efectivo); al tocar una fila se filtra por ese lote u operario.
  - **Filtro de Programa** (IT, IS, RI, CU…), además de operario, lote y estado.
  - **Diagnósticos:** tabla con estado y problemas; al tocar uno se ubica en el mapa y se pueden **ver sus fotos** (se descargan del ZIP de la jornada solo cuando se piden).
  - **Exportar:** GeoJSON filtrado, CSV de jornadas, lotes, operarios y diagnósticos (separador `;`, abre directo en Excel).
  - **Excel secuencias** (en *Resumen* y en *Secuencias*): un archivo .xlsx con las secuencias de **todas las jornadas de la selección** (fechas, programa, operario y lote). Hoja **Secuencias**: por jornada, el desplazamiento inicial, cada lote con su número de secuencia (inicio, inicio de labor, fin, desplazamiento entre lotes, tiempo de labor, total, paradas, efectivo, km, velocidad, palmas, ha y diagnósticos) y el desplazamiento final; los desplazamientos van en gris. Hoja **Por jornada**: orden de lotes y totales de desplazamiento inicial, entre lotes y final. Hoja **Por lote**: secuencias, jornadas, operarios, tiempos, palmas y palmas por hora efectiva. Los tiempos quedan en horas:minutos de Excel, así que se pueden sumar. Con filtro de lote solo salen las secuencias de ese lote.
- **Consumo de GitHub:** cada archivo se descarga una sola vez y queda en caché del navegador (los archivos sincronizados no cambian). Una consulta de 7 días con 120 operarios usa unas 850 solicitudes la primera vez y casi ninguna después; el límite es 5.000 por hora.
- **Seguridad:** el token sigue cifrado en `datos/acceso.json`; solo se descifra en el navegador con la contraseña. Con «Recordar en este equipo» la sesión queda cifrada con una llave que no sale del navegador; use **Salir** en equipos compartidos.


**Reproducir todas las jornadas:** botón **▶ Reproducir** (arriba a la derecha del mapa) o, en la pestaña **Jornadas**, «Reproducir todas a la vez» / «Reproducir una a una». Usa las jornadas del filtro actual (fechas, programa, operario, lote).
- **Todos a la vez:** un reloj común; cada operario es una flecha con su nombre y una estela de su color. Si el rango tiene varias fechas, se superponen por hora del día. Muestra operarios activos, diagnósticos que van apareciendo y km.
- **Uno a uno:** cada jornada completa en orden de inicio (⏮ anterior, ⏭ siguiente) y pasa sola a la siguiente; sigue al operario y se detiene en cada diagnóstico mostrando su ficha: espera a que la foto se vea y desde ahí cuenta 5 s. Debajo muestra los **datos acumulados de la jornada** hasta el instante reproducido: inicio, fin, tiempo transcurrido, km recorridos, velocidad promedio, hectáreas, palmas visitadas y número de diagnósticos.
- **Casos críticos en la reproducción (ambos modos):** cuando aparece un diagnóstico de **PE partida** o **PC cráter**, la palma titila con su etiqueta y en la barra aparece una franja roja con el conteo y el último caso (operario, lote, línea y palma); al tocarla, el mapa va a ese caso.
- Velocidad ×60 a ×3600 y barra para adelantar o retroceder. Al cerrar (✕) el mapa vuelve a mostrar los recorridos y diagnósticos.

## 7.4 Reportes diarios, alertas y administración a escala

**Reporte diario (corte 3:00 p. m.).** De lunes a sábado (sin festivos de Colombia), a las 3:00 p. m., el flujo `reporte-diario.yml` del repositorio de datos genera en `reportes/diario/AAAA-MM-DD/`:
- **PDF** con mapa (lotes, recorridos por operario, casos de PC, escala y norte), resumen, operarios, lotes, alertas y **registro fotográfico** (hasta 48 fotos de palmas enfermas, primero los casos de PC, con lote, línea, palma, hora y operario).
- **Reporte interactivo** (`_interactivo.html`): mapa sobre imagen satelital con capas, recorridos y diagnósticos; cada ficha muestra la **foto** (se amplía al tocarla). Tiene **reproducción** como en el visor: *Todos a la vez* (cada operario con su nombre y estela, por hora del día) y *Uno a uno* (cada jornada en orden, se detiene 5 s en cada diagnóstico mostrando foto y diagnóstico; ⏮ ⏭, velocidad ×60 a ×3600 y barra de tiempo). Se abre en cualquier navegador con internet. Si las fotos superan unos 16 MB, se incluyen primero las de PC y enfermas y el resto se ve en el visor.
- **Excel** con las tablas y `resumen.json` (lo usa el *Panel del día* de la App).
Entran las jornadas finalizadas y sincronizadas hasta el corte. Para generarlo a otra hora o de otra fecha: repositorio de datos → Actions → *Reporte diario* → *Run workflow* (fecha opcional). El **semanal** sigue cada lunes a las 6:00 a. m. en `reportes/AAAA-Snn/`, también con reporte interactivo.

**Alertas automáticas** (van en el reporte diario y se envían aparte): operarios sin sincronizar más de N días, casos de PC vencidos sin cirugía, lotes con incidencia de PC por encima del umbral, palmas en recuperación sin revisión en N días y calidad del censo (diagnósticos lejos de la palma, GPS impreciso, sin foto, muy rápidos).

**Envíos por correo (Microsoft 365) y WhatsApp (Cloud API de Meta).** En `admin.html` → *Alertas y reportes automáticos*: destinatarios (correo y/o WhatsApp, y qué recibe cada uno), umbrales y nombres de las plantillas; se guarda en `config/alertas.json`. Configuración única (la hace el administrador; las claves nunca se escriben en la App ni en el código):
1. Repositorio de datos → Settings → Secrets and variables → Actions:
   - **Correo** (cuenta de envío `did@palmares.com.co`, que tiene verificación en dos pasos): el administrador de Microsoft 365 registra en Microsoft Entra ID una aplicación con el permiso de aplicación **Mail.Send** de Microsoft Graph (consentimiento de administrador) y la limita a ese buzón con una *Application Access Policy*. Claves: `MS_TENANT_ID`, `MS_CLIENT_ID`, `MS_CLIENT_SECRET` y `SMTP_FROM` = `did@palmares.com.co`. No se usa la contraseña del buzón. (Alternativa solo para cuentas sin verificación en dos pasos: `SMTP_USER` y `SMTP_PASS`).
   - **WhatsApp:** `WA_TOKEN` y `WA_PHONE_ID` de Meta Business.
2. En WhatsApp Manager, plantillas de categoría *Utilidad* en español: `sanidad_reporte_diario` (encabezado *Documento*, 6 variables) y `sanidad_alerta` (2 variables). El texto exacto está en la guía dentro de la tarjeta de administración.
3. Pruebe con el envío manual (abajo).

**Envío manual.** Además de los automáticos, en cualquier momento:
- **Visor → 📊 GERENCIA (o 🧭 COORDINACIÓN) → Reportes → 📤 Generar y enviar ahora:** reporte diario o semanal de la fecha elegida, enviado a todos los destinatarios configurados, solo a los correos que escriba, o sin envío (solo generar).
- **App → Menú → Panel del día → 📤 Generar y enviar el reporte de hoy ahora** (supervisores y administradores).
Llega en 3 a 5 minutos y queda en la lista de reportes.

**Exportar (descargar) reportes.** En el visor, cada reporte de la lista tiene botones para descargar el PDF, el interactivo y el Excel, o **⬇ Todo (ZIP)**. Al pedir uno a mano, el visor espera a que esté listo y muestra **✅ Reporte listo** con sus archivos; con la opción *No enviar: solo generar y descargar* el ZIP se descarga solo. En la App, el Panel del día permite exportar el PDF, el Excel o el interactivo del último reporte (en el celular se abre «Compartir» para guardarlo o enviarlo). Por dentro, la solicitud se guarda en `solicitudes/reporte.json` y la atiende el flujo `reporte-manual.yml`.

**Índice diario.** Cada hora (6 a. m. a 8 p. m., lunes a sábado) el flujo `indice.yml` resume las jornadas de cada día en `indice/AAAA-MM-DD.json`. El visor descarga un archivo por día en lugar de una jornada a la vez, por lo que con muchos operarios carga mucho más rápido; si el índice no está al día, lee las jornadas una por una como antes.

**Panel del día (App).** Menú → *Panel del día* (supervisores y administradores): jornadas recibidas hoy, hectáreas, diagnósticos, casos de PC, alertas, operarios y lotes con PC del último reporte diario. Al ingresar, si el reporte de hoy trae alertas, aparece un aviso.

**Planificación del censo — ciclo aprobado (visor → 🧭 COORDINACIÓN → Programador de censo de enfermedades).** La plantación está dividida en un **ciclo de 16 días** aprobado (`censo/programacion/ciclo.json`, con su PDF, Excel y mapa en la misma carpeta del repositorio de datos), de lo general a lo particular:
- **Bloque general por día:** zona de lotes vecinos, de sur a norte empezando en IT, para **11 personas**; los lotes se cierran en el mismo día salvo unos pocos que continúan al día siguiente.
- **Bloque de cada persona:** **18 ha (2.070 palmas, contando existentes 1 y no existentes 0) o más, preferiblemente 18–19 ha**, por **calles completas** (línea impar + par) y **continuo** (solo lotes vecinos).
- **Asignación del personal por bloque (P):**
  1. **Operario titular de cada P.** El titular de P3 hace D1·P3, luego D2·P3, D3·P3… Se elige una vez y se guarda con **Guardar titulares** (`censo/programacion/asignacion.json`).
  2. **Avance automático.** Cada bloque toma su avance de las jornadas sincronizadas: palmas distintas visitadas dentro de sus calles desde el inicio de la vuelta. Con **90 %** queda ejecutado. Como no todo el ciclo avanza el mismo día, cada operario sigue con **su siguiente bloque pendiente**, aunque otros vayan en otro día del ciclo. Un bloque a medias se le vuelve a proponer para terminarlo.
  3. **Plan del día.** Elija la fecha y el visor propone a cada titular su bloque. Se puede:
     - cambiar el bloque;
     - quitar a quien no asiste (✕);
     - poner otro operario (**reemplazo**);
     - con **＋ Agregar bloque (apoyo o emergencia)**, dar a un operario un segundo bloque o el bloque de alguien que no vino, para ir barriendo la programación.

     El visor avisa qué bloques quedaron sin operario y no deja enviar un bloque repetido. **Guardar y enviar a los celulares** escribe `censo/plan/AAAA-MM-DD.json`.
  4. **Avance del ciclo.** Una grilla de días × P muestra ✔ ejecutado, % en curso, pendiente, y un borde azul si el bloque ya está asignado en un plan. Con un clic se marca un bloque **terminado** o se **reabre**. **Iniciar una nueva vuelta** deja todo pendiente otra vez.

  Para que el avance cuente toda la vuelta, cargue las jornadas desde su inicio; el visor ofrece el botón. **📄 PDF del ciclo** abre la programación aprobada.
- En la App, al planificar la jornada, el operario ve **«Su bloque de hoy D5·P3»** con los lotes y calles (por ejemplo *GU28 L1–L78 · GU27 L39–L59*), y **Usar mi bloque** lo deja seleccionado con esas líneas. Si ese día tiene dos bloques (titular + apoyo), ve **«Sus bloques de hoy D5·P3 + D4·P8 (apoyo)»** y **Usar mis bloques** selecciona las calles de ambos. En los lotes de RI sin numeración de líneas en la cartografía se indica cuántas palmas le corresponden.
- La propuesta automática por días sin censo sigue disponible como alternativa.
- **Elección de lotes: 🔓 Libre / 🔒 Según programación.** Arriba del programador hay un interruptor (también en Monitoreo de plagas, independiente):
  - **Libre** (lo normal si nunca se ha tocado): el personal elige cualquier lote y su bloque de hoy aparece como sugerencia.
  - **Según programación:** al abrir la labor la App deja seleccionado su bloque de hoy y no permite elegir otros lotes ni cambiar las líneas. Si la persona no tiene bloque en el plan del día, la App no inicia la jornada y le pide comunicarse con Coordinación.
  - Lo cambian superadministrador, analista, administradores y coordinadores (con confirmación). Se guarda en `config/modo_programacion.json` con quién y cuándo, y un historial. Rige desde la siguiente jornada que se inicie; sin señal, la App usa el último modo que descargó. Cada jornada guarda el modo con que se inició (`modo_programacion`).

**Historia de la palma.** En el visor, en la ficha de un diagnóstico, *🕘 Historia de la palma* muestra en orden sus censos y, si se cargó Cirugías, las cirugías y correcciones, con aviso si lleva más de 30 días en recuperación sin revisión. En la App, la ficha de la palma muestra la **línea de tiempo** con sus registros.

**Carga masiva de usuarios e historial.** En *Modificar paquete existente*: *Cargar usuarios desde Excel o CSV* (columnas en cualquier orden: usuario, nombre, cargo, identificación, rol, labores, rol en cirugía, contraseña, estado). Crea los nuevos, actualiza los existentes y muestra un resumen con errores antes de aplicar. Al generar los archivos queda un **historial de cambios** (quién, cuándo, qué usuarios se crearon, editaron, suspendieron o eliminaron) en `config/historial_usuarios.json`, consultable desde la misma página.

**Diagnóstico sugerido por IA (piloto).** Con la foto ya tomada, el botón *🤖 Sugerir diagnóstico con la foto* envía la foto (reducida) y las opciones del formulario a un servicio intermedio propio, que consulta a Claude (Anthropic) y devuelve enfermedad, opción, síntomas visibles, confianza y una explicación corta. El operario decide: *Aplicar sugerencia* marca los campos y él revisa y completa. Cada diagnóstico guarda si se usó la IA y si coincidió con el diagnóstico final (`ia_sugerido`, `ia_aplicada`, `ia_acerto`), para medir el piloto antes de ampliarlo. Puesta en marcha (una vez):
1. Cuenta gratuita de Cloudflare y clave de API en console.anthropic.com con límite de gasto mensual.
2. En la carpeta `ia/` de este repositorio: `npm install`, `npx wrangler login`, `npx wrangler secret put ANTHROPIC_API_KEY` y `npx wrangler deploy`.
3. En `admin.html` → *Diagnóstico sugerido por IA (piloto)*: pegue la dirección del servicio, elija los usuarios del piloto (vacío = todos), marque *Activar* y guarde (`config/servicios.json`).
El servicio solo atiende a quien tenga el token de la App con escritura en el repositorio de datos, y necesita internet; sin internet se diagnostica como siempre.

## 7.3 Módulo de cirugía

**Cirugías realizadas en el mapa del visor.** Cada palma operada aparece con una **cruz verde ✚**:
- **Mapa principal:** las cirugías del rango DESDE–HASTA cargado (se leen al pulsar CARGAR). Respetan los filtros de programa y lote. La casilla **Cirugías realizadas** de las capas las muestra u oculta e indica cuántas hay.
- **Módulo ✚ CIRUGÍAS:** las de los últimos 45 días, junto a los casos pendientes y la programación.
- Al tocar la cruz: palma, fecha y horas (foto antes–después), tipo de cirugía, producto, cirujano y auxiliar, duración y **📷 Ver fotos**.

**Quién lo usa.** Los auxiliares de remoción de tejidos enfermos (cirujanos) y los auxiliares de fumigación como auxiliares de cirugía. En el paquete de acceso cada usuario lleva `labores` (`censo`, `cirugia`, `fumigacion`) y `rol_cirugia` (`cirujano` o `auxiliar`). El administrador entra a todos los módulos sin importar su rol ni sus labores; el supervisor también, salvo que se le asignen labores específicas.

**Qué genera una cirugía.** El último diagnóstico de la palma con PC inicial, PC avanzada o PC reincidente, sea del censo o de un caso nuevo del cirujano, sin cirugía posterior. Plazo: D+1 hábil, de lunes a sábado sin domingos ni festivos de Colombia; los festivos se calculan con la Ley Emiliani y la Semana Santa.

**Programación (visor › ✚ CIRUGÍAS).** Coordinadores, supervisores y verificadores:
1. Eligen la fecha y arman las parejas (cirujano + auxiliar) con su eficiencia en palmas por día.
2. Tocan «Generar programación». La programación prioriza los casos vencidos y los que vencen ese día, y los reparte por cercanía entre las parejas:
   - Si los casos superan la capacidad, cada pareja recibe su eficiencia.
   - Si no la superan, se reparten en partes iguales.
   La ruta es una sola línea continua y combina vías y senderos con atajos por dentro de los lotes entre palmas (hasta 600 m), según el tiempo de caminata de cada sector: vía 4,5 km/h, sendero principal 4,0, sendero secundario 3,8, dentro del lote 3,3. Se informan los km y minutos en campo, aparte del traslado desde la oficina.
3. Con «Enviar a los celulares» se guarda en `cirugia/programacion/AAAA-MM-DD.json`. Los casos que no alcanzan quedan para el siguiente día hábil.

**En el celular.**
1. INICIAR › Cirugía. Se elige el rol y la pareja, y la App descarga la programación del día; queda guardada para trabajar sin señal.
2. La ruta aparece numerada, con la siguiente palma anunciada por voz y su plazo.
3. **Cirujano:** confirma la PC y registra la cirugía, en este orden:
   - tipo de cirugía;
   - producto químico (Mancozeb, Malathion, Clorpirifos, Oxicloruro de cobre o Mancozeb + Malathion) o biológico (Beauveria bassiana o Quelato de zinc);
   - foto de antes y foto de después, obligatorias y solo con la cámara. La hora de cada foto define el inicio, el fin y la duración.
4. Si el diagnóstico del censo estaba mal, el cirujano lo corrige con foto obligatoria. Las opciones son: PC en recuperación, cráter, palma muerta, para erradicar, palma sana, deficiencia de boro y doblamiento de cogollo. También puede reportar y operar casos nuevos de PC.
5. **Auxiliar:** marca cada palma en su propio celular.
6. Nada se borra: el visor muestra la versión del censador y la del cirujano. La vigente es la última.

**Datos.** `cirugia/jornadas/AAAA-MM-DD/<jornada>.geojson` incluye:
- cirugías, correcciones, casos nuevos y marcas del auxiliar;
- recorrido y paradas;
- un ZIP con las fotos.

## 7.5 Módulo de erradicación

**Qué se erradica.** Las palmas cuyo último diagnóstico (del censador, o corregido por un cirujano o un erradicador) es:
1. **PC cráter**, o «para erradicar» si lo marcó un cirujano.
2. **Palma espontánea.**
3. **Yarumo** (en calle, lote o palma).

En ese orden de prioridad. **Plazo:** día hábil siguiente al reporte (lunes a sábado, sin festivos).

**Quién la hace.** En `admin.html` se asigna la labor **Erradicación** con el rol *Erradicador* o *Auxiliar de erradicación*. Los **equipos son mixtos**: un erradicador solo, o con su auxiliar.

**Programación (visor → 🧭 COORDINACIÓN → Programador de erradicación → abrir en el mapa).**
- Muestra los casos pendientes, los vencidos y los que vencen en la fecha.
- Se arman los equipos (erradicador y auxiliar opcional) y se fija su eficiencia: 5, 10, 15, 20, 25 o 30 palmas por día.
- **Generar programación** reparte los casos por cercanía y arma la ruta de cada equipo desde la oficina central. **Enviar a los celulares** escribe `erradicacion/programacion/AAAA-MM-DD.json`.
- **Editar** cambia la lista de productos químicos (`config/erradicacion.json`, por defecto *Mesa Mate*, dosis en ml).

**App (labor Erradicación).**
- Al tocar INICIAR se elige la labor, el rol y el compañero (o «Trabajo solo»), y aparece la ruta del día.
- En cada palma, **CONFIRMA: ERRADICAR** abre el registro:
  1. Qué se erradica.
  2. **Método:** *motosierra* o *química*. Si es química, el **producto** y la **dosis (ml por palma)**.
  3. **Foto antes** y **foto después**, obligatorias y solo con la cámara.
- **El reporte está mal: corregir** cambia el diagnóstico con evidencia fotográfica. Queda la versión del censador y la del erradicador; PC inicial o avanzada pasa a la programación de cirugía.
- Con **Caso nuevo** se reporta y erradica una palma que no estaba programada.
- Si el equipo es una pareja, el auxiliar marca las palmas.
- Se sincroniza en `erradicacion/jornadas/AAAA-MM-DD/`.

**Aprobación de existencia 0 (solo analista de datos o super administrador).** En el programador, pestaña **APROBACIONES**:
- Las palmas erradicadas (cráter y espontáneas) se revisan con sus fotos de antes y después.
- **Aprobar** (una a una o las seleccionadas) las deja con **existencia 0** en `cartografia/ajustes_existencia.json`. Así salen de los casos activos de PC y de la incidencia en la App, el visor y los reportes, sin regenerar el paquete cifrado.
- **Rechazar** (con motivo) devuelve la palma a pendientes.
- Los yarumos no cambian ninguna palma.

**Seguimiento y reportes.**
- La pestaña **SEGUIMIENTO** muestra: erradicadas por tipo y método, producto y dosis total, rendimiento por erradicador (palmas por día), cumplimiento del plazo, fotos, estado de la aprobación y las correcciones. También permite **exportar a CSV**.
- Los reportes diario y semanal incluyen la página **ERRADICACIÓN** en el PDF, la hoja **Erradicación** en el Excel y el indicador «Palmas erradicadas».

## 7.6 Monitoreo de plagas

**Quién lo hace.** En `admin.html` se asigna la labor **Monitoreo de plagas**.

**Muestreo por lote.** Al tocar INICIAR → 🐛 MONITOREO DE PLAGAS se agregan los lotes del día. Para cada lote se elige el tipo de muestreo: **10 × 10**, **7 × 7** o **5 × 5**.
- La App calcula las palmas de la muestra con la cartografía. En 10 × 10 toma las líneas 1, 11, 21…; en cada una parte de la **primera palma viva** y sigue cada 10 palmas. 7 × 7 y 5 × 5 funcionan igual con su número.
- Si la palma que toca está muerta (existencia 0, incluidas las erradicadas aprobadas), se toma la siguiente palma viva de esa línea.
- Las palmas de la muestra se ven en el mapa: blanco = pendiente, verde = registrada, rojo = con daño. El panel superior indica la siguiente palma más cercana y el avance.

**Registro por palma.**
1. **Hoja evaluada:** 9, 17 o 25.
2. **Plaga:** Opsiphanes cassina, Brassolis sophorae, Hormiga, Sibine fusca o Sagalassa valida.
3. **Estados**, con botones − y +: LV (larvas), Huevo, Nido, PM (pupas muertas), PV (pupas vivas) y Adulto.
4. **¿La palma presenta daño?** sí o no.

Si hay más plagas en la misma palma, se usa **＋ Agregar otra plaga en esta palma**. Al final, **foto de la muestra** (obligatoria, solo cámara) y **transitabilidad del lote**. Se sincroniza en `plagas/jornadas/AAAA-MM-DD/`.

**Visor → botón 🐛 PLAGAS (cabecera).** Muestra los datos del monitoreo en el mapa, como el censo:
- el recorrido de cada jornada y las palmas muestreadas (rojo = con daño, verde = sin daño), con su detalle y foto al tocarlas;
- filtros por periodo, plaga, auxiliar, lote y «solo con daño»;
- la lista de jornadas (un clic resalta su recorrido y sus palmas) y la tabla de palmas.

La **programación** está en 🧭 COORDINACIÓN → Monitoreo de plagas.

**Visor → 🧭 COORDINACIÓN → Monitoreo de plagas.**
- Indicadores (jornadas, palmas muestreadas, con daño).
- Resumen **por plaga** (palmas con la plaga, con daño, total de cada estado) y **por lote**.
- Lista de palmas muestreadas con su foto.
- **Exportar a CSV** (una fila por palma y plaga) y **Ver en el mapa**.

**Programación (visor → 🧭 COORDINACIÓN → Monitoreo de plagas → Programación).**
- El ciclo viene de `BloquesSanidad.gpkg` pasado a palmas: **18 días con 6 unidades de unos 30 ha** cada uno (bloque P y mitad, por ejemplo D01_02-P1-1). Se guarda en `plagas/programacion/ciclo.json`, con su PDF de validación.
- Cada auxiliar es **titular de una posición** del día (1 a 6) y sigue con su siguiente unidad pendiente. Los días con una séptima unidad se cubren con apoyo.
- **Plan del día:** se puede cambiar la unidad, quitar a quien no asiste o agregar unidades de apoyo. **Guardar y enviar** escribe `plagas/plan/AAAA-MM-DD.json`.
- **Avance:** una unidad queda hecha cuando se registró el 90 % de su muestra. También se marca terminada o se reabre con un clic.
- **En la App** aparece **«Su bloque de hoy»** con su unidad y sus lotes. **Usar mi bloque** calcula la muestra solo dentro de las palmas de la unidad.
- **Interruptor 🔓 Libre / 🔒 Según programación** (arriba de la programación): con la programación activa la App deja seleccionada su unidad, no permite agregar ni quitar lotes y, sin unidad asignada, no deja iniciar el monitoreo. Funciona igual que en el censo (ver 7.4).

**Reportes:** el diario y el semanal incluyen la página **MONITOREO DE PLAGAS** (por plaga y por lote) y las hojas **Plagas** y **Plagas por lote** en el Excel.

## 7.7 Hoja de vida de la palma

Cada palma **diagnosticada o con alguna novedad** de otra labor tiene una hoja de vida con todo lo que le ha pasado, en orden. Las palmas sin diagnósticos ni novedades no tienen hoja de vida.

- **Qué registra:** diagnósticos del censo de **todos** los operarios (enfermedad, opción, seguimiento, estado, síntomas, cirugía, producción y foto), correcciones y casos nuevos del cirujano o del erradicador, **cirugías** (tipo y producto), **erradicaciones** (tipo, método, producto y dosis), **existencia 0** aprobada o rechazada (con quién la decidió) y **daños de plagas** encontrados en el monitoreo. Desde el inicio, sin las jornadas de prueba.
- **Cómo se arma:** un flujo automático del repositorio de datos (`scripts/hoja_vida.py`) la rehace cada vez que se sincroniza una jornada o se aprueba una existencia 0, y además cada hora de 6:00 a. m. a 8:00 p. m.; queda en `palmas/hoja_vida/<LOTE>.json`.
- **En la App (todo el personal de sanidad):** al tocar una palma, en cualquier labor (censo, cirugía, erradicación o plagas), aparece **📋 Hoja de vida** con el estado actual (último diagnóstico, hace cuántos días y quién, número de diagnósticos, cirugías y plagas), las alertas (PE partida, cráter pendiente o ya erradicado, existencia 0, en recuperación sin revisión hace más de 30 días) y la línea de tiempo, de lo más reciente a lo más antiguo. Se descarga con internet (solo los lotes que cambiaron) y queda guardada para usarla **sin señal**. En las palmas de **auditoría** no se muestra, para no influir el diagnóstico.
- **En el visor:** el botón **📋 HOJA DE VIDA** de la cabecera abre una vista con la lista de palmas con hoja de vida por lote (búsqueda por línea y palma; filtros: críticas, en recuperación, con cirugía, con plagas), la hoja de vida de la palma elegida y el **mapa sobre la ortofoto del dron** con todas esas palmas (color del último diagnóstico; las críticas titilan) y la palma elegida resaltada. En la ficha del diagnóstico, **📋 Hoja de vida** abre la misma vista en esa palma. Usa la hoja completa (no solo las fechas cargadas) y suma lo cargado en el visor que aún no haya pasado al archivo, sin duplicar. Los registros con foto tienen **📷 Ver foto**.
- **Caso nuevo o seguimiento:** al diagnosticar, el tipo de seguimiento automático (por ejemplo, cráter como caso nuevo o como seguimiento) tiene en cuenta los registros de la palma en el celular **y en la hoja de vida**, es decir, también lo que registraron otros operarios.

## 7.2 Ortofoto del dron
- **Origen:** `ORTHO.tif` (9,2 cm por píxel, 108.480 × 154.151 píxeles, 4 bandas, sin comprimir, **66,9 GB**, MAGNA-SIRGAS Colombia Oeste Oeste EPSG:3114).
- **Versión liviana (alta definición):**
  - Zoom 19: **27,6 cm por píxel** (bloques de 3 × 3 píxeles del original), WebP calidad 70: 9.878 teselas, 86 MB. Se ven las hojas de cada palma.
  - Zoom 18: generado desde 27,6 cm (más nítido), WebP calidad 78: 2.571 teselas, 38 MB.
  - Zoom 12 a 17: desde 55 cm, 11 MB.
  - Total: 135 MB en `teselas/orto/` con su índice `indice.json`. Los zoom 18 y 19 van agrupados en **paquetes** (`p18/`, `p19/`, 699 archivos cada uno, de 4 y 16 teselas) para que el sitio tenga unos 2.400 archivos: con 13.440 archivos sueltos GitHub Pages superaba su límite de 10 minutos de publicación.
- **App de campo:** la **ortofoto del dron es el único mapa base** (se retiró el satélite de Esri).
  - **Menú → Mapa sin conexión:** descarga la ortofoto de toda la plantación hasta zoom 18 (unos 49 MB, con WiFi).
  - **Al iniciar una jornada con internet** se descarga en segundo plano el zoom 19 solo de los lotes elegidos (alrededor de 1 MB por lote), para tener el máximo detalle sin conexión sin cargar el celular.
- **Visor web:** fondo **Ortofoto dron** (o Sin fondo).
- **Para QGIS/ArcGIS:** `ORTHO_liviana_55cm.tif` (Cloud Optimized GeoTIFF, WebP calidad 80, 74 MB, con pirámides) en el Escritorio del equipo del administrador.
- **Actualizar con un vuelo nuevo:** repetir el proceso con el nuevo archivo y reemplazar la carpeta `teselas/orto/`; cambie el nombre de la carpeta (por ejemplo `orto2027/`) para que los celulares no conserven teselas antiguas en caché.

## 8. Actualizar la cartografía

1. Regenere `lotes.geojson` y `palmas.zip`. Mantenga el formato: `palmas.zip` contiene `indice.json` y `palmas/<LOTE>.json`.
2. En `admin.html`, pestaña **Modificar paquete existente**, cargue los dos archivos en **Cartografía** y pulse **GENERAR ARCHIVOS ACTUALIZADOS**.
3. Suba `acceso.json` y `carto.enc` a `Sanidad/datos/`.
4. Cada celular cargará la nueva cartografía la próxima vez que abra la aplicación con internet.

Mantenga el `ID Palma`, porque es el identificador que vincula los diagnósticos con cada palma.


**App Android (APK) desde el menú:** el menú muestra **App Android (APK)** con la versión instalada y la última publicada. Si hay una nueva, aparece **«¡Nueva APK!»** (y un aviso al abrir la app) con el botón para descargarla; se instala **encima de la actual, sin desinstalar**. Desde la APK 1.0.7 la app conoce su número de versión; las anteriores aparecen como «1.0.6 o anterior». La app web se sigue actualizando aparte con «Actualizar versión».

**Límite de la plantación** (restricción para iniciar jornada; el **super administrador**, que hace las pruebas, es el único que puede iniciar jornada por fuera de la plantación): la app lo toma de `cartografia/plantacion.geojson` en el repositorio privado **SanidadData** (GeoJSON WGS84; para cambiarlo, reemplace ese archivo). Como alternativa cifrada, en `admin.html` → *Modificar paquete* → **Límite de la plantación**, seleccione el polígono en GeoJSON WGS84 (por ejemplo `plantacion.geojson`, exportado desde QGIS) y pulse **Generar archivos actualizados**. Se descargan `acceso.json` y `plantacion.enc` (cifrado con la misma llave de la cartografía): súbalos a `datos/` del repositorio **Sanidad**. Si existe `datos/plantacion.enc`, tiene prioridad. Los celulares toman el límite al abrir la app con internet y lo guardan para uso sin conexión.

## 9. Limitaciones conocidas

- **Pantalla encendida:** el navegador solo registra el recorrido con la aplicación abierta y la pantalla encendida. La aplicación mantiene la pantalla encendida durante la jornada; no la bloquee ni cambie de aplicación. Si la aplicación se cierra, al abrirla la jornada se recupera y el recorrido continúa.
- **Precisión:** solo se guardan puntos de recorrido con una precisión de 30 m o mejor, y se descartan los saltos del GPS.
- **Fotos:** se reducen a 1 280 px (unos 60 a 150 KB cada una). GitHub recomienda que un repositorio no supere unos 5 GB. Para un volumen alto de fotos, conviene archivar cada año en otro repositorio.
- **Detección de WiFi** (solo si el administrador limita la sincronización a WiFi): funciona en Chrome para Android. En iPhone y en computadores, la aplicación sincroniza con cualquier conexión.
