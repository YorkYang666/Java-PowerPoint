import slides.ui.EditorFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

/** 幻灯片编辑器的启动入口。 */
public final class App {
    private App() {
    }

    public static void main(String[] args) {
        // 在 Swing 事件分派线程上设置界面外观、创建窗口。
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException exception) {
                // Swing 的默认外观仍可用于启动编辑器。
            }
            new EditorFrame().setVisible(true);
        });
    }
}
