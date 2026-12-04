# Cómo se trabaja en este repo

Este archivo es el instructivo para cualquier persona o agente que toque el
proyecto. Si algo de acá no coincide con lo que ves, **gana este archivo** y hay
que corregir la documentación en el mismo commit.

## Mapa del proyecto

```
list_master/
├── build.gradle.kts          Proyecto Gradle raíz (versiones de plugins)
├── settings.gradle.kts       Repositorios y módulo :app
├── gradlew / gradlew.bat     Wrapper real de Gradle (se versiona)
├── gradle/wrapper/           Wrapper real de Gradle (se versiona)
├── local.properties          Ruta del SDK local (NO se versiona)
├── app/                      Módulo Android
│   ├── build.gradle.kts      Versión, SDK, dependencias, firma
│   ├── src/                  Código Kotlin, recursos y tests
│   └── schemas/              Esquemas de Room (se versionan)
├── pwa/                      Gemelo web (sin build, sin dependencias)
├── docs/                     Decisiones, referencias e historial
├── listmaster.apk            APK de la versión actual (SÍ se versiona)
└── .github/workflows/        android.yml (APK + release) y pages.yml (PWA)
```

**El proyecto Gradle es la raíz, no `app/`.** El wrapper va en la raíz y todos
los comandos se corren desde la raíz. No hay `gradlew` dentro de `app/`.

## Toolchain

| Pieza | Dónde / versión |
| --- | --- |
| JDK | 17 (`/d/src/tools/jdk-17.0.20.1+1` o el `JAVA_HOME` del sistema) |
| Gradle | 8.9, provisto por el wrapper (`./gradlew`) |
| Android SDK | `D:/src/tools/android-sdk` (platform 34, build-tools 34.0.0) |
| `local.properties` | `sdk.dir=D:/src/tools/android-sdk` (local, ignorado por git) |

En Windows, desde Git Bash:

```bash
export JAVA_HOME=/d/src/tools/jdk-17.0.20.1+1
```

### Firma

La release se firma con **`keystore/listmaster.jks`**, versionado a propósito
(alias `androiddebugkey`, contraseña `android`). La usan tanto la PC como la CI.
No se cambia nunca: si cambia la clave, Android rechaza instalar la versión nueva
encima de la vieja (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) y hay que desinstalar,
perdiendo los datos si no se exportó antes.

## Compilar y probar

Siempre desde la raíz del repo.

```bash
# Tests de Android
./gradlew testDebugUnitTest

# APK de release (firmado con keystore/listmaster.jks: la app no va a Play Store)
./gradlew assembleRelease

# Copiar el APK a la raíz con el nombre que se publica
cp app/build/outputs/apk/release/app-release.apk listmaster.apk
```

Verificar que el APK es la versión correcta **antes** de commitear:

```bash
/d/src/tools/android-sdk/build-tools/34.0.0/aapt.exe dump badging listmaster.apk | head -1
# package: ... versionCode='22' versionName='2.2.0' ...
```

La PWA no tiene build:

```bash
cd pwa
node --test
for f in js/*.js sw.js; do node --check "$f" || exit 1; done
```

## Versión

| Qué cambió | Dónde |
| --- | --- |
| Android | `app/build.gradle.kts`: `versionCode` +1 y `versionName` nuevo |
| PWA (producto) | `pwa/js/app.js` (`APP_VERSION`) y `pwa/package.json` |
| Shell de la PWA | `pwa/sw.js` (`CACHE_VERSION`) |
| Solo documentación o build | No se toca la versión |

Android y PWA comparten versión cuando el cambio es de producto en ambos. Un
arreglo solo de PWA sube `CACHE_VERSION`, no la versión.

Si el cambio de la PWA también viaja dentro del APK (porque la app embebe la PWA
para la Sesión Web), se sube `versionCode`/`versionName` en `app/build.gradle.kts`,
se reconstruye el APK y se versiona `listmaster.apk` en la raíz. No alcanza con
pushear: el APK de la raíz quedaría con la PWA vieja.

## Publicar

1. Tests de la parte tocada en verde.
2. `./gradlew assembleRelease` y `cp ... listmaster.apk`.
3. Verificar `versionName` con `aapt` (ver arriba).
4. Commit en español e imperativo, con código, tests, versión y docs juntos.
5. `git push origin main`.

El push a `main` dispara `.github/workflows/android.yml`, que:

- compila con el wrapper real desde la raíz,
- publica el APK como artifact `listmaster-apk-<versión>`,
- crea o actualiza la release **`v<versión>`** con el asset `listmaster.apk`.

El APK de la raíz también se versiona, así que queda descargable aunque la CI
falle. Los dos caminos de descarga válidos son:

- Última release: <https://github.com/D-Madev/list_master/releases/latest/download/listmaster.apk>
- Archivo del repo: <https://github.com/D-Madev/list_master/raw/main/listmaster.apk>

Si una descarga devuelve una versión vieja, es una URL vieja o una release
vieja: usar siempre las dos de arriba. No hay otra fuente oficial.

## Reglas que evitan el desastre

- **No** inventar un wrapper falso ni scripts `gradlew` que llamen a un Gradle
  del sistema. El wrapper real se genera una vez y se versiona.
- **No** poner `gradlew` ni `gradle/wrapper` dentro de `app/`.
- **No** commitear zips de toolchains (`cmdline-tools.zip`, `gradle-*-bin.zip`)
  ni carpetas de Gradle descomprimidas. Están en `.gitignore`.
- **No** commitear APKs sueltos (`app-release.apk`, `ListMaster.apk`): el único
  APK versionado es `listmaster.apk` en la raíz.
- **No** editar un APK a mano ni subir un APK que no salió de `assembleRelease`
  en este commit.
- **No** commitear `local.properties`, keystores ni credenciales.
- Un commit por cambio terminado; nada de commits “para guardar”.

## Si la CI falla

1. Leer el paso que falló en **Actions → Compilar APK Android**.
2. Reproducir localmente con `./gradlew assembleRelease` desde la raíz.
3. Corregir la causa, no el síntoma: nada de `continue-on-error` para tapar un
   build roto.
4. Si el APK de la raíz ya está bueno, la release se puede crear a mano:
   `gh release create v2.2.0 listmaster.apk --title "List Master 2.2.0"`.

## Si la build local se cuelga

En esta PC el daemon de Kotlin a veces no conecta y Gradle sigue en modo
in-process:

```
e: Could not connect to Kotlin compile daemon
Using fallback strategy: Compile without Kotlin daemon
```

No es un error: la compilación continúa, solo tarda más. Si se hace eterna, la
vía confiable es pushear a `main` y dejar que la CI compile; el APK queda en la
release y en `listmaster.apk`.
