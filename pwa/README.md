# List Master PWA

List Master como aplicación web instalable en iPhone. Es un gemelo de la app Android:
proyectos con subproyectos y tareas, listas con sublistas, pendientes, prioridades,
fechas, temas claro/oscuro y export/import JSON compatible con Android.

No tiene backend, cuentas, analytics ni pedidos a servidores externos. El sitio solo
entrega archivos estáticos; los datos se guardan en el navegador del teléfono.

## Qué queda en el teléfono

- **IndexedDB** guarda proyectos, tareas y listas. Hay un espejo en `localStorage`
  como red de seguridad si IndexedDB falla.
- **localStorage** guarda el tema y las preferencias de vista.
- **No hay cuenta ni sincronización.** Cada instalación/dispositivo tiene sus datos.
- **Nadie del lado del hosting puede leer tus datos.** El servidor solo entrega HTML,
  CSS y JavaScript; no recibe el contenido de tus tareas.

El detalle completo está en [PRIVACY.md](PRIVACY.md).

## Instalar en iPhone

1. Abrí la URL de la PWA en **Safari** (no en Chrome ni en una app de mensajería).
2. Tocá **Compartir** y elegí **Agregar a pantalla de inicio**.
3. Abrí List Master desde el ícono nuevo.

> **Importante:** Safari en pestaña y la app instalada guardan datos por separado.
> Instalá primero y cargá los datos desde el ícono. Si ya cargaste algo en una pestaña,
> exportá ese JSON y luego importalo dentro de la app instalada.

### Compartir con otra persona

Pasale la URL y que la abra en Safari → **Compartir** → **Agregar a pantalla de inicio**.
Cada iPhone guarda sus propios datos: esa persona no ve tus proyectos ni vos los suyos.
No hay cuentas, invitaciones ni sincronización. Si querés que arranque con cierto
contenido, mandale un JSON exportado e indicá que lo importe desde **Ajustes**.

La URL no necesita login. Si el sitio está en GitHub Pages con repo privado, la app
igual queda accesible para quien tenga el enlace; lo privado es el repositorio, no el
sitio. Si necesitás restringir el acceso, usá Cloudflare Pages con Cloudflare Access.

La PWA necesita HTTPS para instalar el service worker. Cualquier hosting estático con
HTTPS sirve. Ver [DEPLOY.md](DEPLOY.md).

## Uso

- **Pendientes** es la pantalla de inicio: todas las tareas sin hacer, agrupadas por
  proyecto. Desde ahí se completan, editan, agregan y borran.
- **Proyectos**: subproyectos hasta tres niveles, estados y prioridad opcional, ícono
  propio o emoji, y un objetivo o descripción corta. Se expanden en el lugar y hay
  filtros por estado y prioridad.
- **Listas**: listas y sublistas hasta tres niveles, vinculadas o no a un proyecto.
- **Buscar**: en el celular se abre desde la lupa del nav; al escribir, el campo
  sube y aparecen proyectos, listas, tareas e ítems con su camino completo.
- **Ajustes**: tema claro/oscuro/sistema, atajos de teclado, papelera, exportar todo,
  importar JSON e instrucciones de instalación.

### Escritorio

La PWA está pensada también para usarse con teclado y mouse:

- **Migas de pan** en el detalle de proyectos y listas, solo en pantallas anchas. El
  botón de volver y el atajo de volver llevan al padre inmediato, no al inicio.
- **Objetivo multilínea y editable**: en el detalle del proyecto, el objetivo conserva
  los saltos de línea tal como se escribieron. Un click sobre él lo edita en el lugar;
  `Ctrl`/`⌘` + `Enter` guarda y `Escape` cancela.
- **Atajos configurables** para buscar, navegar, crear, guardar, expandir, colapsar,
  copiar, cortar y pegar. Están todos listados en **Ajustes → Atajos** y se cambian
  tocando uno y presionando la combinación nueva. Guardar una tarea abierta es
  `Ctrl`/`⌘` + `Enter` por defecto.
- **Selección múltiple sin casillas**: mantené presionado el mouse sobre una tarea
  para seleccionarla. Mientras haya selección, un click corto suma o quita tareas.
  Las elegidas llevan contorno y relleno translúcido, y una barra inferior permite
  copiar, cortar, pegar o cerrar la selección. `Escape` también la limpia.
- **Prioridad y estado en el lugar**: en la tarjeta y en el detalle del proyecto, el
  chip abre un desplegable flotante con sus colores, sin abrir una hoja modal ni
  agrandar el contenedor donde aparece.
- **Arrastrar tareas** desde el asa a otra tarjeta, subproyecto o grupo de Pendientes
  para moverlas de proyecto. El destino se resalta mientras arrastrás.
- **Emoji al escribir**: escribí `:` y el nombre (`:fuego`, `:corazon`) para ver
  sugerencias. Las flechas recorren la lista; Enter o Tab insertan el emoji.

### Tareas que esperan a otras

En el formulario de una tarea podés elegir de qué otra tarea depende. La elegida
puede ser de **cualquier proyecto o lista**: la dependencia es transversal y muestra
el camino completo (`Proyecto › Subproyecto › Tarea`). El selector está ordenado como
el árbol de proyectos y tiene un **buscador** que filtra por título o por camino,
resaltando lo que coincide. Mientras esa otra no esté hecha, el check se muestra como
un candado, la fila queda en gris y no se puede completar. Se permiten cadenas, pero
no círculos; las tareas que formarían un ciclo no aparecen en el selector. Si la tarea
de la que dependía se elimina, la dependencia se limpia sola.

### Papelera

Eliminar un proyecto, lista, tarea o ítem ya no borra para siempre: lo manda a
**Ajustes → Cosas Eliminadas**. Se guarda 30 días y hasta 100 elementos; lo más viejo
sale primero. Desde ahí se puede restaurar o borrar definitivamente. Al restaurar un
proyecto vuelven sus subproyectos y tareas; al restaurar una lista vuelven sus
sublistas e ítems.

### Mover una tarea de proyecto

Abrí la tarea, tocá **Proyecto** y elegí otro. La tarea se mueve completa: no se
recrea ni pierde título, fecha, descripción, prioridad, ubicación o estado. En
escritorio también se puede arrastrar con el asa.

### Sesión Web del celular

Si tenés la app Android, desde **Ajustes → Sesión Web** podés abrir un enlace por 15
minutos, 2 horas o sin límite. Al abrirlo en la computadora, esta misma PWA arranca en **modo
remoto**: lee y escribe contra el celular por la red local, en los dos sentidos. El
celular sigue siendo la base; no hay cuenta ni servidor en internet y, al cerrar la
sesión, no queda nada en la computadora. El detalle está en
[`docs/decisiones/0004-sesion-web.md`](../docs/decisiones/0004-sesion-web.md).

### Diferencias con la app nativa de Android

La PWA agrega varias cosas que la interfaz nativa de Android todavía no tiene:

- **Objetivo o descripción** en proyectos.
- **Papelera** con restauración, vencimiento a 30 días y tope de 100 elementos.
- **Dependencias entre tareas de cualquier proyecto** con candado y validación de círculos.
- **Atajos de teclado configurables**, incluido `Ctrl`/`⌘` + `Enter` para guardar una tarea, y migas de pan de escritorio.
- **Selección múltiple por mantener presionado**, con contorno y relleno translúcido, y barra para copiar, cortar y pegar.
- **Prioridad y estado con desplegable en el lugar**, con colores.
- **Arrastrar tareas** entre proyectos y subproyectos.
- **Autocompletado de emoji** al escribir `:nombre`.
- Cambiar el **proyecto padre** de un proyecto desde su formulario.
- Cambiar la **lista padre** de una lista desde su formulario.

Todas las operaciones validan ciclos y los límites de profundidad. El respaldo JSON
mantiene compatibilidad: Android ignora los campos nuevos que no conoce y la PWA los
conserva cuando están presentes.

## Respaldo JSON

**Ajustes → Exportar Todo** descarga `list-master-AAAA-MM-DD.json`. El formato es el
mismo de Android:

```json
{
  "version": 1,
  "aplicacion": "list_master",
  "exportado": "2026-11-16T12:00:00.000Z",
  "proyectos": [],
  "tareas": [],
  "listas": []
}
```

Los nombres de campo van en español (`titulo`, `proyecto_padre`, `proyecto_id`,
`lista_padre`, `hecha`, `orden`, …). Un export de Android se puede importar acá y
viceversa. Los campos nuevos son opcionales: `descripcion` en proyectos, `depende_de`
en tareas y un array `papelera` con lo eliminado.

**Importar reemplaza todo** lo que tengas en ese momento; el diálogo lo confirma y
ofrece exportar primero. La importación se valida completa antes de aplicar nada.

Exportá seguido: si borrás la app, limpiás los datos del sitio o el sistema desaloja
almacenamiento, el JSON es tu único respaldo.

## Desarrollo local

No hay build ni dependencias. Alcanza con servir la carpeta:

```bash
cd pwa
python -m http.server 4173 --bind 127.0.0.1
```

Abrí <http://127.0.0.1:4173/>. El service worker solo se activa en `localhost` o HTTPS.

Pruebas del dominio y del formato de respaldo:

```bash
cd pwa
node --test
```

### Estructura

```
pwa/
  index.html            Shell, CSP, meta tags de iOS
  styles.css            Tokens de DESIGN.md, claro/oscuro, hojas y safe-area
  manifest.webmanifest  Instalación en pantalla de inicio
  sw.js                 Caché del shell para abrir sin conexión
  js/app.js             Estado, ruteo, hojas, acciones, import/export, tema
  js/views.js           Render de pantallas y componentes
  js/location.js        Sugerencias de ubicación (Nominatim) y mini-mapa oscuro (OSM)
  js/domain.js          Reglas puras de proyectos, tareas y listas
  js/backup.js          Formato JSON compatible con Android
  js/shortcuts.js       Definición, edición y comparación de atajos
  js/emoji.js           Búsqueda local de emojis por nombre
  js/store.js           IndexedDB + espejo en localStorage
  js/remote.js          Modo remoto de la Sesión Web (solo lo sirve el celular)
  js/icons.js           Íconos SVG inline y escape de HTML
  tests/                Pruebas con node --test
  tools/make_icons.py   Generación reproducible de íconos PNG
  fonts/                Figtree variable + licencia OFL
  icons/                Íconos de instalación
```

### Caché del service worker

El service worker sirve el shell con estrategia cache-first. Si editás CSS o JS y ves
cambios viejos, subí `CACHE_VERSION` en `pwa/sw.js` o, durante el desarrollo,
desregistrá el service worker y borrá las cachés desde DevTools.

## Publicación

El flujo completo —versión, tests, commit, push, APK y caché— está en el
[README raíz](../README.md#flujo-de-cada-cambio). Para la PWA, la parte crítica es subir
`CACHE_VERSION` en `sw.js` cada vez que cambie cualquier archivo del shell.

## Alcance

- Pensada para iPhone en orientación vertical; en escritorio la navegación pasa a una
  barra lateral con buscador global, migas de pan, atajos configurables y selección
  múltiple. El detalle de proyectos y listas deja la ficha al costado.
- Los datos son por navegador/perfil. No hay sincronización entre dispositivos.
- Sin notificaciones push, sin segundo plano y sin acceso a contactos, cámara o
  ubicación.
- Si el sistema borra el almacenamiento del sitio, hace falta restaurar desde un JSON.

## Versión

La PWA y el APK van en **2.9.0**. Ahora los ítems de una lista se pueden arrastrar dentro de una sublista y volver a la lista madre, con deshacer. En escritorio, los formularios de tarea, proyecto/subproyecto, lista e ítem comparten la disposición ancha a dos columnas. Siguen ahí la búsqueda con lupa, la papelera transversal y la tarjeta de ubicación (sin mosaicos) en las dos plataformas, y la interfaz nativa de Android conserva objetivo de proyecto, dependencias entre tareas y el atajo `F2`. El formato de respaldo sigue siendo compatible.
