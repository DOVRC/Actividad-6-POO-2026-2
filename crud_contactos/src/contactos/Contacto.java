package contactos;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Modelo de dominio que representa un contacto con nombre y número telefónico.
 * Garantiza las reglas de validación y la serialización al formato {@code Nombre!Telefono}.
 */
public final class Contacto {

    public static final String DELIMITADOR = "!";
    private static final Pattern PATRON_TELEFONO = Pattern.compile("^\\d+$");

    private final String nombre;
    private final String telefono;

    /**
     * Crea un contacto validando nombre y teléfono.
     *
     * @param nombre   nombre del contacto (no vacío, sin '!' ni saltos de línea)
     * @param telefono número telefónico como cadena de dígitos (conserva ceros iniciales)
     * @throws ContactoException si algún campo incumple las reglas de validación
     */
    public Contacto(String nombre, String telefono) throws ContactoException {
        this.nombre = validarNombre(nombre);
        this.telefono = validarTelefono(telefono);
    }

    public static String validarNombre(String nombre) throws ContactoException {
        if (nombre == null) {
            throw new ContactoException("El nombre es obligatorio.");
        }
        if (nombre.contains("\r") || nombre.contains("\n")) {
            throw new ContactoException("El nombre no puede contener saltos de línea.");
        }
        String limpio = nombre.trim();
        if (limpio.isEmpty()) {
            throw new ContactoException("El nombre no puede estar vacío.");
        }
        if (limpio.contains(DELIMITADOR)) {
            throw new ContactoException("El nombre no puede contener el carácter '" + DELIMITADOR + "'.");
        }
        return limpio;
    }

    public static String validarTelefono(String telefono) throws ContactoException {
        if (telefono == null) {
            throw new ContactoException("El teléfono es obligatorio.");
        }
        if (telefono.contains("\r") || telefono.contains("\n")) {
            throw new ContactoException("El teléfono no puede contener saltos de línea.");
        }
        String limpio = telefono.trim();
        if (limpio.isEmpty()) {
            throw new ContactoException("El teléfono no puede estar vacío.");
        }
        if (limpio.contains(DELIMITADOR)) {
            throw new ContactoException("El teléfono no puede contener el carácter '" + DELIMITADOR + "'.");
        }
        if (!PATRON_TELEFONO.matcher(limpio).matches()) {
            throw new ContactoException("El teléfono debe contener únicamente dígitos numéricos.");
        }
        return limpio;
    }

    public String getNombre() {
        return nombre;
    }

    public String getTelefono() {
        return telefono;
    }

    /**
     * Genera la clave canónica de comparación para un nombre de contacto,
     * independiente de la configuración regional ({@link Locale}) y de la forma
     * de composición Unicode (NFC/NFD).
     *
     * @param nombre nombre a normalizar
     * @return clave normalizada en minúsculas con {@link Locale#ROOT}
     */
    public static String normalizarNombreClave(String nombre) {
        if (nombre == null) {
            return "";
        }
        return Normalizer.normalize(nombre.trim(), Normalizer.Form.NFC)
                .toUpperCase(Locale.ROOT)
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Serializa el contacto al formato de archivo {@code Nombre!Telefono}.
     */
    public String aLineaArchivo() {
        return nombre + DELIMITADOR + telefono;
    }

    /**
     * Deserializa una línea del archivo {@code friendsContact.txt} validando su integridad.
     *
     * @param linea       línea leída desde el archivo
     * @param numeroLinea número de línea (1-indexed) para diagnóstico de errores
     * @return instancia válida de {@link Contacto}
     * @throws ArchivoCorruptoException si la línea no cumple el formato {@code Nombre!Telefono}
     */
    public static Contacto desdeLineaArchivo(String linea, int numeroLinea) throws ArchivoCorruptoException {
        if (linea == null) {
            throw new ArchivoCorruptoException(numeroLinea, "línea nula.");
        }
        int indice = linea.indexOf(DELIMITADOR);
        if (indice == -1) {
            throw new ArchivoCorruptoException(numeroLinea, "falta el delimitador '" + DELIMITADOR + "'.");
        }
        if (linea.indexOf(DELIMITADOR, indice + 1) != -1) {
            throw new ArchivoCorruptoException(numeroLinea, "contiene más de un delimitador '" + DELIMITADOR + "'.");
        }
        String parteNombre = linea.substring(0, indice);
        String parteTelefono = linea.substring(indice + 1);
        try {
            return new Contacto(parteNombre, parteTelefono);
        } catch (ContactoException e) {
            throw new ArchivoCorruptoException(numeroLinea, e.getMessage());
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Contacto otro)) {
            return false;
        }
        return normalizarNombreClave(nombre).equals(normalizarNombreClave(otro.nombre))
                && telefono.equals(otro.telefono);
    }

    @Override
    public int hashCode() {
        return Objects.hash(normalizarNombreClave(nombre), telefono);
    }

    @Override
    public String toString() {
        return "Contacto{nombre='" + nombre + "', telefono='" + telefono + "'}";
    }
}
