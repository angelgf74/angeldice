# Angel Dice

Juego de memoria de colores y secuencias, al estilo *Simon Says*. La app ilumina una secuencia de sectores de colores con su sonido; el jugador debe repetirla tocando los sectores en el mismo orden. Cada acierto añade un paso más a la secuencia. El objetivo: llegar al nivel más alto posible.

- Número de sectores configurable (de 3 a 8, 4 por defecto).
- Sonido sintetizado en tiempo real con la Web Audio API, sin ficheros de audio.
- Récord personal guardado en el dispositivo.
- Funciona sin conexión.

Disponible en dos versiones que comparten el mismo código de juego:

| Versión | Tecnología | Publicidad |
|---|---|---|
| **Web (PWA)** | HTML/CSS/JS puro, instalable, Service Worker cache-first | Google AdSense |
| **Android** | Apache Cordova (`cordova-android` 15.1) | AdMob con consentimiento (UMP) |

## Estructura

```
angeldice/
├── shared/           Código común a ambas plataformas
│   ├── css/app.css
│   └── js/game.js    Lógica completa del juego (Modal, Sonido, juego)
├── pwa/              Versión web
│   ├── index.html
│   ├── manifest.json
│   └── sw.js         Service Worker
├── srv.json          Publicación de la PWA con srv
├── deploy/           Paso propio de srv (versión de caché de sw.js)
└── android/          Proyecto Cordova
    ├── config.xml
    ├── www/          Web empaquetada en la app
    ├── hooks/        Parches sobre el proyecto Android generado
    ├── android-config/  Reglas de R8 / minificación
    └── release/      Scripts de build y firma, notas de versión
```

En local, `pwa/shared` es una *junction* de directorio (`mklink /J`) que apunta a `shared/`. Git no guarda junctions: en un clon nuevo aparece como copia normal. Para recrearla en Windows, desde la raíz del repositorio:

```bat
rmdir /s /q pwa\shared
mklink /J pwa\shared shared
```

`android/www/shared` es una copia normal (cordova-android 15 no puede copiar una junction en Windows): la rehace desde `shared/` el hook `android/hooks/sync-shared.js` antes de cada build.

## Versión web (PWA)

El Service Worker solo se registra en `localhost` o bajo HTTPS, así que hay que servir la carpeta con un servidor local (no vale abrir el fichero con `file://`):

```bash
cd pwa
python -m http.server 8080
# o bien
npx serve .
```

Y abrir `http://localhost:8080`.

### Despliegue

Con `srv` (la herramienta de publicación del servidor), desde el repositorio y con todo en un commit:

```bash
srv subir            # ensayo: qué cambia frente a lo publicado
srv subir --publicar # publica en https://angeldice.angelgf.com.es/
srv volver           # vuelve a la versión anterior (ensayo; --publicar para hacerlo)
```

`srv.json` dice qué ficheros de `pwa/` se publican. Al empaquetar, `deploy/version-de-cache.mjs` cambia la versión de caché en el `sw.js` publicado para que los clientes descarguen los nuevos assets; el `sw.js` del repositorio no cambia.

## Versión Android

Requisitos:

- Node.js y Cordova CLI
- Android SDK (`ANDROID_HOME`)
- JDK 21 (por ejemplo, el JBR incluido en Android Studio)
- Gradle 8.14

```bash
cd android
npm install
cordova platform add android
cordova build android            # build de depuración
```

La release firmada y su publicación en Google Play se hacen con `gplay` (herramienta propia), desde `android/`:

```bash
gplay version --parche        # sube la versión en config.xml
gplay compilar                # AAB firmado en android/release/
gplay subir --canal internal  # ensayo; con --publicar, de verdad
```

El keystore de firma y su contraseña no están en el repositorio.

### Hooks de Cordova

`platforms/` se regenera con cada `cordova platform add`, por eso las personalizaciones nativas viven en hooks:

- `hooks/after_prepare/set_immersive.js`: modo inmersivo (oculta barras del sistema).
- `hooks/after_prepare/back_to_background.js`: el botón "atrás" envía la app a segundo plano en lugar de cerrar la actividad (evita un cierre inesperado del WebView con el SDK de anuncios cargado).
- `hooks/copy-android-config.js`: copia la configuración de R8 de `android-config/` al proyecto generado.

## Autor

Ángel Galán Fernández
