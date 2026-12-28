package slides.ui;

import slides.model.Presentation;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.GraphicsDevice;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** 在独立的全屏窗口中按原比例放映文稿，页码和编辑窗口各自管理。 */
@SuppressWarnings("serial")
final class SlideShowWindow extends JFrame {
    private final JFrame editor;
    private final GraphicsDevice screen;
    private final Presentation presentation;
    private final SlideCanvas canvas = new SlideCanvas(false);
    private int pageIndex;
    private boolean active;

    SlideShowWindow(JFrame editor, Presentation presentation, int startPage) {
        super("幻灯片放映", editor.getGraphicsConfiguration());
        this.editor = editor;
        this.screen = getGraphicsConfiguration().getDevice();
        this.presentation = presentation;

        setUndecorated(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        canvas.setBackground(Color.BLACK);
        canvas.setFocusable(true);
        canvas.enableInputMethods(false);
        setContentPane(canvas);
        showPage(startPage);

        bindKeys(() -> showPage(pageIndex - 1), KeyEvent.VK_LEFT, KeyEvent.VK_UP, KeyEvent.VK_PAGE_UP);
        bindKeys(() -> showPage(pageIndex + 1), KeyEvent.VK_RIGHT, KeyEvent.VK_DOWN,
                KeyEvent.VK_PAGE_DOWN, KeyEvent.VK_SPACE);
        bindKeys(() -> showPage(0), KeyEvent.VK_HOME);
        bindKeys(() -> showPage(presentation.getSlideCount() - 1), KeyEvent.VK_END);
        bindKeys(this::dispose, KeyEvent.VK_ESCAPE);
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) {
                    showPage(pageIndex + 1);
                }
            }
        });
    }

    void showFullScreen() {
        // 在编辑器所在显示器放映，关闭放映窗口后恢复编辑。
        active = true;
        editor.setEnabled(false);
        boolean shown = false;
        try {
            screen.setFullScreenWindow(this);
            canvas.requestFocusInWindow();
            shown = true;
        } finally {
            if (!shown) {
                dispose();
            }
        }
    }

    @Override
    public void dispose() {
        boolean restoreEditor = active;
        active = false;
        try {
            if (screen.getFullScreenWindow() == this) {
                screen.setFullScreenWindow(null);
            }
        } finally {
            super.dispose();
            if (restoreEditor && editor.isDisplayable()) {
                editor.setEnabled(true);
                editor.toFront();
            }
        }
    }

    private void showPage(int index) {
        // 在首尾页停住，避免多按一次时跳回或结束放映。
        int nextPage = Math.max(0, Math.min(index, presentation.getSlideCount() - 1));
        if (canvas.getSlide() == null || nextPage != pageIndex) {
            pageIndex = nextPage;
            canvas.setSlide(presentation.getSlide(pageIndex));
        }
    }

    private void bindKeys(Runnable command, int... keys) {
        for (int key : keys) {
            getRootPane().registerKeyboardAction(event -> command.run(),
                    KeyStroke.getKeyStroke(key, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        }
    }
}
