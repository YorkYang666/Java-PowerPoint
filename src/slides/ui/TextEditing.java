package slides.ui;

import slides.model.MovableSlideElement;
import slides.model.Slide;
import slides.model.TextBox;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.util.function.BiConsumer;

/** 管理画布上的文字输入、样式工具和草稿提交。 */
final class TextEditing {
    private static final int MIN_SIZE = 8;
    private static final int MAX_SIZE = 144;
    private static final Font DEFAULT_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 32);
    private static final Color DEFAULT_COLOR = new Color(0x213347);
    private static final String SIZE_ERROR = "请输入 8 到 144 的整数字号。";
    private static final String EDIT_HINT = "按 Ctrl+Enter 完成，按 Esc 取消";

    private final SlideCanvas canvas;
    private final JLabel status;
    private final BiConsumer<MovableSlideElement, MovableSlideElement> commitChange;
    private final Runnable cancelDrawing;
    private final JComboBox<String> fontFamily = new JComboBox<>(
            GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
    private final JSpinner size = new JSpinner(new SpinnerNumberModel(DEFAULT_FONT.getSize(), MIN_SIZE, MAX_SIZE, 1));
    private final JFormattedTextField sizeField = ((JSpinner.DefaultEditor) size.getEditor()).getTextField();
    // 下拉选项顺序对应 Font 的字形标记值。
    private final JComboBox<String> style = new JComboBox<>(new String[]{"常规", "粗体", "斜体", "粗斜体"});
    private final JButton colorButton = new JButton("文字颜色…");
    private final JPanel colorSample = new JPanel();
    private final Action insertAction = new AbstractAction("文本框") {
        @Override
        public void actionPerformed(ActionEvent event) {
            if (finishEditing()) {
                cancelDrawing.run();
                setPlacing(!placing);
            }
        }
    };

    private boolean placing;
    private Color color = DEFAULT_COLOR;

    TextEditing(SlideCanvas canvas, JRootPane keys, JLabel status,
            BiConsumer<MovableSlideElement, MovableSlideElement> commitChange, Runnable cancelDrawing) {
        this.canvas = canvas;
        this.status = status;
        this.commitChange = commitChange;
        this.cancelDrawing = cancelDrawing;
        setStyleControlsEnabled(false);
        sizeField.setFocusLostBehavior(JFormattedTextField.PERSIST);
        InlineTextEditor.observeText(sizeField, this::applyStyle);
        fontFamily.setPrototypeDisplayValue("Microsoft JhengHei UI");
        fontFamily.addActionListener(event -> {
            fontFamily.setToolTipText((String) fontFamily.getSelectedItem());
            applyStyle();
        });
        style.addActionListener(event -> applyStyle());
        colorButton.addActionListener(event -> chooseColor());
        colorSample.setPreferredSize(new Dimension(14, 14));
        colorSample.setBorder(BorderFactory.createLineBorder(new Color(0xB4BDC8)));
        colorSample.setBackground(color);

        keys.registerKeyboardAction(event -> {
            cancel();
            cancelDrawing.run();
        },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        keys.registerKeyboardAction(event -> finishEditing(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    Action getInsertAction() {
        return insertAction;
    }

    void addStyleControls(JToolBar toolBar) {
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        controls.setOpaque(false);
        JLabel familyLabel = new JLabel("字体");
        familyLabel.setLabelFor(fontFamily);
        controls.add(familyLabel);
        controls.add(fontFamily);
        JLabel sizeLabel = new JLabel("字号");
        sizeLabel.setLabelFor(size);
        controls.add(sizeLabel);
        controls.add(size);
        JLabel styleLabel = new JLabel("字形");
        styleLabel.setLabelFor(style);
        controls.add(styleLabel);
        controls.add(style);
        controls.add(colorButton);
        controls.add(colorSample);
        controls.setMaximumSize(controls.getPreferredSize());
        toolBar.add(controls);
    }

    void slideSelected(Slide slide) {
        setPlacing(false);
        insertAction.setEnabled(slide != null);
    }

    private void setPlacing(boolean active) {
        placing = active;
        canvas.setCursor(Cursor.getPredefinedCursor(active ? Cursor.CROSSHAIR_CURSOR : Cursor.DEFAULT_CURSOR));
        status.setText(active ? "单击页面放置文本框，按 Esc 取消" : "");
    }

    boolean isPlacing() {
        return placing;
    }

    void cancelPlacement() {
        if (placing) {
            setPlacing(false);
        }
    }

    void begin(Point2D point, TextBox original) {
        setPlacing(false);
        canvas.setSelectedElement(original);
        Font font = original == null ? DEFAULT_FONT : original.getFont();
        color = original == null ? DEFAULT_COLOR : original.getColor();
        // 直接同步模型，以保留从其他电脑打开的文稿中保存的字体名。
        fontFamily.getModel().setSelectedItem(font.getName());
        size.setValue(font.getSize());
        sizeField.setValue(font.getSize());
        style.setSelectedIndex(font.getStyle());
        colorSample.setBackground(color);

        InlineTextEditor editor = new InlineTextEditor(point, original, font, color, this::refresh);
        canvas.setTextEditor(editor);
        setStyleControlsEnabled(true);
        refresh();
        SwingUtilities.invokeLater(editor::focusInput);
    }

    /** 提交有效草稿。输入超出页面或字号无效时，保留编辑状态。 */
    boolean finishEditing() {
        InlineTextEditor editor = canvas.getTextEditor();
        if (editor == null) {
            return true;
        }
        editor.finishInput();
        String error = validationError(editor);
        if (error != null) {
            status.setText(error);
            if (readFontSize() < MIN_SIZE) {
                sizeField.requestFocusInWindow();
            } else {
                editor.focusInput();
            }
            return false;
        }

        TextBox original = editor.getOriginal();
        TextBox draft = editor.getDraft();
        if (draft != original) {
            commitChange.accept(original, draft);
        }
        cancel();
        return true;
    }

    private void cancel() {
        canvas.setTextEditor(null);
        setStyleControlsEnabled(false);
        setPlacing(false);
    }

    private void chooseColor() {
        Color selected = JColorChooser.showDialog(canvas, "文字颜色", color);
        if (selected != null) {
            color = selected;
            colorSample.setBackground(color);
            applyStyle();
        }
        canvas.getTextEditor().focusInput();
    }

    private void applyStyle() {
        InlineTextEditor editor = canvas.getTextEditor();
        if (editor == null) {
            return;
        }
        int fontSize = readFontSize();
        if (fontSize >= MIN_SIZE) {
            String family = (String) fontFamily.getSelectedItem();
            editor.setTextStyle(new Font(family, style.getSelectedIndex(), fontSize), color);
        }
        refresh();
    }

    private int readFontSize() {
        try {
            int fontSize = Integer.parseInt(sizeField.getText().strip());
            return fontSize >= MIN_SIZE && fontSize <= MAX_SIZE ? fontSize : 0;
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private String validationError(InlineTextEditor editor) {
        return readFontSize() < MIN_SIZE ? SIZE_ERROR : editor.getValidationError();
    }

    private void refresh() {
        String error = validationError(canvas.getTextEditor());
        status.setText(error == null ? EDIT_HINT : error);
        canvas.revalidate();
        canvas.repaint();
    }

    private void setStyleControlsEnabled(boolean enabled) {
        fontFamily.setEnabled(enabled);
        size.setEnabled(enabled);
        style.setEnabled(enabled);
        colorButton.setEnabled(enabled);
    }
}
