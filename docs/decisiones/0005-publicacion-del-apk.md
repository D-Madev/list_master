# 0005: Publicación del APK

- **Estado:** aprobada e implementada.
- **Fecha:** 28 de noviembre de 2026.
- **Relación:** corrige el flujo de build de `0001-plataforma-y-stack.md` y la regla
  de no versionar APKs de `0002-metodologia.md`.

## El problema

Durante la puesta a punto de la CI se acumularon parches que no eran una build de
verdad:

- un `gradlew` falso dentro de `app/` que llamaba al Gradle del sistema;
- un `gradle-wrapper.jar` de 501 bytes que no era un jar, solo un properties;
- `gradlew` y `gradle/wrapper` en el módulo `app/` en vez de la raíz del proyecto;
- zips de toolchains (`cmdline-tools.zip`, `gradle-7.6.3-bin.zip`,
  `gradle-8.5-bin.zip`) y una carpeta `gradle-7.6.3/` descomprimida en la raíz;
- tres copias del mismo APK (`ListMaster.apk`, `app-release.apk`,
  `listmaster-apk/app-release.apk`);
- un workflow que compilaba desde `app/` con el Gradle del runner en vez del
  wrapper, y que solo dejaba el APK como artifact temporal.

Resultado: no había una URL estable para descargar la versión nueva. Cualquier
enlace viejo seguía bajando 2.1.0, el artifact caducaba a los 30 días y no se
sabía cuál de los tres APKs era el bueno.

## La decisión

1. **El proyecto Gradle es la raíz.** El wrapper real de Gradle 8.9 se versiona en
   `gradle/wrapper/` y se corre `./gradlew` desde la raíz. No hay wrapper ni
   `gradlew` dentro de `app/`.
2. **Un solo APK publicado: `listmaster.apk` en la raíz, versionado.** Es el que
   se instala en el celular y el que se descarga desde el repo. Los APKs de
   debug y `app-release.apk` siguen ignorados.
3. **Cada push a `main` publica una release `v<versión>`** con el APK adjunto.
   El workflow compila con el wrapper desde la raíz y sube el artifact con la
   versión en el nombre.
4. **Una sola clave de firma, versionada:** `keystore/listmaster.jks`. La usan la
   PC y la CI. Antes, cada build usaba la clave de debug de su máquina, así que
   el APK de la CI no se podía instalar encima del APK compilado en la PC
   (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`): Android seguía mostrando la versión
   vieja aunque el archivo descargado fuera nuevo.
5. **Dos URLs oficiales de descarga**, ninguna más:
   - <https://github.com/D-Madev/list_master/releases/latest/download/listmaster.apk>
   - <https://github.com/D-Madev/list_master/raw/main/listmaster.apk>

## Por qué

- Un APK de 20 MB entra sin problema en el repo y no depende de que la CI esté
  verde para poder instalarlo.
- La release da una URL que siempre apunta a la última versión y un historial
  visible de qué se publicó.
- El wrapper real hace que la build local y la de CI usen la misma versión de
  Gradle; deja de depender de lo que tenga instalado el runner.
- El nombre en minúsculas (`listmaster.apk`) evita confusiones entre mayúsculas
  en Windows, Linux y las URLs.

## Costo aceptado

- Cada versión agrega ~20 MB al historial de git. Para un proyecto personal con
  releases espaciadas es aceptable; si algún día molesta, se puede dejar de
  versionar el archivo y quedarse solo con la release.
- El APK de la raíz puede quedar desactualizado si alguien pushea sin correr
  `assembleRelease`. La checklist de cierre y la release automática lo detectan.

## Reglas que quedan

- El único APK versionado es `listmaster.apk` en la raíz.
- No se commitean toolchains descargados ni carpetas de Gradle descomprimidas.
- No se inventan wrappers ni scripts que llamen a un Gradle externo.
- La versión del APK se verifica con `aapt dump badging listmaster.apk` antes de
  commitear.
- La firma no se cambia: `keystore/listmaster.jks` es la identidad de la app.

## Migración desde una firma distinta

Si un APK nuevo no se deja instalar encima del que ya está en el celular
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE` o “app no instalada”), es porque el
instalado se firmó con otra clave. Una sola vez:

1. **Ajustes → Exportar Todo** en la app vieja y guardar el JSON.
2. Desinstalar la app.
3. Instalar el APK nuevo.
4. **Ajustes → Importar JSON** con el respaldo.

Después de eso, todas las versiones siguientes usan la misma clave y se
actualizan sin desinstalar.

## Archivos

- `gradlew`, `gradlew.bat`, `gradle/wrapper/`: wrapper real versionado.
- `keystore/listmaster.jks`: clave de firma compartida entre la PC y la CI.
- `.github/workflows/android.yml`: build desde la raíz, artifact y release.
- `.gitignore`: excepción `!listmaster.apk` y bloqueo de toolchains.
- `AGENTS.md`: instructivo completo de build, pruebas y publicación.
- `README.md`: cómo compilar, instalar y descargar.
