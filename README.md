# List Master

Gestor de proyectos y listas para el celular: proyectos con subproyectos y tareas, y listas simples, en un solo lugar.

Es una app Android propia. Los datos quedan en el celular, sin cuenta ni servidor. Más adelante se integra con A.R.G.O.S, el sistema mayor del segundo cerebro.

## Estado

**Versión 2.14.0** (Android; PWA 2.13.1). La app está completa según el alcance acordado:

- Proyectos con subproyectos hasta tres niveles, estados, prioridad opcional, ícono propio o emoji, un **objetivo** de texto libre para recordar para qué existe y una **portada** opcional: la imagen se achica sola, viaja en el respaldo JSON y se ve solo dentro del detalle del proyecto. En pestañas, tarjetas y filas la portada nunca se muestra; en **Ajustes → Portadas De Proyectos** se elige si aparece apenas se abre el proyecto o si queda un botón «Mostrar portada» para abrirla con un toque.
- Listado de proyectos y listas en registros compactos que se despliegan en el lugar, con “Expandir Todo” / “Colapsar Todo”.
- Tareas con fecha opcional, descripción, prioridad, ubicación (solo se ven y editan al abrir la tarea), **estado de ejecución** (`pendiente`, `en_curso` o `en_pausa`, con una marca distinta cada uno; `hecha` sigue aparte) y **dependencia** de otra tarea, de un proyecto que debe estar `Terminado` o de una lista cuyos ítems deben estar todos hechos (y no vacía). No se permiten círculos y la tarea queda bloqueada hasta que la dependencia se cumpla. La ubicación sugiere lugares y muestra una tarjeta con enlace para abrir el punto en el mapa; no pide mosaicos, así no depende de la política de uso de OpenStreetMap y no queda un recuadro roto. Dentro de cada proyecto y en Pendientes las más importantes van arriba.
- Las descripciones (objetivo del proyecto y detalle de la tarea) convierten en **vínculos azules clicables** el formato `[texto](https://…)` y las direcciones `http(s)://…` sueltas, y abren la página en el navegador; en la PWA la descripción se ve como texto con vínculos azules y muestra la sintaxis solo mientras se edita.
- **Búsqueda global en Android**: una pestaña con lupa que encuentra proyectos, listas, tareas e ítems ignorando mayúsculas y acentos, muestra el camino completo y abre el detalle ya enfocado. La barra sube animada desde el centro al enfocar, y un índice armado una sola vez por versión de los datos hace que cada tecla responda al instante. En el celular, al confirmar con Enter se abre el primer resultado.
- **Papelera en Android y PWA**: todo lo que se elimina queda 30 días (máximo 100 elementos), se puede restaurar o borrar para siempre, y viaja en el respaldo JSON con el mismo formato en las dos plataformas.
- Una tarea se puede mover a otro proyecto desde su detalle, sin perder título, fecha, descripción, prioridad, ubicación ni estado.
- Pendientes es la pantalla de inicio.
- Pestaña **Pendientes**: todas las tareas sin hacer en una sola lista, agrupadas por proyecto y subproyecto; desde ahí se completan, editan, agregan (con “+” por proyecto, una tras otra) y borran. Solo aparecen proyectos **Activos**: pausa, postergados, terminados y cancelados quedan afuera.
- **Sesión Web** desde Ajustes: abre un enlace por 15 minutos, 2 horas o sin límite y, desde el navegador de la computadora, se ve y se edita lo mismo que en el celular, en los dos sentidos. Mientras la sesión está abierta, un servicio en primer plano la mantiene viva aunque salgas de la app. El celular sigue siendo la única base: no hay servidor ni cuenta en internet.
- Dentro de un proyecto, las pendientes van juntas y las hechas se ocultan con un interruptor (queda guardado).
- Proyectos ordenados solos por prioridad (Alta, Media, Baja, sin prioridad) y filtro por estado y prioridad que queda guardado.
- Los subproyectos se pueden pasar a otro padre, siempre dentro de su mismo proyecto principal.
- Listas simples, vinculadas o no a un proyecto; las tareas hechas se ocultan con un interruptor y la vista previa muestra primero las pendientes.
- **Android 2.14.0**:
  - Recordatorio diario (Ajustes → Recordatorios): un aviso a la hora elegida con lo que vence hoy y lo atrasado; sin tareas, no avisa. Tocarlo abre la **Agenda**, que también se abre desde Pendientes y agrupa las tareas con fecha (atrasadas, hoy, mañana, esta semana, más adelante).
  - **Respaldo automático** a una carpeta elegida: una copia por día como máximo, conserva las últimas 3, 5 o 10 (solo borra las suyas, `list-master-auto-*.json`), más «Copiar ahora».
  - Indicador de sincronización en Ajustes (punto de color, «Sincronizado hace 2 min», último error).
  - «Deshacer» al borrar tarea, proyecto, lista o ítem (recupera de la papelera).
  - Buscador en el selector de proyectos (mover tareas y subproyectos).
  - **Compartir** en el menú del proyecto: lista numerada en texto con subproyectos y tareas (`1.`, `1.1.`, `[ ]`/`[x]`) para pegar en otro lado.
- **PWA de escritorio 2.13.1**: portada de proyecto visible solo en el detalle (con ajuste para mostrarla de entrada o con un toque), estados de tarea `pendiente`/`en_curso`/`en_pausa`, dependencias de tarea, proyecto o lista con buscador, vínculos azules clicables en descripciones (un solo recuadro que muestra la sintaxis solo al editar), sin agarradores en Pendientes porque se ordenan solas, subproyectos completados ocultos con «Ver hechas», selector de fecha nativo abierto en escritorio, todos los formularios (tarea, proyecto/subproyecto, lista e ítem) anchos a dos columnas con prioridad en tarjetas seleccionables, todos los campos con su ícono, ubicación con pin dentro del campo y vista previa con enlace al mapa, búsqueda móvil con Enter que abre el primer resultado, atajo `F2` para editar lo abierto, papelera con restauración, atajos configurables (incluido `Ctrl`/`⌘` + `Enter` para guardar), objetivo de proyecto multilínea y editable en el lugar, selección múltiple por mantener presionado con barra de acciones, estado con desplegable flotante, arrastre entre proyectos, autocompletado de emoji y migas de pan.
- Las tareas de lista tachadas conservan su lugar: solo las pendientes se reordenan arrastrando, con scroll automático cerca de los bordes y un acomodo animado entre filas. Un ítem arrastrado sobre una sublista se mete ahí y se puede devolver a la lista madre soltándolo sobre otro ítem; en la PWA, además, con opción de deshacer.
- Progreso calculado sobre el árbol de proyectos, sin contar listas.
- Export e import JSON con nombres de campo en español, validado y atómico.
- Tema claro, oscuro o del sistema, guardado en el celular.
- Base monocroma (blanco, negro y grises) con color semántico en prioridad, estado y progreso; detalle fiel a la tarjeta de referencia.
- **Conexión opcional con Segundo Cerebro** (2.10.0, sólo Android): en Ajustes se puede conectar la app con tu propia PC por la red local. Entonces tus proyectos, tareas, listas y preferencias son los mismos en los dos lados, con sincronización en los dos sentidos, funcionamiento sin conexión y «gana el cambio más nuevo». **Viene apagada**: sin activarla la app funciona sola, igual que siempre, y no hace ningún pedido de red. Ver [Conectar con Segundo Cerebro](#conectar-con-segundo-cerebro-opcional).
- Sin cuenta, sin nube, sin analytics ni permisos de almacenamiento. El permiso de red se usa para servir la Sesión Web dentro de la red local y, si escribís una ubicación con internet, para pedir sugerencias a OpenStreetMap (Nominatim). Esos pedidos llevan solo el texto que buscás, nunca el resto de tus datos.

El APK listo para instalar se publica como **`listmaster.apk`** en la raíz del repo y, además, en la release de GitHub de la versión actual. El archivo de la raíz **sí se versiona**: es la copia que se puede descargar aunque falle la CI. Los demás APKs (debug, `app-release.apk`) quedan ignorados.

Descarga directa de la última versión:

- <https://github.com/D-Madev/list_master/releases/latest/download/listmaster.apk>
- <https://github.com/D-Madev/list_master/raw/main/listmaster.apk>

Cualquier otro enlace puede apuntar a una versión vieja. El flujo completo de build y publicación está en [AGENTS.md](AGENTS.md).

El archivo **`list-master-import.json`** es un respaldo listo para importar: trae los proyectos en marcha del vault, el recordatorio personal y la lista del MCU en orden cronológico. Se importa desde **Ajustes → Importar JSON** y reemplaza todo el contenido actual.

## Stack

| Parte | Tecnología |
| --- | --- |
| Android | Kotlin 2.0.21, Jetpack Compose (BOM 2024.09.03), Material 3, Room 2.6.1 con KSP, Gson 2.10.1, minSdk 28, target/compileSdk 34, JDK 17, Gradle 8.9, AGP 8.5.2 |
| PWA | HTML + CSS + JavaScript ES modules, sin framework ni build. IndexedDB con espejo en `localStorage`, service worker cache-first, Web App Manifest y Figtree variable (OFL) |
| Pruebas | JUnit 4 + Robolectric + `kotlinx-coroutines-test` en Android; `node:test` en la PWA |
| Publicación | APK Android firmado con una clave fija versionada (`keystore/listmaster.jks`); PWA estática en GitHub Pages mediante `.github/workflows/pages.yml` |

No hay backend, cuentas, analytics ni CDN. La PWA no tiene dependencias: se sirve tal como está. La única excepción es la **Sesión Web**, donde el propio celular sirve la PWA dentro de la red local por un rato. Para la ubicación, el buscador usa Nominatim; el mapa no se embebe: el lugar elegido se muestra como tarjeta y se abre en OpenStreetMap con un toque, así que no hay mosaicos que puedan bloquearse. Si esos pedidos fallan, la ubicación se sigue pudiendo escribir a mano.

## Cómo está pensada

**Una app, dos clientes.** Android es el cliente nativo y `pwa/` es un gemelo web para iPhone. Comparten el mismo modelo de datos, las mismas reglas y el mismo formato de respaldo JSON, así que un export de Android se importa en la PWA y viceversa.

**Local-first.** No hay servidor que reciba datos. Android guarda en Room; la PWA en IndexedDB con espejo en `localStorage`. El hosting solo entrega archivos estáticos. La privacidad depende de que el dato nunca salga del dispositivo, no de una cuenta. En la Sesión Web el celular es el servidor y la base: el navegador pide y manda el JSON por la red local, y al cerrar la sesión no queda nada del lado de la computadora.

**Separación por capas.** En Android: dominio puro (`domain/`), persistencia (`data/`, Room), UI (`ui/`, Compose) y respaldo (`BackupCodec`). En la PWA: `domain.js` (reglas puras), `store.js` (persistencia), `views.js` + `app.js` (UI y acciones) y `backup.js` (JSON). Las reglas importantes —progreso, árboles, ciclos, profundidad, validación— viven en el dominio y se prueban sin UI.

**Decisiones que no se negocian:**

- El progreso se calcula, nunca se guarda.
- Proyectos y listas anidan hasta tres niveles; se validan ciclos y profundidad.
- Los IDs son UUID estables, también en el respaldo.
- Importar valida todo antes de reemplazar: es atómico.
- Los datos son personales: sin cuenta, sin nube, sin analytics.
- La UI usa una base monocroma con color semántico en prioridad, estado y progreso; Figtree; tema claro, oscuro o del sistema.
- En iPhone, la pestaña de Safari y la app instalada tienen almacenamientos separados; el JSON es el puente entre ambos.

**Flujo de uso.** Pendientes es la pantalla de inicio. Los proyectos y las listas se muestran como filas compactas que se expanden en el lugar. Las tareas se editan en una hoja, y desde ahí se pueden mover de proyecto sin recrearlas. Las listas no suman al progreso del proyecto.

## Cómo instalar

Descargá `listmaster.apk` (desde la release o desde la raíz del repo), copialo al celular y abrilo. Android va a pedir permiso para instalar apps de esa fuente; después se instala como cualquier APK. No requiere Android Studio ni conexión.

También se puede instalar por cable con `adb`:

```bash
/d/src/tools/android-sdk/platform-tools/adb.exe install -r listmaster.apk
```

Si Android dice que no puede instalar la actualización, el APK que está en el
celular se firmó con otra clave. Una sola vez: **Ajustes → Exportar Todo**,
desinstalar la app, instalar el APK nuevo e **Importar JSON**. Desde 2.2.0 todas
las versiones comparten la misma firma y se actualizan sin desinstalar.

## Versión web (iPhone)

En `pwa/` hay un gemelo web instalable en iPhone, con las mismas funciones y el mismo
formato de respaldo JSON. No tiene backend ni cuentas: los datos quedan en el navegador
del teléfono. Se instala desde Safari con **Compartir → Agregar a pantalla de inicio**. En escritorio la navegación pasa a una barra lateral con un buscador global (`Ctrl`/`⌘` + `K`) que devuelve proyectos, tareas, listas e ítems con su camino, y las tarjetas aprovechan el ancho en una grilla.

- [Cómo usar e instalar la PWA](pwa/README.md)
- [Cómo desplegarla](pwa/DEPLOY.md)
- [Privacidad](pwa/PRIVACY.md)

## Cómo compilar

No hace falta Android Studio: alcanza con el JDK 17 y el SDK de Android que ya están en esta PC. El proyecto usa el wrapper real de Gradle 8.9 versionado en la raíz.

```bash
export JAVA_HOME=/d/src/tools/jdk-17.0.20.1+1
./gradlew assembleDebug
```

El APK de debug queda en `app/build/outputs/apk/debug/app-debug.apk`.

Para generar el APK de release (firmado con la clave fija del repo, porque la app no va a Play Store):

```bash
export JAVA_HOME=/d/src/tools/jdk-17.0.20.1+1
./gradlew assembleRelease
```

El resultado queda en `app/build/outputs/apk/release/app-release.apk`.

Después copialo a la raíz como `listmaster.apk`, que es el archivo que se instala en el celular y que se versiona (ver [Flujo de cada cambio](#flujo-de-cada-cambio)).

```bash
cp app/build/outputs/apk/release/app-release.apk listmaster.apk
```

## Tests

```bash
export JAVA_HOME=/d/src/tools/jdk-17.0.20.1+1
./gradlew testDebugUnitTest
```

Cubren el cálculo de progreso, las reglas del árbol, la validación del export/import (incluidos archivos dañados, ciclos, profundidad e ids repetidos) y un smoke test de la navegación con Robolectric.

La PWA tiene su propia suite, sin dependencias:

```bash
cd pwa
node --test
```

Cubre las mismas reglas de dominio y la compatibilidad del JSON con Android.

## Respaldo

El único respaldo es el export manual desde **Ajustes → Exportar Todo**. Genera un JSON con proyectos, tareas, listas y papelera. **Importar JSON** reemplaza todo el contenido después de validar el archivo; la app pide confirmación y ofrece exportar primero.

El respaldo automático de Android está desactivado (`allowBackup="false"`) para que los datos no salgan del celular.

## Conectar con Segundo Cerebro (opcional)

Segundo Cerebro es el servidor personal de Matías (web + backend en su PC). Si lo tenés, en **Ajustes → Segundo Cerebro** podés:

1. Tocar **Buscar en la red** (la PC y el celular tienen que estar en el mismo Wi-Fi) o escribir la dirección, por ejemplo `192.168.1.20` (se agrega el puerto 8420).
2. Escribir la clave, si el servidor tiene `SC_TOKEN`.
3. Activar **Conectar con Segundo Cerebro**.

La primera vez, lo que ya tenés en el celular sube al servidor sin duplicarse y lo que hay en el servidor baja al celular. Después se sincroniza solo mientras la app está abierta (al abrirla, poco después de cada cambio y cada minuto). Sin conexión seguís trabajando y todo se envía al volver. Desconectar no borra nada del celular.

Cómo funciona por dentro: cada fila se compara con una «foto» de la última sincronización (`sync_foto`, versión 10 de la base) para saber qué cambió o se borró; los borrados viajan como lápidas; por fila gana la fecha más nueva. El contrato del servidor está en el README de `second_brain_web` (`/api/lm/sync`). La lógica está en `data/sync/` y se prueba sin Android (`SyncNucleoTest`) y con Room (`SyncMotorTest`). Las pruebas `SyncServidorReal*Test` corren contra un servidor de verdad si definís `LM_SERVIDOR` (por ejemplo `LM_SERVIDOR=http://127.0.0.1:8420 ./gradlew testDebugUnitTest`).

**Otra persona que usa List Master sola no tiene que hacer nada:** la conexión está apagada y la actualización conserva todos sus datos (la migración de la base sólo agrega).

## Flujo de cada cambio

Regla: **un cambio terminado se versiona, se prueba, se commitea, se pushea y se verifica en el destino**. No hay commits “para guardar” ni versiones a medias.

### 1. Subir la versión

| Qué cambió | Dónde | Qué hacer |
| --- | --- | --- |
| Android | `app/build.gradle.kts` | `versionCode` +1 y `versionName` nuevo |
| PWA, cambio de producto | `pwa/js/app.js` y `pwa/package.json` | Misma `APP_VERSION` / `version` que Android |
| Shell de la PWA | `pwa/sw.js` | Subir `CACHE_VERSION` (por ejemplo `2.13.0-r1`) |
| Solo documentación | — | No se toca la versión |

Reglas prácticas:

- Si el cambio afecta el producto en ambos clientes, Android y PWA comparten la misma versión.
- Si la PWA suma una función que también viaja dentro del APK, subí `versionCode`/`versionName`, corré `assembleRelease`, copiá el APK a la raíz y verificalo con `aapt` antes de commitear.
- Si es un arreglo **solo de la PWA** (CSS, caché, un texto), se mantiene `APP_VERSION` y se sube `CACHE_VERSION`. No hace falta volver a compilar el APK.
- Si es **solo Android**, se sube la versión de Android y se vuelve a compilar el APK; la PWA no cambia.
- Cualquier cambio en `styles.css`, `js/*.js`, íconos o fuentes de la PWA **obliga** a subir `CACHE_VERSION`, o el service worker sigue sirviendo la versión vieja.

### 2. Probar

Ejecutá solo lo que corresponda a la parte que tocaste:

```bash
# Android: tests y APK de release
export JAVA_HOME=/d/src/tools/jdk-17.0.20.1+1
./gradlew testDebugUnitTest
./gradlew assembleRelease

# Copiar el APK a la raíz: este archivo SÍ se versiona
cp app/build/outputs/apk/release/app-release.apk listmaster.apk
```

```bash
# PWA: tests y chequeo de sintaxis
cd pwa
node --test
for f in js/*.js sw.js; do node --check "$f" || exit 1; done
```

Antes de commitear, probar a mano lo que se tocó:

- Android: claro, oscuro, seguir al sistema, escala de fuente y un flujo real en el celular o emulador.
- PWA: abrir en Safari, instalar en pantalla de inicio, probar sin conexión y hacer un round-trip de export/import.
- Si el cambio toca datos o respaldo, probar también con un JSON de Android.

### 3. Commit y push

- Un commit por cambio terminado, en español y en imperativo: `Sube la version a 2.2.0: ...`.
- El commit incluye código, tests, versión, `listmaster.apk` y documentación en el mismo corte.
- El único APK versionado es `listmaster.apk` en la raíz; los demás quedan ignorados.

```bash
git add -A
git commit -m "Sube la version a 2.2.0: describe el cambio"
git push origin main
```

### 4. Publicar y verificar

- **PWA:** el push a `main` dispara `.github/workflows/pages.yml` y publica `pwa/` en
  <https://d-madev.github.io/list_master/>. Verificar en **Actions** que el deploy terminó
  en verde y abrir la URL en una ventana privada.
- **Android:** el push dispara `.github/workflows/android.yml`, que compila y crea la
  release `v<versión>` con `listmaster.apk`. Verificar en **Actions** que el job terminó
  en verde y descargar desde
  <https://github.com/D-Madev/list_master/releases/latest/download/listmaster.apk>.
  También queda la copia versionada en la raíz del repo. Se instala con
  `adb install -r listmaster.apk` o abriéndolo desde el teléfono.
- **Caché de la PWA:** si después del deploy se ve una versión vieja, confirmar que
  `CACHE_VERSION` cambió, recargar sin caché y, en el iPhone, cerrar y volver a abrir la
  app instalada. GitHub Pages tarda unos minutos en propagar; no alcanza con recargar
  una sola vez.

### 5. Cerrar

El cambio está terminado cuando:

- [ ] Los tests de la parte tocada pasan.
- [ ] La versión correcta quedó actualizada.
- [ ] El APK se regeneró si cambió Android y `listmaster.apk` quedó actualizado.
- [ ] `CACHE_VERSION` subió si cambió el shell de la PWA.
- [ ] Se probó a mano en claro y oscuro.
- [ ] El commit está pusheado a `main`.
- [ ] El deploy de la PWA está en verde y la URL abre.
- [ ] La release `v<versión>` de Android existe y descarga la versión nueva.
- [ ] Si hubo una decisión nueva, quedó anotada en `docs/decisiones/`.

## Documentación

- [Cómo se trabaja en este repo](AGENTS.md): build, tests, versión, publicación y reglas.
- [Alcance y decisiones](docs/decisiones/0000-alcance.md): qué entra, qué no, y qué está abierto.
- [Plataforma y stack](docs/decisiones/0001-plataforma-y-stack.md): la tecnología elegida y por qué.
- [Metodología](docs/decisiones/0002-metodologia.md): cortes verticales, tests y commits.
- [Modelo de datos](docs/decisiones/0003-modelo-de-datos.md): entidades, progreso, export/import y decisiones adoptadas.
- [Publicación del APK](docs/decisiones/0005-publicacion-del-apk.md): wrapper real, release automática y APK versionado.
- [Diseño](DESIGN.md): identidad visual, componentes, pantallas y criterios de UX/UI.
- [Prompt de inicio](docs/prompt-inicial.md): el prompt con el que arranca cada sesión de trabajo.
- [Tarjeta de progreso](docs/referencias/tarjeta-progreso.png): referencia visual de la tarjeta de proyecto.
- [Historial](docs/historial/propuesta-inicial-ia.md): la propuesta inicial de IA, sin revisar. No es el plan vigente.
