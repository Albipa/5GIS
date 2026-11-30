package signalplanner;

import javax.swing.SwingUtilities;

/** Entry point: starts the main window. */
public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
