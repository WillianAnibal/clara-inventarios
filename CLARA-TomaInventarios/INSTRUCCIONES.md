# CLARA Toma de inventarios — Instrucciones

Aplicación Android nativa para tomar inventarios físicos de medicamentos con la handheld **Zebra TC22**.
Funciona **sin Internet**: la base de datos (SQLite), la base de códigos de barra y el OCR se ejecutan en el equipo.
Internet sólo se usa para enviar el archivo por Gmail/WhatsApp y al presionar ACTUALIZAR en "Códigos de barra".

## Novedades de la versión 1.1

- **QR:** la lectura ahora se guía por la fecha de vencimiento, así que funciona aunque falten o sobren datos
  después de la fecha. "C-8", "C-10"… siempre se toman como bodega. Si el QR no empieza con un código de
  6 dígitos, se llena desde la descripción y el código queda vacío. Se aceptan ";" "parecidos" y saltos de línea.
- **Listas:** al tocar el campo se despliega la lista completa de inmediato y se abre el teclado para filtrar.
- **Vencimiento:** al tocar el campo se abre un selector con tres rodillos (día, mes, año). Día 1 y año actual
  preseleccionados; años desde 2 antes del actual. El ícono de cámara sigue disponible para leer la fecha.
- **Visual:** los botones ajustan su letra para caber en una línea; lote y vencimiento ocupan todo el ancho;
  la app limita la "letra grande" del sistema para que nada se corte.
- **Cámara (OCR):** sólo se lee el texto que queda dentro del recuadro verde. Reconoce fechas como
  "ENE 27" o "JUN 28" (se toma el día 1).
- **MANUAL:** va directo al formulario para llenar a mano.
- **Nuevo modo BARRA** (reemplaza al botón Cámara): se escanea el código de barras del producto y se llenan
  código, descripción y presentación desde la base de códigos guardada en el teléfono.

---

## 1. Importante: cómo obtener el APK

El entorno donde se desarrolló este proyecto no tiene acceso a los servidores de Google que se necesitan para compilar
aplicaciones Android, por lo que **se entrega el proyecto completo listo para compilar**. Hay dos formas de generar el APK
(sólo se necesita Internet una vez, para compilar; la app instalada no lo necesita):

### Opción A — Android Studio (recomendada)

1. Instale **Android Studio** (gratuito): https://developer.android.com/studio
2. Descomprima `CLARA-TomaInventarios.zip`.
3. En Android Studio: **File → Open** y elija la carpeta `CLARA-TomaInventarios`.
4. Espere a que termine "Gradle Sync" (la primera vez descarga las librerías; tarda unos minutos).
5. Menú **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
6. Al terminar, clic en **locate**. El archivo queda en:
   `app/build/outputs/apk/debug/CLARA-TomaInventarios-1.1.0-debug.apk`

   Para la versión optimizada: en la terminal de Android Studio ejecute
   `gradlew assembleRelease` → `app/build/outputs/apk/release/CLARA-TomaInventarios-1.1.0-release.apk`
   (ya viene firmada para poder instalarse directamente).

### Opción B — GitHub (sin instalar nada)

1. Cree un repositorio en GitHub y suba el contenido de la carpeta `CLARA-TomaInventarios`.
2. Pestaña **Actions → Compilar APK → Run workflow**.
3. Al terminar (≈5 min) descargue el APK en **Artifacts**.

---

## 2. Instalar en la Zebra TC22

1. Copie el APK a la TC22 (cable USB, o envíelo por correo/WhatsApp y descárguelo).
2. Abra el APK desde **Archivos**. Si Android lo pide, permita **"Instalar apps desconocidas"** para esa aplicación.
3. Toque **Instalar** y luego **Abrir**.
4. La primera vez que use la cámara, acepte el permiso.

No requiere registrarse en ninguna plataforma. Los modelos de lectura de QR y de texto (OCR) ya vienen dentro del APK.

### Escáner de la TC22 (DataWedge)

Al abrir la app se crea automáticamente el perfil **CLARA_Inventario** en DataWedge:
lectura de QR habilitada, envío del dato a la app por *Intent* y salida por teclado desactivada.
Sólo hay que presionar el **gatillo amarillo** (o el botón **ESCANEAR** en pantalla).
Si alguna vez no lee: menú de inicio → **Configurar escáner Zebra**.

---

## 3. Uso diario

### Inicio
- **Nueva toma de inventario** → encabezado.
- **Continuar toma en curso** → aparece si hay una toma abierta (aunque se haya cerrado la app o reiniciado el equipo).
- **Inventarios grabados** → ver, reenviar, volver a guardar o reabrir tomas anteriores.
- **Listas** → Presentaciones, Bodegas, Usuarios (agregar, modificar, eliminar; búsqueda mientras escribe).
- **Códigos de barra** → actualizar la base desde Google Drive, cambiar el enlace, cargar un Excel, probar un código.
- **Respaldos** → crear / restaurar copias de seguridad.

### Encabezado
| Campo | Cómo se llena |
|---|---|
| Bodega | Lista editable; al escribir se filtran las coincidencias |
| Usuario responsable | Lista editable; al escribir se filtran las coincidencias |
| Laboratorio | A mano (alfanumérico) |
| Fecha y hora | Automática: inicio al presionar INICIAR, fin al FINALIZAR |

### Registro de productos con BARRA (código de barras)
1. Toque **BARRA** (o simplemente escanee: la app distingue sola un QR de un código de barras).
2. Se llenan **código, descripción y presentación** desde la base guardada en el teléfono.
   Si el código corresponde a varias presentaciones, se elige de una lista.
3. Escriba el **lote** → "Siguiente" abre el **selector de fecha** → elija el vencimiento → escriba la **cantidad** → **GUARDAR**.
4. Si el código no está en la base, la app avisa y permite llenar todo a mano.

### Base de códigos de barra (Google Drive)
- Inicio → **CÓDIGOS DE BARRA** → **ACTUALIZAR DESDE GOOGLE DRIVE** (con Internet). Descarga el Excel completo y lo
  guarda en el teléfono; después funciona sin conexión. Si la descarga falla, la base anterior se conserva.
- El Excel debe tener las columnas `art_codigo, art_descripcion, pre_codigo, pre_descripcion, codigobarras,
  codigobarrasalt` (la fila de títulos puede estar más abajo, como en el archivo actual). Se busca por
  `codigobarras` y por `codigobarrasalt`, ignorando ceros a la izquierda.
- El archivo en Drive debe estar compartido como **"Cualquier persona con el vínculo – Lector"**.
- **Para actualizar los códigos sin cambiar el enlace:** en Google Drive, clic derecho sobre el archivo →
  *Administrar versiones* (o *Información del archivo → Administrar versiones*) → **Subir nueva versión**.
  Si en lugar de eso se sube un archivo nuevo, el enlace cambia y habrá que ponerlo en la app.
- **Cambiar enlace:** permite pegar el enlace de otro archivo si se mueve de Google Drive.
- **Cargar desde archivo Excel:** alternativa sin Internet, eligiendo un .xlsx copiado al teléfono.
- **Probar un código:** escanee un código para verificar que la base lo encuentra.

### Registro de productos con QR (flujo)
1. **Escanear el QR** con el gatillo.
2. Se llenan solos: **código, descripción, lote, vencimiento y laboratorio** (primeros 3 dígitos del código).
3. Elegir la **presentación** (escriba "TIRA 1" y aparecen TIRA DE 10, TIRA DE 12, TIRA DE 15…). Si el producto ya se registró antes, la app propone la última presentación usada.
4. Escribir la **cantidad física** y presionar **GUARDAR** (o "Listo" en el teclado).
5. Barra **verde + sonido + vibración** = guardado. Queda lista para el siguiente producto.

Estructura del QR (separado por `;`):
`Código ; Descripción ; Orden de compra ; Lote ; Vencimiento dd/mm/aaaa ; TRUE/FALSE (acepta devolución) ; Sede (C=Central, A=Aguilar) ; Inicial de quien elaboró ; Bodega del QR`

Ejemplo: `613020;RENALOF 325MG FCO X 90 CAP.;195690;A-30;30/12/2026;TRUE;C;L;C-8`

### Producto repetido (mismo código + lote + vencimiento)
1. La app avisa (barra amarilla) y pregunta **"¿Necesita agregarlo?"**
   - **No** → se descarta la lectura nueva (el registro anterior no se toca).
   (Si el QR no trae código, se compara por descripción + lote + vencimiento.)
   - **Sí** → pregunta **"¿Desea modificar la cantidad antes ingresada?"**, muestra la cantidad anterior y pide la cantidad a **sumar**.

### Corregir o eliminar
Botón **REGISTROS (n)** → toque un registro → corrija presentación, lote, vencimiento o cantidad, o **Eliminar**.

### Etiqueta dañada
- **BARRA**: escanee el código de barras del producto en lugar del QR.
- Ícono de cámara en **Lote** o **Vence**: lee el texto impreso dentro del recuadro verde (OCR sin Internet).
- **MANUAL**: llenar los campos a mano.

### Finalizar
**FINALIZAR TOMA** → confirma → se registra la fecha/hora de cierre y se generan **Excel (.xlsx) y CSV**.
Luego pregunta **"¿Desea enviar el archivo de Excel?"**
- **Sí** → opciones en este orden: **1. Gmail**, **2. WhatsApp**, **3. Otras aplicaciones**.
- **No** → regresa a la pantalla de inicio de toma de inventarios.

---

## 4. Archivos y almacenamiento

- Nombre del archivo: **usuario_laboratorio_fecha de cierre**, p. ej. `ACXEL MORALES_LAB01_18-12-2026.xlsx`
  (si ese mismo día se cierra otra toma con el mismo usuario y laboratorio se agrega `_2`, `_3`…).
- Se guardan sin Internet en la memoria del teléfono: **Descargas/CLARA_Inventarios/**
- Base de datos SQLite local. **Nunca se borran datos automáticamente.**
- Columnas del Excel/CSV: CODIGO, DESCRIPCION, PRESENTACION, LOTE, FECHA VENCIMIENTO, CANTIDAD FISICA, LABORATORIO,
  ORDEN DE COMPRA, ACEPTA DEVOLUCION, SEDE, INICIAL QR, BODEGA QR, FECHA REGISTRO.
  El Excel incluye arriba el encabezado (bodega, usuario, laboratorio, inicio, fin, líneas y total) y filtros.
  El CSV (UTF‑8, separado por comas) repite los datos del encabezado en cada fila para facilitar importaciones.

### Respaldos
- Automático: uno al día al abrir la app y otro al finalizar cada toma.
- Manual: **Respaldos → Crear respaldo ahora**.
- Copias visibles en **Descargas/CLARA_Inventarios/Respaldos** (se pueden pasar a una PC).
- Restaurar: tocar un respaldo de la lista, o menú ⋮ → **Restaurar desde archivo**. Antes de restaurar se respaldan los datos actuales.
- Nota: si desinstala la app, la base interna se borra; los Excel, CSV y respaldos de **Descargas** se conservan.

---

## 5. Datos técnicos

- Lenguaje: Java · Android 10 o superior (minSdk 29, targetSdk 34) · paquete `com.clara.inventario`
- Escáner: API de Zebra DataWedge (Intent broadcast `com.clara.inventario.ESCANEO`)
- Cámara: CameraX · QR y OCR: Google ML Kit con modelos **empaquetados** (sin descarga)
- Excel: generador .xlsx propio (sin librerías externas) · base de datos: SQLite
- La toma de inventario no necesita Internet. Sólo la actualización de la base de códigos de barra la usa.
- Desde la versión 1.1 el APK se firma siempre con la misma llave (`app/clara-firma.jks`), por lo que cada
  versión nueva se instala encima de la anterior **sin perder datos**. No borre ni cambie ese archivo.
  (La versión 1.0 se firmó con una llave temporal: para pasar de 1.0 a 1.1 hay que desinstalar una sola vez;
  haga antes un respaldo y restáurelo después — ver "Respaldos".)

Estructura:
```
app/src/main/java/com/clara/inventario/
  MainActivity            inicio
  EncabezadoActivity      bodega / usuario / laboratorio
  InventarioActivity      escaneo, formulario, duplicados, finalizar
  RegistrosActivity       ver, corregir, eliminar registros
  HistorialActivity       inventarios grabados, reenviar
  CatalogoActivity        listas editables
  RespaldosActivity       respaldos
  BarrasActivity          base de códigos de barra (Drive, archivo, prueba)
  CamaraActivity          OCR con cámara (lote / vencimiento)
  db/        SQLite (DbHelper, Repo)
  export/    Excel, CSV, guardado en Descargas, envío Gmail/WhatsApp
  scanner/   DataWedge (Zebra)
  barras/    lector de Excel, base de códigos de barra, descarga de Google Drive
  ui/        lista desplegable, selector de fecha, pantalla base
  util/      lectura del QR, fechas, respaldos
```
