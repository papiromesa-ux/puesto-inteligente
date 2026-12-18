# Puesto Inteligente 🍎

Aplicación Android **nativa** (Java + vistas del sistema, sin AndroidX ni dependencias externas) para vendedores de frutas: arma pedidos tocando productos, calcula el total al instante, guarda clientes e historial, toma fotos privadas cifradas y te ayuda con un asistente en español con voz.

- **Paquete:** `com.puestointeligente.app`
- **Versión:** 1.0.1 (versionCode 2)
- **Android:** 8.0 Oreo o superior (minSdk 26), compilada contra Android 15 (compileSdk/targetSdk 35)
- **APK firmado:** descárgalo desde **[Releases](../../releases/latest)** (archivo `puesto-inteligente-v1.0.1.apk`)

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
- Barra inferior de vidrio con el **total instantáneo**, número de artículos y cliente. Tocar la barra abre la hoja del pedido con pasos `−` / `+` por producto.
- Botón **Cobrar**: elige cliente, nota opcional, forma de pago (Efectivo, Transferencia, Tarjeta), efectivo recibido y **vuelto** calculado; guarda como **pagado** o **pendiente**.
- **Nuevo pedido** (botón `+` en Pedidos o desde el asistente): pide el nombre del cliente, muestra clientes recientes y, si ya hay un pedido en curso, permite seguir con él, cobrarlo, guardarlo como pendiente o descartarlo.

### Pedidos (historial)
- Estadísticas de **por cobrar** y **vendido hoy**.
- Buscador por cliente o nota y filtros: Todos, Pendientes, Pagados, Hoy.
- Detalle de cada pedido: cliente, nota, forma de pago, artículos con cantidades y precios, total.
- Acciones: marcar como pagado, compartir recibo de texto, repetir pedido, editar/reabrir y eliminar.

### Fotos privadas
- Cámara propia dentro de la app (`CameraActivity` con Camera2): vista previa, flash, cambio de cámara, cuadrícula y obturador.
- Cada foto se reduce a 2048 px, se **cifra con AES-256-GCM** usando una llave creada en **AndroidKeyStore** y se guarda solo en el almacenamiento interno privado de la app (`filesDir/private_photos`).
- **No** usa la cámara del sistema, **no** guarda en la galería ni en MediaStore, **no** se incluye en respaldos (`allowBackup=false`, `dataExtractionRules`).
- Galería privada con miniaturas descifradas bajo demanda, visor a pantalla completa y eliminación definitiva.

### Asistente en español (voz y chat)
- Burbujas de chat, sugerencias rápidas, entrada por teclado, micrófono con `SpeechRecognizer` (`es-ES`) y lectura opcional de respuestas con `TextToSpeech`.
- **Cerebro local** (`LocalBrain`), sin internet y sin límites:
  - Pedidos: «3 manzanas verdes y 2 fresas», «quita 1 fresa», «media docena de mangos», «vaciar pedido».
  - Cliente y cobro: «nuevo pedido para Ana», «cambiar cliente a Ana», «guardar pedido», «cobrar el pedido», «marcar pagado el pedido de Ana».
  - Consultas: «cuánto va el pedido», «cuánto vendí hoy», «cuánto me deben», «quién me debe», «qué llevaba Ana», «cuánto cuesta la bandeja de fresa».
  - Navegación y ayuda: «abrir fotos», «abrir catálogo», «cómo cambio un precio», «cómo activo el candado», «cómo tomo una foto».
- **IA en línea gratuita (sin cuenta) para preguntas generales** que el cerebro local no entiende:
  - Cadena: proveedor propio (opcional) → LLM7 (`gemma4:31b`, sin clave) → Pollinations (sin clave).
  - **Honestidad:** esos servicios gratuitos y sin cuenta pueden **saturarse, limitar peticiones o cambiar sin aviso** (respuestas 402/429). Si fallan, la app te lo dice con claridad y **todo lo local sigue funcionando igual**. No hay garantía de disponibilidad ni de privacidad sobre el texto enviado a esos servicios; por eso solo se envía la pregunta cuando el cerebro local no pudo resolverla y puedes desactivar la IA en línea en Ajustes → IA y voz.
  - Puedes configurar tu propio proveedor compatible con OpenAI (URL base, modelo y clave) en Ajustes → IA y voz; si lo configuras se intenta primero.
- El reconocimiento de voz depende del servicio de voz del teléfono (en algunos equipos requiere internet). Puedes escribir siempre. El manifiesto declara `<queries>` para `RecognitionService` y `TTS_SERVICE`, necesario en Android 11+ para que la app vea esos servicios del sistema.
- **Novedades 1.0.1:** visibilidad de los servicios de voz y TTS en Android 11 o superior (`<queries>` en el manifiesto) y cancelación limpia del micrófono al cambiar de pantalla o abrir un diálogo (evita que llegue texto dictado a destiempo).

### Ajustes
- Nombre de la app, símbolo de moneda, vibración.
- **Catálogo**: editar nombre, precio, unidad, categoría e icono de cada producto; agregar, borrar (suave: los pedidos guardados conservan nombre y precio), reordenar con flechas; administrar categorías (crear, renombrar, reordenar y borrar solo si están vacías); restablecer el catálogo de ejemplo sin tocar los pedidos guardados.
- **Candado y privacidad**: PIN de 4 a 8 números (hash PBKDF2 con sal), código de recuperación, huella/rostro con `BiometricPrompt` (Android 9+), bloqueo al salir y quitar candado.
- **IA y voz**: activar/desactivar IA en línea, lectura por voz y proveedor propio.
- Borrar chat.

### Candado y privacidad
- Al activar el PIN se muestra un código de recuperación de un solo uso (al usarlo se genera otro).
- Si el candado está activo, la app se bloquea al salir (configurable) y al volver desde la cámara privada si la app quedó en segundo plano.
- `FLAG_SECURE` en todas las actividades: sin capturas de pantalla ni vista previa en recientes.
- Sin cuentas, sin nube, sin anuncios, sin analíticas. Los datos (SQLite y fotos cifradas) viven solo en el teléfono y están excluidos de respaldos.

---

## Diseño

- Tipografía **Archivo Black** (incluida en `res/font`, licencia OFL en `licenses/`).
- Paleta verde oscuro + blanco fosforescente, letras negras sobre tarjetas de vidrio.
- Botones y tarjetas de **vidrio líquido** (`GlassView`) con brillo especular, ondas de agua al tocar y rebote tipo resorte; fondo animado (`LiquidBackgroundView`); iconos vectoriales dibujados con `Canvas` (`GlyphView`), sin imágenes pesadas.
- Navegación inferior de vidrio con cinco pestañas: Pedido, Pedidos, Fotos, Asistente y Ajustes.

---

## Compilar

### GitHub Actions (recomendado)
El flujo [`.github/workflows/android.yml`](.github/workflows/android.yml) compila y firma el APK release con JDK 17, Android SDK 35 y Gradle 8.11.1 en cada push o pull request, sube el APK como artefacto y, al empujar una etiqueta `v*`, crea un **GitHub Release** con el APK adjunto.

```bash
git tag v1.0.1
git push origin v1.0.1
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
# APK firmado: dist/puesto-inteligente-v1.0.1.apk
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
      MainActivity.java      navegación, hojas de pedido y cobro, candado, biometría, cámara
      CameraActivity.java    cámara privada Camera2
      HomeScreen.java        catálogo táctil y pedido actual
      OrdersScreen.java      historial, búsqueda, filtros y estadísticas
      PhotosScreen.java      galería privada y visor
      AssistantScreen.java   chat, voz (SpeechRecognizer), TTS e IA en línea
      SettingsScreen.java    ajustes, candado, IA y privacidad
      CatalogScreen.java     administración de productos y categorías
      LocalBrain.java        cerebro local en español (intenciones, productos, ventas)
      AiClient.java          respaldo opcional de IA en línea
      Store.java             SQLite: catálogo, pedidos, fotos, chat
      Prefs.java             preferencias locales
      PhotoStore.java        cifrado AES-GCM con AndroidKeyStore
      LockUtil.java          PBKDF2, PIN y código de recuperación
      LockOverlay.java       pantalla de desbloqueo
      Ui.java, GlassView.java, LiquidBackgroundView.java, GlyphView.java, ...
    res/                     estilos, iconos adaptativos, fuente Archivo Black
.github/workflows/android.yml
tools/build-termux.sh
licenses/ArchivoBlack-OFL.txt
```

## Licencia

Código bajo licencia MIT (ver `LICENSE`). La fuente Archivo Black se distribuye bajo SIL Open Font License 1.1 (ver `licenses/ArchivoBlack-OFL.txt`).
