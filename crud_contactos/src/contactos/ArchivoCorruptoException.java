package contactos;

/**
 * Excepción controlada lanzada cuando el archivo de contactos contiene
 * registros con formato inválido o corrupto (ausencia de '!', exceso de '!'
 * o campos vacíos/inválidos). Impide sobrescribir silenciosamente los datos.
 */
public class ArchivoCorruptoException extends ContactoException {

    private final int numeroLinea;

    public ArchivoCorruptoException(int numeroLinea, String detalle) {
        super("Registro corrupto en la línea " + numeroLinea + ": " + detalle);
        this.numeroLinea = numeroLinea;
    }

    public int getNumeroLinea() {
        return numeroLinea;
    }
}
