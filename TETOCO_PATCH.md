# Parche multi-touch para Winlator 11.2 + Tetote

Este parche hace que Winlator mande **todos los dedos** (no solo un clic) al plugin
`TetocoTouch.dll` que corre dentro del juego. El plugin los convierte en
`UnityEngine.Touch` reales, con fases `Began / Moved / Stationary / Ended` por dedo.

La comunicación es por **TCP local**:

- Winlator (app Android) escucha el toque y conecta a `127.0.0.1:47832`.
- El plugin BepInEx dentro de Wine abre ese puerto y recibe los eventos.

No se toca Wine ni el motor. Solo se agrega el puente en Winlator y se usa el
plugin que ya está en `BepInEx/plugins/TetocoTouch.dll`.

---

## Ramas

- **`main`**: base actual del fork (Winlator 11.2 + cambios upstream
  posteriores). El parche se aplica con `.tetoco-patch/` desde el workflow.
  Cada push compila y publica un GitHub Release.
- **`tetoco-11.2-official`**: baseline oficial de Winlator 11.2 (`3981d86`).
  Mismo parche, pensado para reproducir el APK oficial.

> En `main` no uses `apply.sh` ni `winlator.patch` directamente: están generados
> contra `3981d86`. Usá `.tetoco-patch/` (el workflow ya lo hace).

> **Importante (APK que funciona):** el workflow de `main` compila por defecto
> la rama `tetoco-11.2-official`, no `main`. Los cambios de Vortek posteriores a
> `3981d86` que tiene `main` hacen fallar D3D11 en Tetote
> (`d3d11: failed to create factory (80004005)`) y dejan el juego en negro.
> Para compilar `main` a propósito, lanzá el workflow a mano con
> `source_ref = main`. Para jugar, usá el build por defecto (baseline 11.2).

## Estado actual

- **Último cambio de código:** `8ef450f` (lazy-connect + mouse para menús),
  adaptado sobre la base actual de `main`.
- **Build:** automático en cada push a `main`; release con tag `tetoco-<run>`.
- **Fuente del APK:** por defecto `tetoco-11.2-official` (baseline oficial
  `3981d86`), que es la que funciona con Tetote.
- **Último build del baseline:** run `47672241665`, release `tetoco-14`,
  APK `WinlatorTetoco-11.2-14.apk`.
- **SHA-256 del APK:** `9372cfc109e001876599a5062e69feab2d6c6bd27e75decca0c1ad159456bf1a`.
- **APK:** se descarga desde GitHub Releases o desde el artifact
  `winlator-tetoco-debug`.

Comportamiento actual:

- El bridge TCP conecta **recién con el primer toque real** (lazy-connect).
- El **mouse sigue activo** para menús/UI.
- El **gameplay** usa los touches del bridge.
- Si el plugin no está corriendo, queda el fallback de mouse de un solo dedo.
- El menú y el gameplay pueden recibir mouse + touch a la vez; si en alguna
  pantalla aparece un doble toque, se puede afinar después.

---

## Cómo funciona

```
dedo en pantalla
  -> InputControlsView
  -> TouchForwarder (TCP 127.0.0.1:47832)
  -> TetocoTouch.dll
  -> Lod.Input.get_touches / get_touchCount
  -> Unity / Tetote

y en paralelo:
  -> TouchpadView (mouse) para menús y UI
```

Formato del paquete:

- Magic `TCT1`, versión `1`, tipo `1`, cantidad de eventos (`uint16`).
- Cabecera de 8 bytes; cada evento ocupa 20 bytes.
- Todo little-endian.
- Coordenadas normalizadas `0..1` con origen abajo-izquierda.
- Cada evento: `id`, `action`, `reserved`, `x`, `y`, `pressure`, `timeMs`.

Detalles del `TouchForwarder`:

- El hilo se inicia al abrir el juego, pero **no conecta** hasta que hay un
  paquete táctil en la cola.
- Si el plugin no está, reintenta cada 500 ms sin bloquear la UI.
- Si la cola se llena, tira el paquete más viejo para no acumular latencia.
- Ignora eventos de mouse y `ACTION_HOVER_*`.

---

## Archivos de esta carpeta

### Fuentes Java del parche

- **`TouchForwarder.java`**
  Puente TCP. Junta todos los punteros del `MotionEvent`, traduce coordenadas
  con el `XForm` de Winlator y manda los paquetes al plugin.

- **`TouchpadView.java`**
  Crea y arranca el `TouchForwarder`, expone `forwardTouchEvent()` y lo detiene
  al cerrar la vista.

- **`InputControlsView.java`**
  En cada `MotionEvent` llama a `forwardTouchEvent(event)` y además sigue
  pasando el evento al touchpad para que funcionen los clicks de mouse del menú.

- **`ShortcutSettingsDialog.java`**
  Agrega el spinner **Orientation** (Auto / Horizontal / Vertical) y guarda
  `orientation`, `screenSize` y `execArgs` en el `.desktop` del shortcut.

- **`XServerDisplayActivity.java`**
  Lee la orientación del shortcut antes de `super.onCreate()` y aplica
  `setRequestedOrientation(...)`.

- **`AndroidManifest.xml`**
  Deja de forzar `sensorLandscape` en `XServerDisplayActivity`; la orientación
  la decide el shortcut.

- **`arrays.xml`** y **`shortcut_settings_dialog.xml`**
  Opciones del spinner y control visual del diálogo.

### Compilación y aplicación

- **`build.yml`**
  Workflow de GitHub Actions. Copia `.tetoco-patch/` al repo de Winlator,
  ejecuta `./gradlew assembleDebug`, sube el APK como artifact y crea un
  GitHub Release con el APK.

- **`.github/workflows/build-tetoco.yml`**
  El mismo workflow con la ruta que espera GitHub.

- **`apply.sh`**
  Aplica el parche a un checkout local:
  `bash apply.sh /ruta/al/repo/winlator-app`.

- **`winlator.patch`**
  Diff directo contra la base `3981d86`. Se aplica con `git apply winlator.patch`
  desde la raíz del repo de Winlator. Es una alternativa a `apply.sh`.

- **`repo-files/`**
  Copia lista para subir a un fork: incluye `.tetoco-patch/`, el workflow y
  `TETOCO_PATCH.md`. Si actualizás el parche, mantené esta carpeta sincronizada.

### APKs

Esta carpeta **no guarda APKs**. Cada push a `main` compila y publica el APK
en **GitHub Releases** (tag `tetoco-<run>`); también queda disponible como
artifact `winlator-tetoco-debug` en la corrida de Actions.

Cada build de Actions tiene una firma debug distinta, así que hay que
desinstalar Winlator antes de instalar.

### Plugin del juego

- **`TetocoTouch.cs`**
  Fuente del plugin `TetocoTouch 1.2.0`. Abre el servidor TCP en `47832`,
  recibe los paquetes y engancha `Lod.Input.get_touches` / `get_touchCount`
  con Harmony. Si no hay bridge, usa el fallback de mouse.

---

## Plugins del juego

En la carpeta del juego deben estar:

```text
BepInEx/plugins/tetoco.dll          -> v1.0.4 (evita el error 300)
BepInEx/plugins/TetocoTouch.dll     -> 1.2.0 (bridge multi-touch)
BepInEx/plugins/backup/             -> backups de versiones anteriores
```

`tetoco.dll` es el plugin base de Tetote; `TetocoTouch.dll` es el nuestro.
Si actualizás `tetoco.dll`, hacé backup del anterior antes de reemplazarlo.

---

## Requisitos

- Código fuente de este fork (rama `main`) o **Winlator 11.2** oficial:
  https://github.com/brunodev85/winlator-app (base `3981d86`, para la rama
  `tetoco-11.2-official`).
- Android Studio con SDK 35, NDK 24.0.8215888 y CMake 3.22.1, o GitHub Actions.
- JDK 17.
- BepInEx instalado en el juego y los plugins de la sección anterior.

### Antes de desinstalar: respaldar contenedores

Winlator guarda los contenedores en su almacenamiento privado. Sin root no se
pueden copiar desde un explorador normal. Opciones:

1. Abrir Winlator → menú del contenedor → **File Manager** → copiar la carpeta
   del contenedor a `Download/WinlatorBackup`.
2. Con ADB y el teléfono desbloqueado, usar `run-as` o `adb backup` (puede
   fallar en Android 12+).
3. Si el contenedor es nuevo y no importa rehacerlo, saltar este paso.

Después de instalar el APK parcheado, restaurar la carpeta con el File Manager
de Winlator o con `tar` por ADB.

---

## Compilar

### Opción A: GitHub Actions (recomendado: baseline 11.2)

1. Hacer push a `main` (o correr **Actions → Build Winlator Tetoco → Run workflow**).
2. El workflow compila por defecto `tetoco-11.2-official`, aplica
   `.tetoco-patch/`, y publica el APK en **Releases** (tag `tetoco-<run>`).
3. Descargar el APK desde Releases o desde el artifact `winlator-tetoco-debug`.
4. Desinstalar Winlator oficial e instalar el APK descargado.

Si querés compilar la base nueva de `main` (puede fallar D3D11 en Tetote),
lanzá el workflow a mano y poné `source_ref = main`.

### Opción B: local sobre `tetoco-11.2-official`

```bash
git clone https://github.com/jose-alejandro-loaiza-lopez/winlator-app
cd winlator-app
git checkout tetoco-11.2-official

# Aplicar los archivos del parche (o usar apply.sh):
cp .tetoco-patch/TouchForwarder.java    app/src/main/java/com/winlator/widget/
cp .tetoco-patch/TouchpadView.java      app/src/main/java/com/winlator/widget/
cp .tetoco-patch/InputControlsView.java app/src/main/java/com/winlator/widget/
cp .tetoco-patch/ShortcutSettingsDialog.java app/src/main/java/com/winlator/contentdialog/
cp .tetoco-patch/XServerDisplayActivity.java app/src/main/java/com/winlator/
cp .tetoco-patch/shortcut_settings_dialog.xml app/src/main/res/layout/
cp .tetoco-patch/arrays.xml app/src/main/res/values/
cp .tetoco-patch/AndroidManifest.xml app/src/main/

./gradlew assembleDebug
```

Para desarrollar sobre `main`, cambiá `git checkout main`. Ojo: la base nueva de
`main` puede dejar Tetote en negro por los cambios de Vortek; para jugar usá el
baseline `tetoco-11.2-official`. En `main`, **no** uses `apply.sh` ni
`winlator.patch`: esos están pensados para la base oficial `3981d86`.

### Opción C: Android Studio

1. Abrir el fork en la rama `tetoco-11.2-official` (o `main` solo para probar).
2. Copiar los archivos de `.tetoco-patch/` a sus rutas correspondientes, o
   correr el workflow de Actions.
3. Verificar en **SDK Manager**: Android SDK Platform 35, Build-Tools 35.0.0,
   NDK 24.0.8215888, CMake 3.22.1.
4. Build → **Build APK(s)** / `./gradlew assembleDebug`.

---

## Instalar

Cada build de GitHub Actions genera una **firma debug distinta**, así que no se
puede actualizar encima de otro APK con `adb install -r`. Hay que desinstalar
completo y restaurar los datos.

```bash
adb -s 127.0.0.1:5555 shell am force-stop com.winlator
adb -s 127.0.0.1:5555 uninstall com.winlator
adb -s 127.0.0.1:5555 install -r -g app-debug.apk

# Restaurar backup de datos (ejemplo con tar):
adb -s 127.0.0.1:5555 exec-in run-as com.winlator tar -xf - < winlator-data-backup.tar
```

En MIUI/HyperOS, desbloqueá el teléfono antes de instalar por ADB; si no,
aparece `INSTALL_FAILED_USER_RESTRICTED`.

---

## Configurar el shortcut

1. En Winlator, editar el shortcut del juego.
2. **Orientation:** `Vertical`.
3. **Screen Size:** `1080x1920`.
4. **Exec Args:** vacío.
   - Si el juego abre negro o con resolución rara, probar:
     `-screen-width 1080 -screen-height 1920 -nolog`
5. Guardar y abrir el shortcut.
6. Usar un perfil de controles **vacío** (por ejemplo `tetote.icp`). Si hay
   botones en pantalla, esos toques también pueden llegar al juego.

El contenedor puede seguir en `1920x1080`; el shortcut pisa la resolución y la
orientación.

### Gráficos

La combinación verificada fue **DXVK 1.10.3 + Vortek** sobre Mali-G720, con la
base oficial **`tetoco-11.2-official` (`3981d86`)**.

Si aparece `d3d11: failed to create factory (80004005)` o
`d3d11: failed to create device and context`, el problema es el wrapper
gráfico, no el touch:

- Verificá que el APK sea el build por defecto del workflow (baseline 11.2).
  Un APK compilado desde `main` puede fallar por los cambios nuevos de Vortek.
- Probar **DXVK 2.4.1** desde el engranaje de configuración de DXVK.
- O cambiar **DX Wrapper** a **WineD3D** para descartar.

---

## Verificar que funciona

Con el juego abierto:

```bash
adb -s 127.0.0.1:5555 logcat -s TetocoTouch
```

Deberías ver al abrir el juego:

```text
forwarder started, target 127.0.0.1:47832
```

Y al primer toque real:

```text
connected to plugin on 127.0.0.1:47832
```

En `BepInEx/LogOutput.log` del juego:

```text
[TetocoTouchBridge] bridge listening on 127.0.0.1:47832
```

Y al primer toque:

```text
[TetocoTouchBridge] bridge connected
```

El log de Unity está en:

```text
AppData/LocalLow/Taito/Vision/output_log.txt
```

---

## Troubleshooting

- **El menú no responde a taps**
  El menú usa clicks de mouse. El parche actual siempre pasa el evento al
  touchpad, así que debería funcionar. Si no, verificar que el APK instalado
  sea el del último build y que `InputControlsView` tenga el fix del mouse.

- **Doble toque en alguna pantalla**
  Pasa porque el mouse y el bridge mandan input a la vez. Se puede afinar para
  mandar mouse solo con un dedo o solo cuando el bridge no esté conectado.

- **El primer toque no conecta**
  Es normal: el bridge conecta con el primer paquete táctil. Esperar un segundo
  después de abrir el juego. Si no conecta, revisar que `TetocoTouch.dll` esté
  cargado y que el puerto `47832` esté libre.

- **Conecta pero no hay multi-touch**
  Revisar que el APK sea el parcheado, que el shortcut apunte al mismo juego y
  que `TetocoTouch.dll` sea la versión 1.2.0.

- **Los toques caen corridos**
  Verificar que el shortcut use `1080x1920` y que el juego esté en fullscreen.
  El parche usa el `XForm` y `screenInfo` de Winlator, así que debería respetar
  el letterboxing.

- **Pantalla negra al iniciar**
  Revisar `output_log.txt`. Si hay error de D3D11, cambiar DXVK/WineD3D. No es
  el touch.

- **Abre chico o negro en vertical**
  El shortcut está heredando el `Screen Size` del contenedor. Poner
  `1080x1920` en el shortcut y, si hace falta, los Exec Args de
  `RunVisionProd.bat`.

- **Se cierra al cargar personaje**
  Revisar si el crash es de Unity o del plugin:
  - `BepInEx/LogOutput.log` sin excepción de C#.
  - `Temp/Taito/Vision/Crashes/*/error.log` con `UnityPlayer.dll Access Violation`.
  Si el crash es nativo de Unity, probar sin `TetocoTouch.dll` (renombrarlo a
  `.bak`) para aislar. Si sin el plugin no crashea, avisar y se ajusta el
  bridge.

- **Puerto ocupado**
  Cambiar `TouchForwarder.PORT` y `Port` en `TetocoTouch.cs`, y recompilar
  ambos.

- **Firma incompatible al instalar**
  Desinstalar completo: `adb shell pm uninstall com.winlator` y volver a
  instalar. `adb uninstall -k` no siempre limpia el registro de firma.

---

## Debug vs release

El APK que usamos es `assembleDebug`, pero **no es más lento** por eso:

- El APK oficial 11.2 también está firmado con la debug key.
- Las libs nativas se compilan con `-O2` en ambos casos.
- Lo pesado (Box64, Wine, DXVK, Unity) son binarios precompilados que no
  cambian según el tipo de build del APK.
- El proyecto no tiene un `release` configurado; `assembleRelease` saldría sin
  firmar y con `minify` apagado.

Si querés probar un release de todos modos, hay que configurarlo y firmarlo,
pero no se espera una mejora de FPS.

---

## Notas de mantenimiento

- La fuente de verdad es la rama remota `tetoco-11.2-official`
  (`.tetoco-patch/` + `TetocoTouch.cs`).
- `repo-files/` es una copia para subir al fork; mantenerla sincronizada.
- `winlator.patch` se genera contra la base `3981d86`. Si tu checkout es otro,
  usá `apply.sh` o el workflow con `.tetoco-patch/`.
- Los APKs no se versionan en esta carpeta; se descargan desde Releases o
  desde el artifact de Actions.
- Documentación remota: `TETOCO_PATCH.md` en la raíz del fork y
  `.tetoco-patch/README.md` como puntero.
