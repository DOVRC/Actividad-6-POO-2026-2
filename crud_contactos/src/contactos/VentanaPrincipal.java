package contactos;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Interfaz gráfica Swing para gestionar contactos (Create, Read, Update, Delete)
 * persistidos en {@code friendsContact.txt}.
 */
public class VentanaPrincipal extends JFrame {

    private final ArchivoContactos archivoContactos;

    private final JTextField txtNombre;
    private final JTextField txtTelefono;
    private final JButton btnCreate;
    private final JButton btnRead;
    private final JButton btnUpdate;
    private final JButton btnDelete;
    private final JButton btnLimpiar;

    private final DefaultTableModel modeloTabla;
    private final JTable tablaContactos;
    private final JLabel lblEstado;

    /** Guarda el nombre del contacto seleccionado en la tabla para facilitar Update/Delete. */
    private String nombreSeleccionado;

    public VentanaPrincipal() {
        this(new ArchivoContactos());
    }

    public VentanaPrincipal(ArchivoContactos archivoContactos) {
        super("Gestión de Contactos — CRUD (Actividad 6)");
        this.archivoContactos = archivoContactos;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(620, 460));
        setLayout(new BorderLayout(10, 10));

        // Panel superior: formulario + botones CRUD
        JPanel panelSuperior = new JPanel(new BorderLayout(8, 8));
        panelSuperior.setBorder(BorderFactory.createEmptyBorder(12, 12, 4, 12));

        JPanel panelFormulario = new JPanel(new GridBagLayout());
        panelFormulario.setBorder(BorderFactory.createTitledBorder("Datos del Contacto"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel lblNombre = new JLabel("Nombre:");
        txtNombre = new JTextField(25);
        JLabel lblTelefono = new JLabel("Teléfono:");
        txtTelefono = new JTextField(25);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.0;
        panelFormulario.add(lblNombre, gbc);

        gbc.gridx = 1;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        panelFormulario.add(txtNombre, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.0;
        panelFormulario.add(lblTelefono, gbc);

        gbc.gridx = 1;
        gbc.gridy = 1;
        gbc.weightx = 1.0;
        panelFormulario.add(txtTelefono, gbc);

        JPanel panelBotones = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 6));
        btnCreate = new JButton("Create");
        btnRead = new JButton("Read");
        btnUpdate = new JButton("Update");
        btnDelete = new JButton("Delete");
        btnLimpiar = new JButton("Limpiar");

        panelBotones.add(btnCreate);
        panelBotones.add(btnRead);
        panelBotones.add(btnUpdate);
        panelBotones.add(btnDelete);
        panelBotones.add(btnLimpiar);

        panelSuperior.add(panelFormulario, BorderLayout.CENTER);
        panelSuperior.add(panelBotones, BorderLayout.SOUTH);

        // Panel central: tabla de contactos
        modeloTabla = new DefaultTableModel(new Object[]{"Nombre", "Teléfono"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaContactos = new JTable(modeloTabla);
        tablaContactos.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablaContactos.getTableHeader().setReorderingAllowed(false);

        JScrollPane scrollTabla = new JScrollPane(tablaContactos);
        scrollTabla.setBorder(BorderFactory.createTitledBorder("Contactos almacenados (friendsContact.txt)"));
        JPanel panelCentro = new JPanel(new BorderLayout());
        panelCentro.setBorder(BorderFactory.createEmptyBorder(0, 12, 4, 12));
        panelCentro.add(scrollTabla, BorderLayout.CENTER);

        // Panel inferior: barra de estado
        lblEstado = new JLabel("Listo.");
        lblEstado.setFont(lblEstado.getFont().deriveFont(Font.PLAIN, 12f));
        lblEstado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Color.LIGHT_GRAY),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)
        ));

        add(panelSuperior, BorderLayout.NORTH);
        add(panelCentro, BorderLayout.CENTER);
        add(lblEstado, BorderLayout.SOUTH);

        registrarEventos();
        cargarTablaInicial();

        pack();
        setLocationRelativeTo(null);
    }

    private void registrarEventos() {
        btnCreate.addActionListener(e -> accionCreate());
        btnRead.addActionListener(e -> accionRead());
        btnUpdate.addActionListener(e -> accionUpdate());
        btnDelete.addActionListener(e -> accionDelete());
        btnLimpiar.addActionListener(e -> limpiarFormulario());

        tablaContactos.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int fila = tablaContactos.getSelectedRow();
                if (fila >= 0) {
                    String nombre = String.valueOf(modeloTabla.getValueAt(fila, 0));
                    String telefono = String.valueOf(modeloTabla.getValueAt(fila, 1));
                    nombreSeleccionado = nombre;
                    txtNombre.setText(nombre);
                    txtTelefono.setText(telefono);
                } else {
                    nombreSeleccionado = null;
                }
            }
        });
    }

    private void cargarTablaInicial() {
        try {
            List<Contacto> contactos = archivoContactos.leerTodos();
            actualizarTabla(contactos);
            if (contactos.isEmpty()) {
                setEstado("Sin contactos registrados todavía.");
            } else {
                setEstado("Cargados " + contactos.size() + " contacto(s) desde " + archivoContactos.getRutaArchivo().getFileName() + ".");
            }
        } catch (ArchivoCorruptoException ex) {
            manejarArchivoCorrupto(ex);
        } catch (IOException ex) {
            mostrarError("Error de lectura", "No se pudo leer el archivo de contactos:\n" + ex.getMessage());
        }
    }

    private void accionCreate() {
        try {
            Contacto nuevo = new Contacto(txtNombre.getText(), txtTelefono.getText());
            archivoContactos.crear(nuevo);
            actualizarTabla(archivoContactos.leerTodos());
            limpiarFormulario();
            setEstado("Contacto '" + nuevo.getNombre() + "' creado correctamente.");
            mostrarInfo("Create", "Contacto creado correctamente.");
        } catch (ArchivoCorruptoException ex) {
            manejarArchivoCorrupto(ex);
        } catch (ContactoException ex) {
            mostrarAdvertencia("Validación / Duplicado", ex.getMessage());
        } catch (IOException ex) {
            mostrarError("Error de escritura", "No se pudo guardar el contacto:\n" + ex.getMessage());
        }
    }

    private void accionRead() {
        try {
            String nombreBuscado = txtNombre.getText().trim();
            List<Contacto> todos = archivoContactos.leerTodos();
            actualizarTabla(todos);

            if (nombreBuscado.isEmpty()) {
                if (todos.isEmpty()) {
                    setEstado("El archivo está vacío o aún no existe.");
                    mostrarInfo("Read", "No hay contactos registrados en el archivo.");
                } else {
                    setEstado("Mostrando " + todos.size() + " contacto(s).");
                }
                return;
            }

            Optional<Contacto> encontrado = archivoContactos.buscarPorNombre(nombreBuscado);
            if (encontrado.isPresent()) {
                Contacto c = encontrado.get();
                txtNombre.setText(c.getNombre());
                txtTelefono.setText(c.getTelefono());
                nombreSeleccionado = c.getNombre();
                seleccionarEnTabla(c.getNombre());
                setEstado("Contacto encontrado: " + c.getNombre() + " — " + c.getTelefono());
            } else {
                tablaContactos.clearSelection();
                nombreSeleccionado = null;
                setEstado("No se encontró el contacto '" + nombreBuscado + "'.");
                mostrarAdvertencia("Read", "No se encontró ningún contacto con el nombre '" + nombreBuscado + "'.");
            }
        } catch (ArchivoCorruptoException ex) {
            manejarArchivoCorrupto(ex);
        } catch (ContactoException ex) {
            mostrarAdvertencia("Validación", ex.getMessage());
        } catch (IOException ex) {
            mostrarError("Error de lectura", "No se pudo leer el archivo de contactos:\n" + ex.getMessage());
        }
    }

    private void accionUpdate() {
        try {
            Contacto actualizado = new Contacto(txtNombre.getText(), txtTelefono.getText());
            int filaSeleccionada = tablaContactos.getSelectedRow();
            String objetivo;
            if (filaSeleccionada >= 0 && nombreSeleccionado != null && !nombreSeleccionado.isBlank()) {
                objetivo = nombreSeleccionado;
            } else {
                nombreSeleccionado = null;
                objetivo = actualizado.getNombre();
            }

            // Si hay una fila actualmente seleccionada en la tabla, se actualiza ese contacto
            // (permitiendo modificar tanto teléfono como nombre). En caso contrario, se busca
            // estrictamente por el nombre escrito en el formulario.
            archivoContactos.actualizar(objetivo, actualizado);
            actualizarTabla(archivoContactos.leerTodos());
            nombreSeleccionado = actualizado.getNombre();
            seleccionarEnTabla(actualizado.getNombre());
            setEstado("Contacto '" + actualizado.getNombre() + "' actualizado correctamente.");
            mostrarInfo("Update", "Contacto actualizado correctamente.");
        } catch (ArchivoCorruptoException ex) {
            manejarArchivoCorrupto(ex);
        } catch (ContactoException ex) {
            mostrarAdvertencia("No se pudo actualizar", ex.getMessage());
        } catch (IOException ex) {
            mostrarError("Error de escritura", "No se pudo actualizar el archivo:\n" + ex.getMessage());
        }
    }

    private void accionDelete() {
        try {
            String nombreObjetivo = txtNombre.getText().trim();
            if (nombreObjetivo.isEmpty() && nombreSeleccionado != null) {
                nombreObjetivo = nombreSeleccionado;
            }
            String nombreValidado = Contacto.validarNombre(nombreObjetivo);

            Optional<Contacto> existente = archivoContactos.buscarPorNombre(nombreValidado);
            if (existente.isEmpty()) {
                mostrarAdvertencia("Delete", "No existe un contacto con el nombre '" + nombreValidado + "'.");
                return;
            }

            if (!confirmarEliminacion(existente.get())) {
                setEstado("Eliminación cancelada.");
                return;
            }

            archivoContactos.eliminar(existente.get().getNombre());
            actualizarTabla(archivoContactos.leerTodos());
            limpiarFormulario();
            setEstado("Contacto '" + existente.get().getNombre() + "' eliminado correctamente.");
            mostrarInfo("Delete", "Contacto eliminado correctamente.");
        } catch (ArchivoCorruptoException ex) {
            manejarArchivoCorrupto(ex);
        } catch (ContactoException ex) {
            mostrarAdvertencia("No se pudo eliminar", ex.getMessage());
        } catch (IOException ex) {
            mostrarError("Error de escritura", "No se pudo eliminar el contacto:\n" + ex.getMessage());
        }
    }

    private void actualizarTabla(List<Contacto> contactos) {
        tablaContactos.clearSelection();
        nombreSeleccionado = null;
        modeloTabla.setRowCount(0);
        for (Contacto c : contactos) {
            modeloTabla.addRow(new Object[]{c.getNombre(), c.getTelefono()});
        }
    }

    private void seleccionarEnTabla(String nombre) {
        String claveObjetivo = Contacto.normalizarNombreClave(nombre);
        for (int i = 0; i < modeloTabla.getRowCount(); i++) {
            String nombreFila = String.valueOf(modeloTabla.getValueAt(i, 0));
            if (Contacto.normalizarNombreClave(nombreFila).equals(claveObjetivo)) {
                tablaContactos.setRowSelectionInterval(i, i);
                tablaContactos.scrollRectToVisible(tablaContactos.getCellRect(i, 0, true));
                return;
            }
        }
    }

    private void limpiarFormulario() {
        txtNombre.setText("");
        txtTelefono.setText("");
        nombreSeleccionado = null;
        tablaContactos.clearSelection();
        txtNombre.requestFocusInWindow();
        setEstado("Formulario limpio.");
    }

    private void manejarArchivoCorrupto(ArchivoCorruptoException ex) {
        setEstado("Archivo corrupto detectado (no se modificó el archivo).");
        mostrarError(
                "Archivo de contactos corrupto",
                ex.getMessage() + "\n\nEl archivo no fue sobrescrito para proteger sus datos. "
                        + "Corrija manualmente el registro dañado en " + archivoContactos.getRutaArchivo().getFileName() + "."
        );
    }

    private void setEstado(String texto) {
        lblEstado.setText(texto);
    }

    protected boolean confirmarEliminacion(Contacto contacto) {
        int respuesta = JOptionPane.showConfirmDialog(
                this,
                "¿Está seguro de eliminar el contacto '" + contacto.getNombre() + "'?",
                "Confirmar eliminación",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );
        return respuesta == JOptionPane.YES_OPTION;
    }

    protected void mostrarInfo(String titulo, String mensaje) {
        JOptionPane.showMessageDialog(this, mensaje, titulo, JOptionPane.INFORMATION_MESSAGE);
    }

    protected void mostrarAdvertencia(String titulo, String mensaje) {
        setEstado(mensaje);
        JOptionPane.showMessageDialog(this, mensaje, titulo, JOptionPane.WARNING_MESSAGE);
    }

    protected void mostrarError(String titulo, String mensaje) {
        JOptionPane.showMessageDialog(this, mensaje, titulo, JOptionPane.ERROR_MESSAGE);
    }

    protected JTextField getTxtNombre() {
        return txtNombre;
    }

    protected JTextField getTxtTelefono() {
        return txtTelefono;
    }

    protected JButton getBtnCreate() {
        return btnCreate;
    }

    protected JButton getBtnRead() {
        return btnRead;
    }

    protected JButton getBtnUpdate() {
        return btnUpdate;
    }

    protected JButton getBtnDelete() {
        return btnDelete;
    }

    protected JTable getTablaContactos() {
        return tablaContactos;
    }

    protected JLabel getLblEstado() {
        return lblEstado;
    }
}
