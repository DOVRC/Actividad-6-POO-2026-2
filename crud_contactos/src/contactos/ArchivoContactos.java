package contactos;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Capa de persistencia para operaciones CRUD sobre el archivo de texto
 * {@code friendsContact.txt} en codificación UTF-8.
 * <p>
 * Reglas clave:
 * <ul>
 *   <li>Unicidad de nombre (clave canónica Unicode independiente de {@code Locale} vía {@link Contacto#normalizarNombreClave(String)}) y de teléfono.</li>
 *   <li>Sincronización interna mediante bloqueo de instancia ({@code synchronized}): protege la concurrencia entre hilos <b>dentro de la misma instancia/JVM</b>, no entre procesos externos del sistema operativo.</li>
 *   <li>Política explícita de solo lectura: antes de modificar un archivo existente se verifican atributos DOS/POSIX y permisos de escritura, lanzando {@link IOException} sin alterar el archivo original si está protegido.</li>
 *   <li>Escritura segura mediante archivo temporal en el mismo directorio y reemplazo atómico con fallback documentado.</li>
 *   <li>Detección estricta de líneas corruptas o duplicados internos sin sobrescribir silenciosamente el archivo.</li>
 * </ul>
 */
public class ArchivoContactos {

    public static final String ARCHIVO_POR_DEFECTO = "friendsContact.txt";

    private final Path rutaArchivo;
    private final Object bloqueo = new Object();

    /**
     * Crea un gestor apuntando al archivo por defecto {@code friendsContact.txt}.
     */
    public ArchivoContactos() {
        this(Path.of(ARCHIVO_POR_DEFECTO));
    }

    /**
     * Crea un gestor apuntando a una ruta específica (útil para pruebas automatizadas).
     *
     * @param rutaArchivo ruta al archivo de texto de contactos
     */
    public ArchivoContactos(Path rutaArchivo) {
        if (rutaArchivo == null) {
            throw new IllegalArgumentException("La ruta del archivo no puede ser nula.");
        }
        this.rutaArchivo = rutaArchivo;
    }

    public Path getRutaArchivo() {
        return rutaArchivo;
    }

    /**
     * Lee todos los contactos almacenados en el archivo.
     * Si el archivo no existe, retorna una lista vacía.
     * Detecta líneas malformadas y registros con nombre o teléfono duplicados
     * dentro del propio archivo.
     *
     * @return lista de contactos válidos
     * @throws IOException              si ocurre un error de entrada/salida
     * @throws ArchivoCorruptoException si alguna línea no vacía tiene formato inválido o duplica un registro existente
     */
    public List<Contacto> leerTodos() throws IOException, ArchivoCorruptoException {
        synchronized (bloqueo) {
            List<Contacto> contactos = new ArrayList<>();
            if (!Files.exists(rutaArchivo)) {
                return contactos;
            }
            if (Files.isDirectory(rutaArchivo)) {
                throw new IOException("La ruta de contactos corresponde a un directorio y no a un archivo regular: " + rutaArchivo);
            }
            Set<String> nombresVistos = new HashSet<>();
            Set<String> telefonosVistos = new HashSet<>();
            try (BufferedReader reader = Files.newBufferedReader(rutaArchivo, StandardCharsets.UTF_8)) {
                String linea;
                int numeroLinea = 0;
                while ((linea = reader.readLine()) != null) {
                    numeroLinea++;
                    if (linea.trim().isEmpty()) {
                        continue;
                    }
                    Contacto contacto = Contacto.desdeLineaArchivo(linea, numeroLinea);
                    String claveNombre = Contacto.normalizarNombreClave(contacto.getNombre());
                    if (!nombresVistos.add(claveNombre)) {
                        throw new ArchivoCorruptoException(
                                numeroLinea,
                                "nombre duplicado en el archivo ('" + contacto.getNombre() + "')."
                        );
                    }
                    if (!telefonosVistos.add(contacto.getTelefono())) {
                        throw new ArchivoCorruptoException(
                                numeroLinea,
                                "teléfono duplicado en el archivo ('" + contacto.getTelefono() + "')."
                        );
                    }
                    contactos.add(contacto);
                }
            }
            return contactos;
        }
    }

    /**
     * Busca un contacto por nombre utilizando la clave normalizada independiente de {@code Locale}.
     */
    public Optional<Contacto> buscarPorNombre(String nombre) throws IOException, ContactoException {
        synchronized (bloqueo) {
            String claveBuscada = Contacto.normalizarNombreClave(Contacto.validarNombre(nombre));
            for (Contacto c : leerTodos()) {
                if (Contacto.normalizarNombreClave(c.getNombre()).equals(claveBuscada)) {
                    return Optional.of(c);
                }
            }
            return Optional.empty();
        }
    }

    /**
     * Registra un nuevo contacto en el archivo, creándolo si aún no existe.
     * Rechaza duplicados por nombre (normalización Unicode independiente de {@code Locale}) o por teléfono.
     */
    public void crear(Contacto nuevo) throws IOException, ContactoException {
        if (nuevo == null) {
            throw new ContactoException("El contacto no puede ser nulo.");
        }
        synchronized (bloqueo) {
            List<Contacto> contactos = leerTodos();
            String claveNuevo = Contacto.normalizarNombreClave(nuevo.getNombre());
            for (Contacto existente : contactos) {
                if (Contacto.normalizarNombreClave(existente.getNombre()).equals(claveNuevo)) {
                    throw new ContactoException("Ya existe un contacto con el nombre '" + nuevo.getNombre() + "'.");
                }
                if (existente.getTelefono().equals(nuevo.getTelefono())) {
                    throw new ContactoException("Ya existe un contacto con el teléfono '" + nuevo.getTelefono() + "'.");
                }
            }
            contactos.add(nuevo);
            escribirAtomico(contactos);
        }
    }

    /**
     * Actualiza un contacto identificado por {@code nombreOriginal} con los nuevos datos.
     * Permite mantener el mismo nombre o teléfono sin generar falso conflicto consigo mismo,
     * pero rechaza colisiones con otros contactos existentes.
     */
    public void actualizar(String nombreOriginal, Contacto actualizado) throws IOException, ContactoException {
        if (actualizado == null) {
            throw new ContactoException("El contacto actualizado no puede ser nulo.");
        }
        synchronized (bloqueo) {
            String objetivo = Contacto.validarNombre(nombreOriginal);
            String claveObjetivo = Contacto.normalizarNombreClave(objetivo);
            String claveActualizado = Contacto.normalizarNombreClave(actualizado.getNombre());
            List<Contacto> contactos = leerTodos();

            int indiceObjetivo = -1;
            for (int i = 0; i < contactos.size(); i++) {
                if (Contacto.normalizarNombreClave(contactos.get(i).getNombre()).equals(claveObjetivo)) {
                    indiceObjetivo = i;
                    break;
                }
            }
            if (indiceObjetivo == -1) {
                throw new ContactoException("No existe un contacto con el nombre '" + objetivo + "'.");
            }

            for (int i = 0; i < contactos.size(); i++) {
                if (i == indiceObjetivo) {
                    continue;
                }
                Contacto otro = contactos.get(i);
                if (Contacto.normalizarNombreClave(otro.getNombre()).equals(claveActualizado)) {
                    throw new ContactoException("Ya existe otro contacto con el nombre '" + actualizado.getNombre() + "'.");
                }
                if (otro.getTelefono().equals(actualizado.getTelefono())) {
                    throw new ContactoException("Ya existe otro contacto con el teléfono '" + actualizado.getTelefono() + "'.");
                }
            }

            contactos.set(indiceObjetivo, actualizado);
            escribirAtomico(contactos);
        }
    }

    /**
     * Sobrecarga conveniente para actualizar el teléfono de un contacto conservando su nombre.
     */
    public void actualizar(String nombre, String nuevoTelefono) throws IOException, ContactoException {
        Contacto actualizado = new Contacto(nombre, nuevoTelefono);
        actualizar(nombre, actualizado);
    }

    /**
     * Elimina el contacto con el nombre indicado (normalización independiente de {@code Locale}).
     */
    public void eliminar(String nombre) throws IOException, ContactoException {
        synchronized (bloqueo) {
            String objetivo = Contacto.validarNombre(nombre);
            String claveObjetivo = Contacto.normalizarNombreClave(objetivo);
            List<Contacto> contactos = leerTodos();

            int indiceObjetivo = -1;
            for (int i = 0; i < contactos.size(); i++) {
                if (Contacto.normalizarNombreClave(contactos.get(i).getNombre()).equals(claveObjetivo)) {
                    indiceObjetivo = i;
                    break;
                }
            }
            if (indiceObjetivo == -1) {
                throw new ContactoException("No existe un contacto con el nombre '" + objetivo + "'.");
            }

            contactos.remove(indiceObjetivo);
            escribirAtomico(contactos);
        }
    }

    /**
     * Verifica explícitamente si el destino existente puede modificarse, respetando
     * el atributo DOS de solo lectura en Windows y permisos POSIX / {@code isWritable} en Unix.
     */
    private void verificarDestinoEscribible(Path destino) throws IOException {
        if (!Files.exists(destino)) {
            return;
        }
        if (Files.isDirectory(destino)) {
            throw new IOException("La ruta de destino corresponde a un directorio y no a un archivo regular: " + destino);
        }
        DosFileAttributeView dosView = Files.getFileAttributeView(destino, DosFileAttributeView.class);
        if (dosView != null && dosView.readAttributes().isReadOnly()) {
            throw new IOException("El archivo de contactos está en modo solo lectura y no puede modificarse.");
        }
        PosixFileAttributeView posixView = Files.getFileAttributeView(destino, PosixFileAttributeView.class);
        if (posixView != null) {
            Set<PosixFilePermission> permisos = posixView.readAttributes().permissions();
            boolean tienePermisoEscritura = permisos.contains(PosixFilePermission.OWNER_WRITE)
                    || permisos.contains(PosixFilePermission.GROUP_WRITE)
                    || permisos.contains(PosixFilePermission.OTHERS_WRITE);
            if (!tienePermisoEscritura || !Files.isWritable(destino)) {
                throw new IOException("El archivo de contactos está en modo solo lectura y no puede modificarse.");
            }
        } else if (!Files.isWritable(destino)) {
            throw new IOException("El archivo de contactos está en modo solo lectura y no puede modificarse.");
        }
    }

    /**
     * Escribe todos los contactos en un archivo temporal dentro del mismo directorio
     * y lo mueve sobre el archivo destino de forma atómica.
     * <p>
     * Antes de crear o mover el archivo temporal, verifica mediante
     * {@link #verificarDestinoEscribible(Path)} que el archivo destino no esté marcado
     * como solo lectura ni sea un directorio.
     * <p>
     * <b>Limitación del fallback no atómico:</b> si el sistema de archivos subyacente no
     * soporta {@link StandardCopyOption#ATOMIC_MOVE} (lanzando
     * {@link AtomicMoveNotSupportedException}), se recurre a
     * {@code Files.move(temp, destino, REPLACE_EXISTING)}, operación que no garantiza
     * atomicidad estricta ante un corte abrupto de energía o fallo del sistema durante el
     * reemplazo. Crear el temporal en el mismo directorio minimiza la probabilidad de este
     * fallback en sistemas locales como NTFS o ext4.
     */
    private void escribirAtomico(List<Contacto> contactos) throws IOException {
        Path destino = rutaArchivo.toAbsolutePath().normalize();
        verificarDestinoEscribible(destino);

        Path directorio = destino.getParent();
        if (directorio != null && !Files.exists(directorio)) {
            Files.createDirectories(directorio);
        }

        Path archivoTemporal = Files.createTempFile(directorio, "friendsContact_", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(archivoTemporal, StandardCharsets.UTF_8)) {
                for (Contacto c : contactos) {
                    writer.write(c.aLineaArchivo());
                    writer.newLine();
                }
            }

            try {
                Files.move(
                        archivoTemporal,
                        destino,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(archivoTemporal, destino, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(archivoTemporal);
        }
    }
}
