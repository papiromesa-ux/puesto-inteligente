# Puesto Inteligente 🍎

Aplicación Android **nativa** (Java + vistas del sistema, sin AndroidX ni dependencias externas) para vendedores de frutas: arma pedidos tocando productos, calcula el total al instante, incluye una **calculadora** para contar bandejas y bolsas por precio, guarda clientes e historial, toma fotos y videos privados (o los importa de tu galería), y te ayuda con un asistente en español con voz.

- **Paquete:** `com.puestointeligente.app`
- **Versión:** 1.0.3 (versionCode 4)
- **Android:** 8.0 Oreo o superior (minSdk 26), compilada contra Android 15 (compileSdk/targetSdk 35)
- **APK firmado:** descárgalo desde **[Releases](../../releases/latest)** (archivo `puesto-inteligente-v1.0.3.apk`)

> El nombre que se muestra en el teléfono es **Puesto Inteligente**; dentro de la app puedes cambiar el nombre de tu puesto (Ajustes → Nombre de la app) y se usa en la cabecera, recibos y candado.

---

## Instalar en el teléfono

1. Descarga el APK desde [Releases](../../releases/latest).
2. Ábrelo en el teléfono. Si Android pide permiso, activa **Instalar apps desconocidas** para el navegador o el administrador de archivos.
3. Abre **Puesto Inteligente**. La primera vez se crea el catálogo de ejemplo con 40 productos en 10 categorías.

El APK del release está firmado con la llave comunitaria pública del repositorio; la verificación de firma se hace automáticamente en GitHub Actions en cada compilación.

---

## Qué hace

### Pedido (pantalla principal)
- Catálogo táctil agrupado por categorías con chips de filtro y 40 productos de ejemplo (frutas, dulces y jugos) a `$1.00`.
- Toca un producto para sumar 1; el botón verde `− cantidad` sobre la tarjeta resta 1; mantener presionada la tarjeta también resta.
- Barra inferior de vidrio con el **total instantáneo**, número de artículos y el nombre del pedido: si le pones cliente dice **`PEDIDO DE MATILDA · 3 ARTÍCULOS`** y al tocarla se abre la hoja **«Pedido de Matilda»** con pasos `−` / `+` por producto.
- La barra muestra la nota del pedido si la escribiste, o «Sin cliente · toca para agregar» si aún no tiene dueño. Todo el pedido en curso queda guardado aunque cierres la app.
- Botón **Cobrar**: elige cliente, nota opcional, forma de pago (Efectivo, Transferencia, Tarjeta), efectivo recibido y **vuelto** calculado; guarda como **pagado** o **pendiente**.
- **Nuevo pedido** (botón `+` en Pedidos o desde el asistente): pide el nombre del cliente, muestra clientes recientes y, si ya hay un pedido en curso, permite seguir con él, cobrarlo, guardarlo como pendiente o descartarlo.

### Calculadora
- Botón **«Calculadora»** arriba del catálogo (o pídeselo al asistente: «abre la calculadora»).
- Elige un producto del catálogo (selector con buscador) o escribe uno libre; ajusta el **precio por unidad**, la **unidad** (Unidad, Bandeja o Bolsa, tocándola) y la **cantidad** con los botones `−` / `+` o escribiéndola.
- Muestra el **subtotal en vivo**, la lista **CUENTA** con cada línea (cantidad × precio = subtotal, con botón para quitarla) y el **total** grande de la cuenta.
- **Pasar al pedido** suma las líneas al pedido actual (los productos del catálogo se acumulan con los que ya tenías; las líneas con precio propio se guardan como líneas libres) y te lleva al catálogo para cobrar. **Limpiar** vacía la calculadora sin tocar el pedido.

### Pedidos (historial)
- Estadísticas de **por cobrar** y **vendido hoy**.
- Buscador por cliente o nota y filtros: Todos, Pendientes, Pagados, Hoy.
- Detalle de cada pedido: cliente, nota, forma de pago, artículos con cantidades y precios, total.
- Acciones: marcar como pagado, compartir recibo de texto, repetir pedido, editar/reabrir y eliminar.

### Fotos y videos privados
- Cámara propia dentro de la app (`CameraActivity` con Camera2): vista previa, flash, cambio de cámara, cuadrícula, obturador y selector **Foto / Video**.
- **Fotos y videos:** se guardan **en claro** (sin cifrado ni hash) directamente en el almacenamiento interno privado de la app (`filesDir/private_photos`), una carpeta a la que no llega la galería. Las fotos se reducen a 2048 px; si el guardado falla, la app dice el motivo y deja reintentar sin cerrar la cámara. Los archivos viejos que venían cifrados de versiones anteriores (`PIF1`/`PIF2`) se siguen pudiendo abrir normalmente.
- **Videos:** grabación con sonido (hasta 5 minutos, toca para detener; pide permiso de micrófono y si lo niegas graba sin sonido), miniatura y reproducción dentro del visor privado con controles.
- **Importar de la galería:** el botón **Importar** abre el selector del teléfono (fotos y videos, varios a la vez), los copia a la carpeta privada de la app y después ofrece **«¿Borrar los originales?»** para borrarlos de la galería del teléfono y que solo queden como material de trabajo. En Android 11+ el sistema pide la confirmación de borrado; en Android 9 y 8 se usa el permiso de almacenamiento solo para eso.
- **No** usa la cámara del sistema, **no** guarda en la galería ni en MediaStore, **no** se incluye en respaldos (`allowBackup=false`, `dataExtractionRules`).
- **Entrada con desbloqueo del teléfono:** si el candado de la app está activo, tocar **Fotos** pide primero tu **huella, rostro o PIN/patrón/contraseña del teléfono** (el mismo `BiometricPrompt` del candado, con el PIN de la app como respaldo o Cancelar para volver). Al salir de Fotos se vuelve a pedir la próxima vez.
- Galería privada con miniaturas bajo demanda (las de video muestran duración), visor para fotos y videos, y eliminación definitiva.

### Asistente en español (voz y chat)
- Burbujas de chat, sugerencias rápidas, entrada por teclado, micrófono con `SpeechRecognizer` (`es-ES`) y lectura opcional de respuestas con `TextToSpeech`.
- **Cerebro local** (`LocalBrain`), sin internet y sin límites:
  - Pedidos: «3 manzanas verdes y 2 fresas», «quita 1 fresa», «media docena de mangos», «vaciar pedido».
  - Cliente y cobro: «nuevo pedido para Ana», «cambiar cliente a Ana», «guardar pedido», «cobrar el pedido», «marcar pagado el pedido de Ana».
  - Consultas: «cuánto va el pedido», «cuánto vendí hoy», «cuánto me deben», «quién me debe», «qué llevaba Ana», «cuánto cuesta la bandeja de fresa».
  - Navegación y ayuda: «abrir fotos», «abrir catálogo», «abre la calculadora», «cómo cambio un precio», «cómo activo el candado», «cómo tomo una foto».
- **IA en línea gratuita (sin cuenta) para preguntas generales** que el cerebro local no entiende:
  - Cadena: proveedor propio (opcional) → LLM7 (`gemma4:31b`, sin clave) → Pollinations (sin clave).
  - **Honestidad:** esos servicios gratuitos y sin cuenta pueden **saturarse, limitar peticiones o cambiar sin aviso** (respuestas 402/429). Si fallan, la app te lo dice con claridad y **todo lo local sigue funcionando igual**. No hay garantía de disponibilidad ni de privacidad sobre el texto enviado a esos servicios; por eso solo se envía la pregunta cuando el cerebro local no pudo resolverla y puedes desactivar la IA en línea en Ajustes → IA y voz.
  - Puedes configurar tu propio proveedor compatible con OpenAI (URL base, modelo y clave) en Ajustes → IA y voz; si lo configuras se intenta primero.
- El reconocimiento de voz depende del servicio de voz del teléfono (en algunos equipos requiere internet). Puedes escribir siempre. El manifiesto declara `<queries>` para `RecognitionService` y `TTS_SERVICE`, necesario en Android 11+ para que la app vea esos servicios del sistema.
- **Novedades 1.0.1:** visibilidad de los servicios de voz y TTS en Android 11 o superior (`<queries>` en el manifiesto) y cancelación limpia del micrófono al cambiar de pantalla o abrir un diálogo (evita que llegue texto dictado a destiempo).

### Ajustes
- Nombre de la app, símbolo de moneda, vibración.
- **Catálogo**: editar nombre, precio, unidad, categoría e icono de cada producto; agregar, borrar (suave: los pedidos guardados conservan nombre y precio), reordenar con flechas; administrar categorías (crear, renombrar, reordenar y borrar solo si están vacías); restablecer el catálogo de ejemplo sin tocar los pedidos guardados.
- **Candado y privacidad**: el desbloqueo principal es el **bloqueo del propio teléfono** (huella, rostro o PIN/patrón/contraseña del sistema con `BiometricPrompt`), con un **PIN de la app** como respaldo y un código de recuperación; bloqueo al salir y quitar candado.
- **IA y voz**: activar/desactivar IA en línea, lectura por voz y proveedor propio.
- Borrar chat.

### Candado y privacidad
- Al activar el candado creas un **PIN de respaldo** de 4 a 8 números (hash PBKDF2 con sal) y recibes un código de recuperación de un solo uso (al usarlo se genera otro).
- **Desbloqueo principal con el teléfono:** la capa de bloqueo usa la huella, el rostro o el PIN/patrón/contraseña que ya tienes configurado en el teléfono, igual que las apps de Google:
  - Android 11+: `BiometricPrompt` del sistema con autenticadores `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` (sin botón negativo).
  - Android 10: `BiometricPrompt` con `setDeviceCredentialAllowed(true)`.
  - Android 9: huella/rostro con `BiometricPrompt` y opción «Usar PIN del teléfono» para el PIN/patrón del sistema.
  - La pantalla de bloqueo muestra «Desbloquear» y un enlace discreto «Usar el PIN de la app» por si prefieres el respaldo. Si el teléfono no tiene ningún bloqueo configurado, se usa el PIN de la app.
- Si el candado está activo, la app se bloquea al salir (configurable) y al volver desde la cámara privada si la app quedó en segundo plano.
- Si el candado está activo, entrar a **Fotos** también pide el desbloqueo del teléfono (huella, rostro o PIN/patrón/contraseña; PIN de la app como respaldo, o Cancelar para volver).
- `FLAG_SECURE` en todas las actividades: sin capturas de pantalla ni vista previa en recientes (la pantalla se pone negra al intentar capturarla).
- Sin cuentas, sin nube, sin anuncios, sin analíticas. Los datos (SQLite, fotos, videos y chat) viven solo en el teléfono y están excluidos de respaldos.

### Novedades 1.0.3
- **Letras y botones más grandes en toda la app** (escala general de texto ×1.24 y botones más altos y anchos) para leerlos mejor en la calle y con sol. El catálogo de Ajustes se reorganizó para que los botones grandes no aplasten los nombres.
- **Calculadora nueva** para contar bandejas y bolsas por precio, con productos del catálogo o líneas libres, subtotal en vivo, total de la cuenta y **Pasar al pedido**.
- **Fotos sin cifrado:** las fotos y videos nuevos se guardan tal cual en la carpeta privada de la app (sin AES ni hash), manteniendo compatibilidad de lectura con archivos viejos cifrados.
- **Fotos bajo llave:** con el candado activo, entrar a Fotos pide la huella, el rostro o el PIN/patrón/contraseña del teléfono (mismo desbloqueo del candado, con PIN de la app o Cancelar).
- El asistente local entiende «abre la calculadora» y actualiza sus textos de ayuda.

### Novedades 1.0.2
- Cámara arreglada: el guardado de fotos ya no se queda colgado ni falla en silencio; si algo sale mal verás el motivo y podrás reintentar. Se corrigió la orientación de la cámara frontal.
- Grabación de video dentro de la cámara privada y reproducción en el visor.
- Importación de fotos y videos existentes del teléfono a la carpeta privada de la app, con opción de borrar los originales de la galería.
- Candado rediseñado con el bloqueo del propio teléfono como forma principal y el PIN de la app como respaldo.
- Pantalla de Fotos y videos sin botones repetidos (una sola fila «Abrir cámara» / «Importar»), miniaturas cuadradas alineadas y contador «FOTOS Y VIDEOS».
- La barra del pedido y la hoja muestran «Pedido de Matilda» cuando el pedido tiene cliente; la versión en Ajustes se lee del paquete instalado.
- Novedades 1.0.1: visibilidad de los servicios de voz y TTS en Android 11 o superior (`<queries>` en el manifiesto) y cancelación limpia del micrófono al cambiar de pantalla o abrir un diálogo.

---

## Diseño

- Tipografía **Archivo Black** (incluida en `res/font`, licencia OFL en `licenses/`), con una escala general de texto ×1.24 y botones grandes (44–54 dp o más) para que todo se lea bien.
- Paleta verde oscuro + blanco fosforescente, letras negras sobre tarjetas de vidrio.
- Botones y tarjetas de **vidrio líquido** (`GlassView`) con brillo especular, ondas de agua al tocar y rebote tipo resorte; fondo animado (`LiquidBackgroundView`); iconos vectoriales dibujados con `Canvas` (`GlyphView`), sin imágenes pesadas.
- Navegación inferior de vidrio con cinco pestañas: Pedido, Pedidos, Fotos, Asistente y Ajustes.

---

## Compilar

### GitHub Actions (recomendado)
El flujo [`.github/workflows/android.yml`](.github/workflows/android.yml) compila y firma el APK release con JDK 17, Android SDK 35 y Gradle 8.11.1 en cada push o pull request, sube el APK como artefacto y, al empujar una etiqueta `v*`, crea un **GitHub Release** con el APK adjunto.

```bash
git tag v1.0.3
git push origin v1.0.3
```

### Gradle local
Requisitos: JDK 17 y Android SDK con plataforma 35 y build-tools 35.0.0 (`ANDROID_HOME` configurado).

```bash
./gradlew assembleRelease
# APK firmado: app/build/outputs/apk/release/app-release.apk
```

### Termux / sin Gradle
`tools/build-termux.sh` compila con `aapt2`, `javac`, `d8`, `zip` y `apksigner`, sin descargar Gradle:

```bash
bash tools/build-termux.sh
# APK firmado: dist/puesto-inteligente-v1.0.3.apk
```

Necesita `android.jar` de la API 35 (`ANDROID_JAR=/ruta/android.jar` si no está en una ruta común) y las herramientas `aapt2`, `d8`, `apksigner` en el `PATH` o en `BUILD_TOOLS`.

> Nota: el `AndroidManifest.xml` del repositorio no lleva el atributo `package` porque AGP 8 lo prohíbe (el paquete va en `namespace` de `app/build.gradle.kts`). El script de Termux inyecta `package="com.puestointeligente.app"` en una copia temporal para `aapt2`.

---

## Firma comunitaria

El repositorio incluye a propósito la llave de firma pública `app/puesto-release.jks`:

| Dato | Valor |
|---|---|
| Archivo | `app/puesto-release.jks` |
| Alias | `puesto` |
| Contraseña del almacén | `puesto-inteligente` |
| Contraseña de la llave | `puesto-inteligente` |
| Titular | `CN=Puesto Inteligente, OU=Comunidad, O=Puesto Inteligente, L=San Salvador, C=SV` |
| SHA-256 del certificado | `DB:C5:74:63:CC:65:2D:1F:69:6E:CB:59:62:A9:19:6F:75:AC:91:1C:7A:EB:01:16:96:4C:5C:50:03:43:45:CA` |

Así cualquiera puede compilar y firmar la app con la misma identidad y las actualizaciones se instalan sobre la versión anterior. **No** uses esta llave para una app publicada en tiendas ni para datos que quieras proteger de terceros: al ser pública, cualquiera podría firmar un APK con el mismo paquete. Para un uso propio más estricto, crea tu propia llave y cambia `app/build.gradle.kts` y `tools/build-termux.sh`.

---

## Estructura del proyecto

```
app/
  build.gradle.kts
  puesto-release.jks          llave comunitaria pública
  src/main/
    AndroidManifest.xml
    java/com/puestointeligente/app/
      MainActivity.java      navegación, hojas de pedido y cobro, candado del teléfono, importar/borrar medios, cámara
      CameraActivity.java    cámara privada Camera2: fotos y videos
      HomeScreen.java        catálogo táctil y pedido actual («Pedido de Matilda»)
      CalculatorScreen.java  calculadora de bandejas/bolsas por precio y pasar al pedido
      OrdersScreen.java      historial, búsqueda, filtros y estadísticas
      PhotosScreen.java      galería privada de fotos y videos, importar y borrar originales
      AssistantScreen.java   chat, voz (SpeechRecognizer), TTS e IA en línea
      SettingsScreen.java    ajustes, candado, IA y privacidad
      CatalogScreen.java     administración de productos y categorías
      LocalBrain.java        cerebro local en español (intenciones, productos, ventas)
      AiClient.java          respaldo opcional de IA en línea
      Store.java             SQLite: catálogo, pedidos, fotos y videos (esquema v2), chat
      Prefs.java             preferencias locales
      PhotoStore.java        fotos y videos en carpeta privada (en claro; lee archivos viejos PIF1/PIF2)
      LockUtil.java          PBKDF2, PIN y código de recuperación
      LockOverlay.java       pantalla de desbloqueo (bloqueo del teléfono + PIN de respaldo)
      Ui.java, GlassView.java, LiquidBackgroundView.java, GlyphView.java, ...
    res/                     estilos, iconos adaptativos, fuente Archivo Black
.github/workflows/android.yml
tools/build-termux.sh
licenses/ArchivoBlack-OFL.txt
```

## Licencia

Código bajo licencia MIT (ver `LICENSE`). La fuente Archivo Black se distribuye bajo SIL Open Font License 1.1 (ver `licenses/ArchivoBlack-OFL.txt`).
