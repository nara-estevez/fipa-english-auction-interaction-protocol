import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

final class AuctionWindow extends JFrame {
    private final DefaultTableModel model;
    private final List<String> books = new ArrayList<>();

    AuctionWindow(String title, Component controls, Runnable onClose, String... columns) {
        super(title);

        // tabla de subastas no editable
        model = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(controls, BorderLayout.NORTH);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                // cerrar ventana y terminar agente
                onClose.run();
            }
        });

        setSize(780, 360);
        setLocationByPlatform(true);
    }

    // actualizar la tabla de subastas
    void updateAuction(String book, Object... values) {
        int row = books.indexOf(book);
        
        if (row < 0) {
            books.add(book);
            model.addRow(values);
            return;
        }

        for (int column = 0; column < values.length; column++) {
            model.setValueAt(values[column], row, column);
        }
    }
}
