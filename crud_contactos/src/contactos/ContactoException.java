package contactos;

/**
 * Excepción de dominio para errores de validación o reglas de negocio
 * en la gestión de contactos (campos inválidos, duplicados, no encontrados).
 */
public class ContactoException extends Exception {

    public ContactoException(String mensaje) {
        super(mensaje);
    }

    public ContactoException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
