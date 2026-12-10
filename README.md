# Actividad 6 — Interfaz Gráfica y Archivos de Texto (CRUD de Contactos)

**Asignatura:** Programación Orientada a Objetos (2026-2S)  
**Docente:** Walter Hugo Arboleda Mazo  
**Valoración:** 20% (5.00 puntos: Create 1.25 | Read 1.25 | Update 1.25 | Delete 1.25)  
**Repositorio en GitHub:** `https://github.com/DOVRC/Actividad-6-POO-2026-2`

---

## Descripción general

Aplicación de escritorio en Java 21 (Swing) para la gestión de contactos persistidos en un archivo de texto plano (`friendsContact.txt`) con el formato `Nombre!Telefono`. El proyecto corrige los defectos del código guía de GeeksforGeeks (*File Handling in Java with CRUD operations*), incorporando arquitectura orientada a objetos, normalización Unicode NFC independiente de `Locale`, validación estricta de entradas, codificación `UTF-8`, protección multiplataforma ante archivos corruptos o de solo lectura y escritura segura mediante archivo temporal.

---

## Operaciones CRUD

| Operación | Peso | Descripción |
| :--- | :---: | :--- |
| **Create** | 1.25 | Valida campos, crea `friendsContact.txt` si no existe, evita duplicados por nombre (clave Unicode independiente de `Locale`) o teléfono, persiste en `UTF-8` y refresca la tabla. |
| **Read** | 1.25 | Lee los registros desde `friendsContact.txt`, valida integridad (formato y ausencia de duplicados internos), los muestra en `JTable` dentro de `JScrollPane`, maneja archivo inexistente o vacío y sincroniza la selección de filas. |
| **Update** | 1.25 | Identifica un contacto existente (por selección activa en tabla o por nombre escrito), actualiza sus datos sin falso conflicto consigo mismo, rechaza colisiones con otros registros y persiste mediante archivo temporal + reemplazo seguro. |
| **Delete** | 1.25 | Solicita confirmación mediante `JOptionPane.showConfirmDialog` (si se cancela, el archivo permanece intacto), elimina únicamente el registro indicado (incluyendo el último contacto) y actualiza archivo y tabla. |

---

## Seguridad de escritura, solo lectura y concurrencia

- **Normalización Unicode NFC independiente de `Locale`:** `Contacto.normalizarNombreClave` aplica NFC + `toUpperCase(Locale.ROOT)` + `toLowerCase(Locale.ROOT)` y se emplea de forma única en `equals()`, `hashCode()` y todas las búsquedas/verificaciones de `ArchivoContactos`.
- **Validación multiplataforma de solo lectura:** antes de reemplazar un archivo destino existente, `ArchivoContactos` verifica si es un directorio, el atributo DOS `isReadOnly()` en Windows y los permisos POSIX / `Files.isWritable` en Unix; si está protegido, lanza `IOException` sin alterar el archivo original.
- **Alcance de concurrencia:** la sincronización interna (`synchronized`) protege hilos concurrentes **dentro de la misma instancia/JVM**, no accesos concurrentes entre procesos externos del SO.
- **Fallback de `Files.move()`:** se intenta `ATOMIC_MOVE` desde un temporal en el mismo directorio; si no está soportado (`AtomicMoveNotSupportedException`), se aplica `Files.move(..., REPLACE_EXISTING)` (cuya limitación es no garantizar atomicidad estricta ante cortes abruptos de energía durante el reemplazo).

---

## Estructura del proyecto

```text
ACTIVIDAD 6/
├── .gitignore
├── README.md
├── crud_contactos/
│   ├── README.md     # Guía técnica, compilación, persistencia y pruebas
│   ├── src/contactos/
│   │   ├── Contacto.java
│   │   ├── ContactoException.java
│   │   ├── ArchivoCorruptoException.java
│   │   ├── ArchivoContactos.java
│   │   ├── VentanaPrincipal.java
│   │   └── Principal.java
│   ├── tests/
│   │   └── PruebaArchivoContactos.java
│   ├── uml/
│   │   ├── diagrama_clases.{puml,png,svg,pdf}
│   │   └── casos_uso.{puml,png,svg,pdf}
│   ├── out/          # Clases compiladas (ignorado en Git)
│   ├── evidencias/   # Capturas reales de Create, Read, Update y Delete
│   └── resources/    # Recursos gráficos y archivos de soporte
└── entrega/
    ├── Actividad_6_POO_Daniel_Ossa_Velasquez.tex
    ├── Actividad_6_POO_Daniel_Ossa_Velasquez.pdf
    └── assets/       # UML vectoriales (.pdf) y capturas reales (.png)
```

---

## Compilación y ejecución rápida (JDK 21)

```powershell
cd "ACTIVIDAD 6\crud_contactos"
$sources = (Get-ChildItem "src\contactos\*.java").FullName + (Resolve-Path "tests\PruebaArchivoContactos.java").Path
javac -encoding UTF-8 -d out $sources
java -cp out contactos.Principal
java -cp out PruebaArchivoContactos
```

---

## Verificación integral

- **Pruebas automatizadas:** 23/23 PASS (`TC-01` a `TC-23`: modelo, persistencia, multiproceso y eventos Swing en EDT).
- **Diagramas UML:** `diagrama_clases.{puml,png,svg,pdf}` y `casos_uso.{puml,png,svg,pdf}` en alta resolución y formato vectorial.
- **Informe PDF final:** `entrega/Actividad_6_POO_Daniel_Ossa_Velasquez.pdf` compilado limpiamente con XeLaTeX.

---

## Referencia guía

- GeeksforGeeks. *File Handling in Java with CRUD operations*: <https://www.geeksforgeeks.org/file-handling-in-java-with-crud-operations/>
