package mx.parchis;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.JOptionPane;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        try {
            Database database = new Database();
            SwingUtilities.invokeLater(() -> new MainWindow(database).setVisible(true));
        } catch (Exception ex) {
            ex.printStackTrace();
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null,
                    "PARCHÍS no pudo iniciar la base de datos SQLite.\n"
                            + ex.getMessage() + "\n\nRevisa que el archivo y la carpeta del programa tengan permiso de escritura.",
                    "Error al iniciar",
                    JOptionPane.ERROR_MESSAGE));
        }
    }
}
