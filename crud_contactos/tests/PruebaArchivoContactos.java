import contactos.ArchivoContactos;
import contactos.ArchivoCorruptoException;
import contactos.Contacto;
import contactos.ContactoException;
import contactos.VentanaPrincipal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;

/**
 * Suite de pruebas automatizadas de modelo, persistencia, multiproceso y eventos Swing (EDT)
 * para la aplicación CRUD de contactos (Actividad 6).
 */
public class PruebaArchivoContactos {

    private static int aprobadas = 0;
    private static int fallidas = 0;
    private static int omitidas = 0;

    private static final class SkipTestException extends RuntimeException {
        SkipTestException(String motivo) {
            super(motivo);
        }
    }

    @FunctionalInterface
    private interface CasoPrueba {
        void ejecutar(Path directorioTemporal) throws Exception;
    }

    public static void main(String[] args) throws Exception {
        // Modo subproceso para TC-18 (persistencia real entre dos procesos JVM sucesivos)
        if (args.length == 2 && "--worker-write".equals(args[0])) {
            ArchivoContactos repo = new ArchivoContactos(Path.of(args[1]));
            repo.crear(new Contacto("Sofía Peña", "003001112233"));
            repo.crear(new Contacto("Mateo Cruz", "3104445566"));
            repo.actualizar("Mateo Cruz", "3209990000");
            return;
        }
        if (args.length == 2 && "--worker-read".equals(args[0])) {
            ArchivoContactos repo = new ArchivoContactos(Path.of(args[1]));
            List<Contacto> lista = repo.leerTodos();
            assertEquals(2, lista.size(), "Proceso 2 debe leer exactamente 2 contactos");
            assertEquals("003001112233", repo.buscarPorNombre("Sofía Peña").orElseThrow().getTelefono(), "Ceros y UTF-8 en proceso 2");
            assertEquals("3209990000", repo.buscarPorNombre("Mateo Cruz").orElseThrow().getTelefono(), "Actualización persistida en proceso 2");
            return;
        }

        System.out.println("=== Ejecutando pruebas automatizadas CRUD Contactos (Actividad 6) ===");

        // 1. Pruebas de Modelo (Contacto)
        System.out.println("--- [MODELO] ---");
        ejecutar("TC-11 [MODELO] Teléfonos con ceros iniciales (003001234567)", PruebaArchivoContactos::tc11CerosIniciales);
        ejecutar("TC-12 [MODELO] Validaciones (rechazo de '!', saltos de línea, vacíos, letras)", PruebaArchivoContactos::tc12Validaciones);
        ejecutar("TC-21 [MODELO/H02] Normalización independiente de Locale (tr-TR, en-US, es-CO, NFC/NFD)", PruebaArchivoContactos::tc21RegresionLocaleH02);

        // 2. Pruebas de Persistencia (ArchivoContactos)
        System.out.println("--- [PERSISTENCIA] ---");
        ejecutar("TC-01 [PERSISTENCIA] Creación desde archivo inexistente", PruebaArchivoContactos::tc01CreacionDesdeInexistente);
        ejecutar("TC-02 [PERSISTENCIA] Creación de varios contactos", PruebaArchivoContactos::tc02CreacionVarios);
        ejecutar("TC-03 [PERSISTENCIA] Lectura (todos, por nombre, inexistente)", PruebaArchivoContactos::tc03Lectura);
        ejecutar("TC-04 [PERSISTENCIA] Rechazo de duplicado por nombre (case-insensitive)", PruebaArchivoContactos::tc04DuplicadoNombre);
        ejecutar("TC-05 [PERSISTENCIA] Rechazo de duplicado por teléfono", PruebaArchivoContactos::tc05DuplicadoTelefono);
        ejecutar("TC-06 [PERSISTENCIA] Actualización sin falso conflicto y rechazo de conflicto ajeno", PruebaArchivoContactos::tc06Actualizacion);
        ejecutar("TC-07 [PERSISTENCIA] Eliminación de contacto preservando los demás", PruebaArchivoContactos::tc07Eliminacion);
        ejecutar("TC-08 [PERSISTENCIA] Eliminación del último contacto", PruebaArchivoContactos::tc08EliminacionUltimo);
        ejecutar("TC-09 [PERSISTENCIA] Persistencia tras nueva instancia de ArchivoContactos", PruebaArchivoContactos::tc09PersistenciaNuevaInstancia);
        ejecutar("TC-10 [PERSISTENCIA] Caracteres españoles UTF-8 (tildes y ñ)", PruebaArchivoContactos::tc10Utf8Espanol);
        ejecutar("TC-13 [PERSISTENCIA] Archivo corrupto (formato inválido) sin sobrescribir datos", PruebaArchivoContactos::tc13ArchivoCorrupto);
        ejecutar("TC-14 [PERSISTENCIA] Sin archivos temporales residuales tras CRUD", PruebaArchivoContactos::tc14SinTemporalesResiduales);
        ejecutar("TC-15 [PERSISTENCIA] Archivo corrupto con duplicados internos sin sobrescribir", PruebaArchivoContactos::tc15ArchivoCorruptoDuplicadosInternos);
        ejecutar("TC-16 [PERSISTENCIA/H03] Archivo solo lectura portable lanza IOException preservando registros", PruebaArchivoContactos::tc16SoloLectura);
        ejecutar("TC-17 [PERSISTENCIA] Concurrencia interna sincronizada en ArchivoContactos", PruebaArchivoContactos::tc17ConcurrenciaInterna);
        ejecutar("TC-20 [PERSISTENCIA/H03] Fallo de escritura reproducible independiente del SO (destino directorio)", PruebaArchivoContactos::tc20FalloEscrituraReproducibleSO);

        // 3. Pruebas Multiproceso JVM
        System.out.println("--- [MULTIPROCESO] ---");
        ejecutar("TC-18 [MULTIPROCESO] Persistencia entre dos procesos Java sucesivos (ProcessBuilder)", PruebaArchivoContactos::tc18Multiproceso);

        // 4. Pruebas de Eventos Swing en EDT
        System.out.println("--- [SWING-EDT] ---");
        ejecutar("TC-19 [SWING-EDT] Cancelación Delete, Update preservando registros y rechazo duplicados en GUI", PruebaArchivoContactos::tc19EventosSwingEdt);
        ejecutar("TC-22 [SWING-EDT/H04] Búsqueda Read inexistente limpia selección y evita sobrescribir en Update", PruebaArchivoContactos::tc22RegresionH04ReadInexistenteUpdate);
        ejecutar("TC-23 [SWING-EDT/H04] Actualización legítima de nombre y teléfono de contacto seleccionado", PruebaArchivoContactos::tc23ActualizacionLegitimaSeleccionado);

        System.out.println("====================================================================");
        System.out.println("Resumen: " + aprobadas + " PASS, " + fallidas + " FAIL, " + omitidas + " SKIPPED (Total: " + (aprobadas + fallidas + omitidas) + ")");
        if (fallidas > 0) {
            System.exit(1);
        }
    }

    private static void ejecutar(String nombre, CasoPrueba caso) {
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("test_crud_contactos_");
            caso.ejecutar(tempDir);
            aprobadas++;
            System.out.println("[PASS] " + nombre);
        } catch (SkipTestException skip) {
            omitidas++;
            System.out.println("[SKIPPED / NO APLICABLE] " + nombre + " -> " + skip.getMessage());
        } catch (Throwable t) {
            fallidas++;
            System.out.println("[FAIL] " + nombre + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            limpiarDirectorio(tempDir);
        }
    }

    private static void tc01CreacionDesdeInexistente(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        assertTrue(!Files.exists(archivo), "El archivo no debe existir inicialmente");

        ArchivoContactos repo = new ArchivoContactos(archivo);
        assertEquals(0, repo.leerTodos().size(), "Lectura de archivo inexistente debe retornar lista vacía");

        repo.crear(new Contacto("Carlos Ruiz", "3001234567"));
        assertTrue(Files.exists(archivo), "El archivo debe crearse al agregar el primer contacto");

        String contenido = Files.readString(archivo, StandardCharsets.UTF_8).trim();
        assertEquals("Carlos Ruiz!3001234567", contenido, "El formato en archivo debe ser Nombre!Telefono");
    }

    private static void tc02CreacionVarios(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Ana", "3001111111"));
        repo.crear(new Contacto("Bruno", "3002222222"));
        repo.crear(new Contacto("Camila", "3003333333"));

        List<Contacto> todos = repo.leerTodos();
        assertEquals(3, todos.size(), "Deben existir 3 contactos");
        assertEquals("Bruno", todos.get(1).getNombre(), "El segundo contacto debe ser Bruno");
    }

    private static void tc03Lectura(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Diana", "3105556666"));
        repo.crear(new Contacto("Esteban", "3117778888"));

        Optional<Contacto> encontrado = repo.buscarPorNombre("diana");
        assertTrue(encontrado.isPresent(), "Debe encontrar a Diana sin importar mayúsculas");
        assertEquals("3105556666", encontrado.get().getTelefono(), "El teléfono debe coincidir");

        Optional<Contacto> inexistente = repo.buscarPorNombre("Fantasma");
        assertTrue(inexistente.isEmpty(), "No debe encontrar un contacto inexistente");
    }

    private static void tc04DuplicadoNombre(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Carlos Ruiz", "3001234567"));

        assertThrows(ContactoException.class, () -> repo.crear(new Contacto("carlos ruiz", "3009999999")));
        assertEquals(1, repo.leerTodos().size(), "No debe haberse agregado el duplicado");
    }

    private static void tc05DuplicadoTelefono(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Carlos Ruiz", "3001234567"));

        assertThrows(ContactoException.class, () -> repo.crear(new Contacto("Otro Contacto", "3001234567")));
        assertEquals(1, repo.leerTodos().size(), "No debe haberse agregado el teléfono duplicado");
    }

    private static void tc06Actualizacion(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Carlos", "3001111111"));
        repo.crear(new Contacto("Elena", "3002222222"));
        repo.crear(new Contacto("Fabio", "3003333333"));

        repo.actualizar("Carlos", "3209998888");
        assertEquals("3209998888", repo.buscarPorNombre("Carlos").orElseThrow().getTelefono(), "Teléfono actualizado");
        assertEquals("3002222222", repo.buscarPorNombre("Elena").orElseThrow().getTelefono(), "Elena intacta");
        assertEquals("3003333333", repo.buscarPorNombre("Fabio").orElseThrow().getTelefono(), "Fabio intacto");

        assertThrows(ContactoException.class, () -> repo.actualizar("Carlos", "3002222222"));
        assertThrows(ContactoException.class, () -> repo.actualizar("Carlos", new Contacto("Elena", "3209998888")));
        assertThrows(ContactoException.class, () -> repo.actualizar("NoExiste", "3110000000"));
    }

    private static void tc07Eliminacion(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Uno", "3001111111"));
        repo.crear(new Contacto("Dos", "3002222222"));
        repo.crear(new Contacto("Tres", "3003333333"));

        repo.eliminar("Dos");
        List<Contacto> restantes = repo.leerTodos();
        assertEquals(2, restantes.size(), "Deben quedar 2 contactos");
        assertTrue(repo.buscarPorNombre("Dos").isEmpty(), "Dos ya no debe existir");
        assertTrue(repo.buscarPorNombre("Uno").isPresent(), "Uno debe permanecer");
        assertTrue(repo.buscarPorNombre("Tres").isPresent(), "Tres debe permanecer");
    }

    private static void tc08EliminacionUltimo(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        repo.crear(new Contacto("Unico", "3001111111"));

        repo.eliminar("Unico");
        assertTrue(Files.exists(archivo), "El archivo debe seguir existiendo vacío");
        assertEquals(0, repo.leerTodos().size(), "La lista debe quedar vacía tras eliminar el último contacto");
    }

    private static void tc09PersistenciaNuevaInstancia(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos instancia1 = new ArchivoContactos(archivo);
        instancia1.crear(new Contacto("Persistente", "3123456789"));

        ArchivoContactos instancia2 = new ArchivoContactos(archivo);
        Optional<Contacto> recuperado = instancia2.buscarPorNombre("Persistente");
        assertTrue(recuperado.isPresent(), "Una nueva instancia debe leer lo persistido");
        assertEquals("3123456789", recuperado.get().getTelefono(), "El teléfono persistido debe coincidir");
    }

    private static void tc10Utf8Espanol(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        repo.crear(new Contacto("Sofía Peña Muñoz", "3159876543"));
        repo.crear(new Contacto("Andrés Ñáñez Óscar", "3161234567"));

        ArchivoContactos repoLectura = new ArchivoContactos(archivo);
        assertEquals("Sofía Peña Muñoz", repoLectura.buscarPorNombre("Sofía Peña Muñoz").orElseThrow().getNombre(), "UTF-8 intacto");
        assertEquals("Andrés Ñáñez Óscar", repoLectura.buscarPorNombre("Andrés Ñáñez Óscar").orElseThrow().getNombre(), "UTF-8 con Ñ/tildes intacto");
    }

    private static void tc11CerosIniciales(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        repo.crear(new Contacto("Contacto Ceros", "003001234567"));

        ArchivoContactos repoLectura = new ArchivoContactos(archivo);
        assertEquals("003001234567", repoLectura.buscarPorNombre("Contacto Ceros").orElseThrow().getTelefono(), "Ceros iniciales preservados");
    }

    private static void tc12Validaciones(Path dir) throws Exception {
        assertThrows(ContactoException.class, () -> new Contacto("Ana!Maria", "3001234567"));
        assertThrows(ContactoException.class, () -> new Contacto("Ana\nMaria", "3001234567"));
        assertThrows(ContactoException.class, () -> new Contacto("   ", "3001234567"));
        assertThrows(ContactoException.class, () -> new Contacto("Ana", "   "));
        assertThrows(ContactoException.class, () -> new Contacto("Ana", "300-ABC-12"));
        assertThrows(ContactoException.class, () -> new Contacto("Ana", "300!12345"));
    }

    private static void tc13ArchivoCorrupto(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        String contenidoOriginal = "Valido!3001111111\nLineaSinDelimitador\nOtro!3002222222\n";
        Files.writeString(archivo, contenidoOriginal, StandardCharsets.UTF_8);

        ArchivoContactos repo = new ArchivoContactos(archivo);
        assertThrows(ArchivoCorruptoException.class, repo::leerTodos);
        assertThrows(ArchivoCorruptoException.class, () -> repo.crear(new Contacto("Nuevo", "3009999999")));
        assertThrows(ArchivoCorruptoException.class, () -> repo.actualizar("Valido", "3008888888"));
        assertThrows(ArchivoCorruptoException.class, () -> repo.eliminar("Valido"));

        String contenidoDespues = Files.readString(archivo, StandardCharsets.UTF_8);
        assertEquals(contenidoOriginal, contenidoDespues, "El archivo corrupto NO debe sobrescribirse silenciosamente");
    }

    private static void tc14SinTemporalesResiduales(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        repo.crear(new Contacto("Alpha", "3001111111"));
        repo.actualizar("Alpha", "3002222222");
        repo.eliminar("Alpha");

        try (Stream<Path> archivos = Files.list(dir)) {
            long temporales = archivos.filter(p -> p.getFileName().toString().endsWith(".tmp")).count();
            assertEquals(0L, temporales, "No deben quedar archivos .tmp residuales");
        }
    }

    private static void tc15ArchivoCorruptoDuplicadosInternos(Path dir) throws Exception {
        Path archivoNombreDup = dir.resolve("dup_nombre.txt");
        String origNombre = "Laura!3001111111\nlaura!3002222222\n";
        Files.writeString(archivoNombreDup, origNombre, StandardCharsets.UTF_8);

        ArchivoContactos repoNombre = new ArchivoContactos(archivoNombreDup);
        assertThrows(ArchivoCorruptoException.class, repoNombre::leerTodos);
        assertThrows(ArchivoCorruptoException.class, () -> repoNombre.crear(new Contacto("Nuevo", "3009999999")));
        assertEquals(origNombre, Files.readString(archivoNombreDup, StandardCharsets.UTF_8), "No sobrescribir archivo con nombres duplicados");

        Path archivoTelDup = dir.resolve("dup_tel.txt");
        String origTel = "Laura!3001111111\nPedro!3001111111\n";
        Files.writeString(archivoTelDup, origTel, StandardCharsets.UTF_8);

        ArchivoContactos repoTel = new ArchivoContactos(archivoTelDup);
        assertThrows(ArchivoCorruptoException.class, repoTel::leerTodos);
        assertThrows(ArchivoCorruptoException.class, () -> repoTel.eliminar("Laura"));
        assertEquals(origTel, Files.readString(archivoTelDup, StandardCharsets.UTF_8), "No sobrescribir archivo con teléfonos duplicados");
    }

    private static void tc16SoloLectura(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        repo.crear(new Contacto("Protegido", "3001234567"));
        String contenidoOriginal = Files.readString(archivo, StandardCharsets.UTF_8);

        DosFileAttributeView dosView = Files.getFileAttributeView(archivo, DosFileAttributeView.class);
        PosixFileAttributeView posixView = Files.getFileAttributeView(archivo, PosixFileAttributeView.class);
        Set<PosixFilePermission> permisosPrevios = null;
        boolean soloLecturaAplicado = false;

        if (dosView != null) {
            dosView.setReadOnly(true);
            soloLecturaAplicado = dosView.readAttributes().isReadOnly();
        } else if (posixView != null) {
            permisosPrevios = posixView.readAttributes().permissions();
            posixView.setPermissions(PosixFilePermissions.fromString("r--r--r--"));
            Set<PosixFilePermission> actuales = posixView.readAttributes().permissions();
            soloLecturaAplicado = !actuales.contains(PosixFilePermission.OWNER_WRITE)
                    && !actuales.contains(PosixFilePermission.GROUP_WRITE)
                    && !actuales.contains(PosixFilePermission.OTHERS_WRITE);
        } else {
            soloLecturaAplicado = archivo.toFile().setReadOnly() && !Files.isWritable(archivo);
        }

        if (!soloLecturaAplicado) {
            throw new SkipTestException("El entorno actual no permite aplicar atributo de solo lectura.");
        }

        try {
            assertThrows(IOException.class, () -> repo.crear(new Contacto("Bloqueado", "3009999999")));
            assertThrows(IOException.class, () -> repo.actualizar("Protegido", "3208887777"));
            assertThrows(IOException.class, () -> repo.eliminar("Protegido"));
            assertEquals(contenidoOriginal, Files.readString(archivo, StandardCharsets.UTF_8),
                    "Un fallo de escritura en archivo solo lectura no debe destruir los registros anteriores");
        } finally {
            if (dosView != null) {
                dosView.setReadOnly(false);
            } else if (posixView != null && permisosPrevios != null) {
                posixView.setPermissions(permisosPrevios);
            } else {
                archivo.toFile().setWritable(true);
            }
        }
    }

    private static void tc20FalloEscrituraReproducibleSO(Path dir) throws Exception {
        // Destino es un directorio existente (fallo de escritura reproducible en Windows, Linux y macOS)
        Path destinoDirectorio = dir.resolve("friendsContact.txt");
        Files.createDirectory(destinoDirectorio);
        Path centinela = destinoDirectorio.resolve("datos_existentes.txt");
        Files.writeString(centinela, "INTACTO", StandardCharsets.UTF_8);

        ArchivoContactos repoDir = new ArchivoContactos(destinoDirectorio);
        assertThrows(IOException.class, repoDir::leerTodos);
        assertThrows(IOException.class, () -> repoDir.crear(new Contacto("Prueba", "3001234567")));
        assertEquals("INTACTO", Files.readString(centinela, StandardCharsets.UTF_8),
                "El fallo de escritura por destino inválido no debe alterar contenido existente");
    }

    private static void tc21RegresionLocaleH02(Path dir) throws Exception {
        Locale localeOriginal = Locale.getDefault();
        List<Locale> locales = List.of(
                Locale.forLanguageTag("tr-TR"),
                Locale.US,
                Locale.forLanguageTag("es-CO")
        );

        String claveIsmailRef = Contacto.normalizarNombreClave("\u0130smail"); // 'İsmail'
        String claveIbrahimRef = Contacto.normalizarNombreClave("Ibrahim");

        try {
            for (Locale loc : locales) {
                Locale.setDefault(loc);

                // Contrato equals/hashCode para "Ibrahim" vs "ibrahim" en todos los locales (incluyendo tr-TR)
                Contacto c1 = new Contacto("Ibrahim", "3001112222");
                Contacto c2 = new Contacto("ibrahim", "3001112222");
                assertTrue(c1.equals(c2) && c2.equals(c1), "equals debe ser simétrico en " + loc);
                assertEquals(c1.hashCode(), c2.hashCode(), "hashCode debe coincidir con equals en " + loc);
                assertEquals(claveIbrahimRef, Contacto.normalizarNombreClave("Ibrahim"), "Clave Ibrahim invariante en " + loc);

                // Consistencia de "İsmail" y "ismail" independiente del Locale por defecto
                assertEquals(claveIsmailRef, Contacto.normalizarNombreClave("\u0130smail"), "Clave İsmail invariante en " + loc);
                Contacto ismail1 = new Contacto("\u0130smail", "3003334444");
                Contacto ismail2 = new Contacto("\u0130SMAIL", "3003334444");
                assertTrue(ismail1.equals(ismail2), "equals İsmail/İSMAIL consistente en " + loc);
                assertEquals(ismail1.hashCode(), ismail2.hashCode(), "hashCode İsmail/İSMAIL consistente en " + loc);

                // Equivalencia Unicode NFC vs NFD ("Sofía" vs "Sofi\u0301a")
                Contacto nfc = new Contacto("Sof\u00eda", "3005556666");
                Contacto nfd = new Contacto("Sofi\u0301a", "3005556666");
                assertTrue(nfc.equals(nfd), "equals NFC vs NFD en " + loc);
                assertEquals(nfc.hashCode(), nfd.hashCode(), "hashCode NFC vs NFD en " + loc);

                // Duplicados en ArchivoContactos coherentes bajo cada Locale
                Path archivoLoc = dir.resolve("contactos_" + loc.toLanguageTag() + ".txt");
                ArchivoContactos repo = new ArchivoContactos(archivoLoc);
                repo.crear(new Contacto("Ibrahim", "3001112222"));
                assertThrows(ContactoException.class, () -> repo.crear(new Contacto("ibrahim", "3009998888")));
                repo.crear(new Contacto("Sof\u00eda", "3005556666"));
                assertThrows(ContactoException.class, () -> repo.crear(new Contacto("Sofi\u0301a", "3007778888")));
                assertTrue(repo.buscarPorNombre("IBRAHIM").isPresent(), "Búsqueda case-insensitive en " + loc);
                assertTrue(repo.buscarPorNombre("SOFI\u0301A").isPresent(), "Búsqueda NFD en " + loc);
            }
        } finally {
            Locale.setDefault(localeOriginal);
        }
    }

    private static void tc17ConcurrenciaInterna(Path dir) throws Exception {
        ArchivoContactos repo = new ArchivoContactos(dir.resolve("friendsContact.txt"));
        int hilos = 6;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch inicio = new CountDownLatch(1);
        List<Future<?>> futuros = new ArrayList<>();

        for (int i = 0; i < hilos; i++) {
            final int id = i;
            futuros.add(pool.submit(() -> {
                inicio.await();
                repo.crear(new Contacto("Hilo_" + id, "300000000" + id));
                repo.leerTodos();
                return null;
            }));
        }
        inicio.countDown();
        for (Future<?> f : futuros) {
            f.get();
        }
        pool.shutdown();

        assertEquals(hilos, repo.leerTodos().size(), "Todos los contactos creados concurrentemente deben persistir sin pérdida");
    }

    private static void tc18Multiproceso(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");

        Process p1 = new ProcessBuilder(javaBin, "-cp", classpath, "PruebaArchivoContactos", "--worker-write", archivo.toString())
                .redirectErrorStream(true)
                .start();
        String out1 = new String(p1.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit1 = p1.waitFor();
        assertEquals(0, exit1, "Subproceso 1 (escritura) debe terminar con código 0. Salida: " + out1);

        Process p2 = new ProcessBuilder(javaBin, "-cp", classpath, "PruebaArchivoContactos", "--worker-read", archivo.toString())
                .redirectErrorStream(true)
                .start();
        String out2 = new String(p2.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit2 = p2.waitFor();
        assertEquals(0, exit2, "Subproceso 2 (lectura/verificación) debe terminar con código 0. Salida: " + out2);
    }

    private static void tc19EventosSwingEdt(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        AtomicBoolean respuestaConfirmacion = new AtomicBoolean(false);
        AtomicReference<Throwable> errorEdt = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            VentanaPrueba ventana = null;
            try {
                ventana = new VentanaPrueba(repo, respuestaConfirmacion);

                // Create 2 contactos mediante eventos reales de botón
                ventana.setNombre("Ana");
                ventana.setTelefono("3001111111");
                ventana.clickCreate();

                ventana.setNombre("Luis");
                ventana.setTelefono("3002222222");
                ventana.clickCreate();

                assertEquals(2, ventana.contarFilas(), "GUI debe mostrar 2 filas");

                // Rechazo de duplicado en Create
                ventana.setNombre("ana");
                ventana.setTelefono("3009999999");
                ventana.clickCreate();
                assertEquals(2, repo.leerTodos().size(), "Duplicado en Create no debe alterar el archivo");

                // Update de Ana conservando a Luis intacto
                ventana.seleccionarFila(0);
                ventana.setTelefono("3205555555");
                ventana.clickUpdate();
                assertEquals("3205555555", repo.buscarPorNombre("Ana").orElseThrow().getTelefono(), "Ana actualizada vía GUI");
                assertEquals("3002222222", repo.buscarPorNombre("Luis").orElseThrow().getTelefono(), "Luis preservado tras Update");

                // Rechazo de duplicado en Update (teléfono de Luis)
                ventana.seleccionarFila(0);
                ventana.setTelefono("3002222222");
                ventana.clickUpdate();
                assertEquals("3205555555", repo.buscarPorNombre("Ana").orElseThrow().getTelefono(), "Duplicado en Update rechazado");

                // Cancelación de Delete (confirmarEliminacion retorna false)
                respuestaConfirmacion.set(false);
                ventana.seleccionarFila(0);
                ventana.clickDelete();
                assertEquals(2, repo.leerTodos().size(), "Cancelar Delete no debe modificar el archivo");
                assertEquals("Eliminación cancelada.", ventana.obtenerEstado(), "Estado debe indicar cancelación");

                // Confirmación de Delete (confirmarEliminacion retorna true)
                respuestaConfirmacion.set(true);
                ventana.seleccionarFila(0);
                ventana.clickDelete();
                assertEquals(1, repo.leerTodos().size(), "Confirmar Delete debe eliminar únicamente el contacto seleccionado");
                assertTrue(repo.buscarPorNombre("Luis").isPresent(), "Luis debe permanecer intacto");
            } catch (Throwable t) {
                errorEdt.set(t);
            } finally {
                if (ventana != null) {
                    ventana.dispose();
                }
            }
        });

        if (errorEdt.get() != null) {
            throw new AssertionError("Error en prueba Swing EDT: " + errorEdt.get().getMessage(), errorEdt.get());
        }
    }

    private static void tc22RegresionH04ReadInexistenteUpdate(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        AtomicBoolean respuestaConfirmacion = new AtomicBoolean(false);
        AtomicReference<Throwable> errorEdt = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            VentanaPrueba ventana = null;
            try {
                ventana = new VentanaPrueba(repo, respuestaConfirmacion);

                // Paso 1: Crear Ana y Beto
                ventana.setNombre("Ana");
                ventana.setTelefono("111");
                ventana.clickCreate();

                ventana.setNombre("Beto");
                ventana.setTelefono("222");
                ventana.clickCreate();
                assertEquals(2, repo.leerTodos().size(), "Deben existir Ana y Beto");

                // Paso 2: Seleccionar a Ana en la tabla
                ventana.seleccionarFila(0);
                assertEquals("Ana", ventana.obtenerNombre(), "Debe cargarse Ana al seleccionar fila 0");

                // Paso 3: Escribir Carlos en el formulario
                ventana.setNombre("Carlos");

                // Paso 4: Pulsar Read -> Carlos no existe, la selección debe quedar invalidada
                ventana.clickRead();
                assertEquals(-1, ventana.obtenerFilaSeleccionada(), "Tras Read inexistente no debe quedar fila seleccionada");

                // Paso 5: Introducir teléfono 789 y pulsar Update -> debe fallar sin tocar a Ana ni guardar a Carlos
                ventana.setTelefono("789");
                ventana.clickUpdate();

                List<Contacto> registros = repo.leerTodos();
                assertEquals(2, registros.size(), "Deben conservarse exactamente 2 contactos");
                assertEquals("111", repo.buscarPorNombre("Ana").orElseThrow().getTelefono(), "Ana debe permanecer intacta");
                assertEquals("222", repo.buscarPorNombre("Beto").orElseThrow().getTelefono(), "Beto debe permanecer intacto");
                assertTrue(repo.buscarPorNombre("Carlos").isEmpty(), "Carlos NO debe haber sido guardado");
                assertTrue(ventana.obtenerEstado().contains("Carlos"), "Estado debe informar que Carlos no existe");
            } catch (Throwable t) {
                errorEdt.set(t);
            } finally {
                if (ventana != null) {
                    ventana.dispose();
                }
            }
        });

        if (errorEdt.get() != null) {
            throw new AssertionError("Error en TC-22 (H04): " + errorEdt.get().getMessage(), errorEdt.get());
        }
    }

    private static void tc23ActualizacionLegitimaSeleccionado(Path dir) throws Exception {
        Path archivo = dir.resolve("friendsContact.txt");
        ArchivoContactos repo = new ArchivoContactos(archivo);
        AtomicBoolean respuestaConfirmacion = new AtomicBoolean(false);
        AtomicReference<Throwable> errorEdt = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            VentanaPrueba ventana = null;
            try {
                ventana = new VentanaPrueba(repo, respuestaConfirmacion);

                ventana.setNombre("Ana");
                ventana.setTelefono("111");
                ventana.clickCreate();

                ventana.setNombre("Beto");
                ventana.setTelefono("222");
                ventana.clickCreate();

                // Seleccionar Ana y actualizar legítimamente tanto nombre como teléfono
                ventana.seleccionarFila(0);
                ventana.setNombre("Ana María");
                ventana.setTelefono("3119998888");
                ventana.clickUpdate();

                assertEquals(2, repo.leerTodos().size(), "Deben seguir existiendo 2 contactos");
                assertTrue(repo.buscarPorNombre("Ana").isEmpty(), "El nombre antiguo Ana fue renombrado");
                assertEquals("3119998888", repo.buscarPorNombre("Ana María").orElseThrow().getTelefono(), "Ana María actualizada");
                assertEquals("222", repo.buscarPorNombre("Beto").orElseThrow().getTelefono(), "Beto permanece intacto");
            } catch (Throwable t) {
                errorEdt.set(t);
            } finally {
                if (ventana != null) {
                    ventana.dispose();
                }
            }
        });

        if (errorEdt.get() != null) {
            throw new AssertionError("Error en TC-23: " + errorEdt.get().getMessage(), errorEdt.get());
        }
    }

    /** Subclase de prueba de {@link VentanaPrincipal} que evita diálogos modales bloqueantes en pruebas automatizadas. */
    private static final class VentanaPrueba extends VentanaPrincipal {

        private final AtomicBoolean respuestaConfirmacion;

        VentanaPrueba(ArchivoContactos archivoContactos, AtomicBoolean respuestaConfirmacion) {
            super(archivoContactos);
            this.respuestaConfirmacion = respuestaConfirmacion;
        }

        @Override
        protected boolean confirmarEliminacion(Contacto contacto) {
            return respuestaConfirmacion.get();
        }

        @Override
        protected void mostrarInfo(String titulo, String mensaje) {
            // Suprimido para ejecución no bloqueante en pruebas automatizadas.
        }

        @Override
        protected void mostrarAdvertencia(String titulo, String mensaje) {
            getLblEstado().setText(mensaje);
        }

        @Override
        protected void mostrarError(String titulo, String mensaje) {
            getLblEstado().setText(mensaje);
        }

        void setNombre(String valor) {
            getTxtNombre().setText(valor);
        }

        void setTelefono(String valor) {
            getTxtTelefono().setText(valor);
        }

        void clickCreate() {
            getBtnCreate().doClick();
        }

        void clickRead() {
            getBtnRead().doClick();
        }

        void clickUpdate() {
            getBtnUpdate().doClick();
        }

        void clickDelete() {
            getBtnDelete().doClick();
        }

        int contarFilas() {
            return getTablaContactos().getRowCount();
        }

        void seleccionarFila(int fila) {
            getTablaContactos().setRowSelectionInterval(fila, fila);
        }

        int obtenerFilaSeleccionada() {
            return getTablaContactos().getSelectedRow();
        }

        String obtenerNombre() {
            return getTxtNombre().getText();
        }

        String obtenerEstado() {
            return getLblEstado().getText();
        }
    }

    // --- Utilidades de aserción ---

    private static void assertTrue(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new AssertionError(mensaje);
        }
    }

    private static void assertEquals(Object esperado, Object actual, String mensaje) {
        if (esperado == null ? actual != null : !esperado.equals(actual)) {
            throw new AssertionError(mensaje + " (esperado=" + esperado + ", actual=" + actual + ")");
        }
    }

    @FunctionalInterface
    private interface Accion {
        void correr() throws Exception;
    }

    private static void assertThrows(Class<? extends Throwable> tipoEsperado, Accion accion) {
        try {
            accion.correr();
        } catch (Throwable t) {
            if (tipoEsperado.isInstance(t)) {
                return;
            }
            throw new AssertionError("Se esperaba " + tipoEsperado.getSimpleName()
                    + " pero se lanzó " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
        throw new AssertionError("Se esperaba " + tipoEsperado.getSimpleName() + " pero no se lanzó ninguna excepción.");
    }

    private static void limpiarDirectorio(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            List<Path> rutas = s.sorted((a, b) -> Integer.compare(b.getNameCount(), a.getNameCount())).toList();
            for (Path p : rutas) {
                if (Files.isRegularFile(p)) {
                    DosFileAttributeView dosView = Files.getFileAttributeView(p, DosFileAttributeView.class);
                    if (dosView != null) {
                        dosView.setReadOnly(false);
                    }
                    PosixFileAttributeView posixView = Files.getFileAttributeView(p, PosixFileAttributeView.class);
                    if (posixView != null) {
                        posixView.setPermissions(PosixFilePermissions.fromString("rw-r--r--"));
                    }
                }
                Files.deleteIfExists(p);
            }
        } catch (IOException ex) {
            System.err.println("Aviso: no se pudo limpiar directorio temporal " + dir + ": " + ex.getMessage());
        }
    }
}
