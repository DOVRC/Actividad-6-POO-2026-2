# CRUD de Contactos (`crud_contactos`)

Aplicación Java 21 + Swing que implementa las operaciones **Create, Read, Update y Delete** sobre un archivo de texto plano (`friendsContact.txt`) con formato `Nombre!Telefono` y codificación `UTF-8`.

## Clases implementadas (`paquete contactos`)

- `src/contactos/Contacto.java`: modelo de dominio inmutable con validaciones (`nombre` no vacío sin `!` ni saltos de línea; `telefono` como `String` numérico `^\d+$` conservando ceros iniciales), normalización canónica Unicode NFC independiente de `Locale` (`normalizarNombreClave` con NFC + `toUpperCase(Locale.ROOT)` + `toLowerCase(Locale.ROOT)` usada en `equals` y `hashCode`), y serialización/deserialización `Nombre!Telefono`.
- `src/contactos/ContactoException.java`: excepción de dominio para errores de validación, duplicados y registros inexistentes.
- `src/contactos/ArchivoCorruptoException.java`: excepción controlada lanzada ante líneas malformadas o registros duplicados internos en `friendsContact.txt` para impedir la sobrescritura silenciosa de datos.
- `src/contactos/ArchivoContactos.java`: capa de persistencia con `BufferedReader`, `BufferedWriter` y `java.nio.file.Files` (`StandardCharsets.UTF_8`), comparación y unicidad basada exclusivamente en `Contacto.normalizarNombreClave`, detección de duplicados internos al leer, verificación multiplataforma de permisos de escritura DOS/POSIX antes de modificar el archivo, sincronización por instancia y escritura segura mediante archivo temporal + `Files.move`.
- `src/contactos/VentanaPrincipal.java`: interfaz gráfica Swing (`JFrame`) con campos `Nombre` y `Teléfono`, botones `Create`, `Read`, `Update`, `Delete` y `Limpiar`, tabla `JTable` en `JScrollPane` con selección sincronizada, confirmación en `Delete` y barra de estado.
- `src/contactos/Principal.java`: punto de entrada que inicializa la GUI mediante `SwingUtilities.invokeLater`.
- `tests/PruebaArchivoContactos.java`: suite de 23 pruebas automatizadas (modelo, normalización Unicode independiente de `Locale`, persistencia, permisos de solo lectura y fallos de escritura reproducibles, multiproceso con `ProcessBuilder` y eventos Swing en EDT).

## Notas técnicas de persistencia, concurrencia y solo lectura

- **Alcance de concurrencia (`synchronized`):** el bloqueo interno `synchronized (bloqueo)` de `ArchivoContactos` protege la concurrencia entre hilos **dentro de la misma instancia/JVM**, pero **no** coordina accesos simultáneos de procesos externos del sistema operativo sobre el mismo archivo.
- **Validación multiplataforma de solo lectura (Windows y Unix):** antes de escribir o reemplazar un archivo destino existente, `verificarDestinoEscribible` inspecciona si el destino es un directorio, el atributo DOS `isReadOnly()` en Windows y los permisos POSIX / `Files.isWritable` en sistemas tipo Unix; si está protegido como solo lectura, lanza `IOException` sin alterar ni reemplazar el archivo original.
- **Escritura temporal y limitación del fallback de `Files.move()`:** se escribe en un archivo temporal dentro del mismo directorio (`Files.createTempFile`) y se intenta `Files.move(temp, destino, REPLACE_EXISTING, ATOMIC_MOVE)`. Si el sistema de archivos lanza `AtomicMoveNotSupportedException`, se recurre a `Files.move(temp, destino, REPLACE_EXISTING)`, el cual no garantiza atomicidad estricta ante un corte abrupto de energía durante el reemplazo. El bloque `finally` elimina cualquier temporal residual en caso de error.

## Diagramas UML (`uml/`)

- `uml/diagrama_clases.puml` (renderizado en `diagrama_clases.png`, `diagrama_clases.svg` y `diagrama_clases.pdf` vectorial)
- `uml/casos_uso.puml` (renderizado en `casos_uso.png`, `casos_uso.svg` y `casos_uso.pdf` vectorial)

## Compilación y ejecución (PowerShell / JDK 21)

Desde la carpeta `ACTIVIDAD 6\crud_contactos`:

```powershell
# Compilar código fuente y pruebas
$sources = (Get-ChildItem "src\contactos\*.java").FullName + (Resolve-Path "tests\PruebaArchivoContactos.java").Path
javac -encoding UTF-8 -d out $sources

# Ejecutar la aplicación gráfica
java -cp out contactos.Principal

# Ejecutar la suite de pruebas automatizadas (23 casos)
java -cp out PruebaArchivoContactos
```

## Resultados de pruebas automatizadas

- **23 PASS / 0 FAIL / 0 SKIPPED** (`TC-01` a `TC-23`), distribuidos en:
  - **Modelo (`Contacto`):** ceros iniciales (`003001234567`), validaciones de formato/caracteres prohibidos y regresión de normalización Unicode NFC independiente de `Locale` (`tr-TR`, `en-US`, `es-CO`, NFC/NFD, `"Ibrahim"`/`"ibrahim"`, `"İsmail"`).
  - **Persistencia (`ArchivoContactos`):** CRUD completo, duplicados (nombre/teléfono), eliminación del último contacto, UTF-8 español, archivo corrupto por formato o por duplicados internos sin sobrescritura, validación multiplataforma de solo lectura (`TC-16`), fallo de escritura reproducible independiente del SO (`TC-20`), ausencia de `.tmp` residuales y concurrencia sincronizada multihilo dentro de la misma JVM.
  - **Multiproceso (`ProcessBuilder`):** persistencia verificada entre dos procesos JVM sucesivos (`TC-18`).
  - **Swing EDT (`VentanaPrincipal`):** eventos reales de botones para Create, rechazo de duplicados en Create/Update, Update preservando registros, cancelación/confirmación de Delete (`TC-19`), sincronización estricta de selección tras búsquedas `Read` sin resultados (`TC-22`) y actualización legítima de nombre y teléfono de contacto seleccionado (`TC-23`).
