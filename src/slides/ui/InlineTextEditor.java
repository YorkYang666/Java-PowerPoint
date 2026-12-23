package slides.ui;

import slides.model.Slide;
import slides.model.TextBox;

import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.text.Element;
import javax.swing.text.JTextComponent;
import javax.swing.text.View;
import javax.swing.text.WrappedPlainView;
import java.awt.Color;
import java.awt.Font;
import java.awt.Insets;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/** 叠放在白色页面上的文字输入控件，提交前只修改草稿。 */
@SuppressWarnings("serial")
final class InlineTextEditor extends JScrollPane {
    private static final int DEFAULT_WIDTH = 520;
    private static final int MIN_WIDTH = 184;
    private static final Color OUTLINE = new Color(0x3979BA);

    private final JTextArea input = new JTextArea();
    private final TextBox original;
    private final Point2D.Double origin;
    private final double width;
    private final Runnable onChange;
    private Font font;
    private Color color;
    private TextBox draft;
    private String validationError;

    InlineTextEditor(Point2D point, TextBox original, Font font, Color color, Runnable onChange) {
        this.original = original;
        this.font = font;
        this.color = color;
        this.onChange = onChange;
        if (original == null) {
            double x = Math.min(point.getX(), Slide.WIDTH - MIN_WIDTH);
            origin = new Point2D.Double(x, point.getY());
            width = Slide.WIDTH - x;
        } else {
            Rectangle2D bounds = original.getBounds();
            origin = new Point2D.Double(bounds.getX(), bounds.getY());
            width = original.getWidth();
            input.setText(original.getText());
        }

        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setUI(new BasicTextAreaUI() {
            @Override
            public View create(Element element) {
                return new WrappedPlainView(element, true) {
                    @Override
                    protected int calculateBreakPosition(int start, int limit) {
                        int end = draft == null ? -1 : draft.lineEnd(start, limit);
                        return end < 0 ? super.calculateBreakPosition(start, limit) : end;
                    }
                };
            }
        });
        input.setTabSize(4);
        input.setOpaque(false);
        input.setForeground(color);
        input.setCaretColor(color);
        input.getAccessibleContext().setAccessibleName("幻灯片文字");
        setViewportView(input);
        getViewport().setOpaque(false);
        setOpaque(false);
        setBorder(BorderFactory.createLineBorder(OUTLINE));
        setHorizontalScrollBarPolicy(HORIZONTAL_SCROLLBAR_NEVER);
        updateDraft();
        observeText(input, this::draftChanged);
    }

    TextBox getOriginal() {
        return original;
    }

    TextBox getDraft() {
        return draft;
    }

    String getValidationError() {
        return validationError;
    }

    void focusInput() {
        if (input.isShowing()) {
            input.requestFocusInWindow();
        }
    }

    @Override
    public void removeNotify() {
        // 编辑控件移出画布时，立即停掉光标闪烁。
        input.getCaret().setVisible(false);
        super.removeNotify();
    }

    void finishInput() {
        // 将输入法中正在组合的文字交给文本区，再读取草稿。
        if (input.getInputContext() != null) {
            input.getInputContext().endComposition();
        }
    }

    void setTextStyle(Font font, Color color) {
        if (!this.font.equals(font) || !this.color.equals(color)) {
            this.font = font;
            this.color = color;
            input.setForeground(color);
            input.setCaretColor(color);
            updateDraft();
        }
    }

    private void draftChanged() {
        updateDraft();
        onChange.run();
    }

    private void updateDraft() {
        String text = input.getText();
        validationError = null;
        draft = null;
        if (text.isBlank()) {
            return;
        }
        if (original != null && text.equals(original.getText())
                && font.equals(original.getFont()) && color.equals(original.getColor())) {
            draft = original;
            return;
        }
        try {
            draft = original == null ? TextBox.fitToPage(origin, width, text, font, color)
                    : original.withText(text, font, color);
        } catch (IllegalArgumentException exception) {
            validationError = exception.getMessage();
        }
    }

    /** 用页面视口定位输入框，缩放时保留草稿中的逻辑位置和字号。 */
    void layoutIn(SlideViewport viewport) {
        if (viewport == null) {
            setBounds(0, 0, 0, 0);
            return;
        }

        double scale = viewport.scale();
        input.setFont(font.deriveFont((float) (font.getSize2D() * scale)));
        int padding = Math.max(1, (int) Math.round(TextBox.PADDING * scale) - 1);
        Insets margin = new Insets(padding, padding, padding, padding);
        if (!margin.equals(input.getMargin())) {
            input.setMargin(margin);
        }

        Rectangle2D bounds = draft == null ? null : draft.getBounds();
        double height = font.getSize2D() * 1.35 + 2 * TextBox.PADDING;
        double layoutWidth = original == null ? Math.min(DEFAULT_WIDTH, width) : width;
        double x = origin.getX();
        if (bounds != null) {
            height = bounds.getHeight();
            // 自动宽度的编辑区从默认尺寸起随内容展开。
            layoutWidth = draft.hasFixedWidth() ? draft.getWidth()
                    : Math.min(draft.getWidth(), Math.max(DEFAULT_WIDTH, bounds.getWidth() + TextBox.PADDING));
            x = bounds.getX();
        } else if (validationError != null) {
            // 整页仍放不下时，尽量腾出编辑空间并通过滚动查看完整草稿。
            height = Slide.HEIGHT;
            if (original == null || !original.hasFixedWidth()) {
                layoutWidth = Slide.WIDTH;
                x = 0;
            }
        }
        double y = bounds == null ? Math.min(origin.getY(), Slide.HEIGHT - height) : bounds.getY();
        int left = (int) Math.round(viewport.x() + x * scale);
        int top = (int) Math.round(viewport.y() + y * scale);
        // 已移动到右侧的文本框仍从原位置打开，编辑区域限制在白色页面内。
        int right = (int) Math.round(viewport.x() + Math.min(x + layoutWidth, Slide.WIDTH) * scale);
        int editorWidth = Math.max(1, right - left);
        int pageTop = (int) Math.round(viewport.y());
        int pageBottom = (int) Math.round(viewport.getComponentBounds().getMaxY());
        // 单纯重新打开已放置的文本框时，保留它的左上角位置。
        int availableHeight = Math.max(1, pageBottom - (draft != null && draft == original ? top : pageTop));
        // 先按无滚动条的宽度测量，避免滚动条占宽后额外换行。
        int inputHeight = validationError == null ? measureInputHeight(editorWidth) : availableHeight;
        int scrollPolicy = validationError != null || inputHeight > availableHeight
                ? VERTICAL_SCROLLBAR_AS_NEEDED : VERTICAL_SCROLLBAR_NEVER;
        if (getVerticalScrollBarPolicy() != scrollPolicy) {
            setVerticalScrollBarPolicy(scrollPolicy);
        }
        int editorHeight = Math.max(1, Math.min(availableHeight, Math.max((int) Math.ceil(height * scale), inputHeight)));
        setBounds(left, Math.min(top, pageBottom - editorHeight), editorWidth, editorHeight);
    }

    private int measureInputHeight(int editorWidth) {
        Insets inputInsets = input.getInsets();
        Insets frameInsets = getInsets();
        int contentWidth = editorWidth - frameInsets.left - frameInsets.right
                - inputInsets.left - inputInsets.right;
        View rootView = input.getUI().getRootView(input);
        rootView.setSize(Math.max(1, contentWidth), Integer.MAX_VALUE);
        return (int) Math.ceil(rootView.getPreferredSpan(View.Y_AXIS))
                + frameInsets.top + frameInsets.bottom + inputInsets.top + inputInsets.bottom;
    }

    static void observeText(JTextComponent input, Runnable changed) {
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                changed.run();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                changed.run();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                changed.run();
            }
        });
    }
}
