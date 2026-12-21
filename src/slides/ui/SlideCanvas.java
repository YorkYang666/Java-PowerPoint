package slides.ui;

import slides.model.Slide;
import slides.model.SlideElement;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/** 在可用区域中等比显示页面，可用于编辑画布和页面缩略图。 */
@SuppressWarnings("serial")
final class SlideCanvas extends JPanel {
    private static final Color PAGE_BORDER = new Color(0xCFD7E1);

    private Slide slide;
    private InlineTextEditor textEditor;

    SlideCanvas() {
        // 编辑控件由页面视口定位，缩略图只使用绘制部分。
        setLayout(null);
    }

    // 切换显示的页面后，请 Swing 在下一次重绘时刷新画布。
    void setSlide(Slide slide) {
        this.slide = slide;
        repaint();
    }

    Slide getSlide() {
        return slide;
    }

    InlineTextEditor getTextEditor() {
        return textEditor;
    }

    void setTextEditor(InlineTextEditor editor) {
        if (textEditor != null) {
            remove(textEditor);
        }
        textEditor = editor;
        if (textEditor != null) {
            add(textEditor);
        }
        doLayout();
        revalidate();
        repaint();
    }

    @Override
    public void doLayout() {
        if (textEditor != null) {
            textEditor.layoutIn(getViewport());
        }
    }

    /** 返回点在页面中的逻辑坐标，点击留白或没有显示页面时返回 null。 */
    Point2D.Double getPagePoint(Point2D componentPoint) {
        SlideViewport viewport = getViewport();
        if (viewport == null || !viewport.getComponentBounds().contains(componentPoint)) {
            return null;
        }
        return viewport.toSlidePoint(componentPoint);
    }

    SlideViewport getViewport() {
        // 即时计算尺寸，窗口缩放后鼠标定位与绘制会使用相同的结果。
        return slide == null ? null : SlideViewport.fit(getWidth(), getHeight(), getInsets());
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        SlideViewport viewport = getViewport();
        if (viewport == null) {
            return;
        }

        Rectangle2D pageBounds = viewport.getComponentBounds();
        Graphics2D pageGraphics = (Graphics2D) graphics.create();
        try {
            pageGraphics.setColor(Color.WHITE);
            pageGraphics.fill(pageBounds);
            // 先在组件坐标里裁剪，再转换到页面的逻辑坐标绘制元素。
            pageGraphics.clip(pageBounds);
            pageGraphics.transform(viewport.toComponentTransform());
            pageGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            pageGraphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (SlideElement element : slide.getElements()) {
                // 正在编辑的文字由输入控件显示，避免将原内容重复绘制。
                if (textEditor != null && element == textEditor.getOriginal()) {
                    continue;
                }
                // 每个元素使用独立的绘图上下文，避免颜色和变换影响后续元素。
                Graphics2D elementGraphics = (Graphics2D) pageGraphics.create();
                try {
                    element.paint(elementGraphics);
                } finally {
                    elementGraphics.dispose();
                }
            }
        } finally {
            pageGraphics.dispose();
        }

        // 边框在组件坐标下绘制，使其宽度不随页面缩放。
        Graphics2D borderGraphics = (Graphics2D) graphics.create();
        try {
            borderGraphics.setColor(PAGE_BORDER);
            borderGraphics.draw(pageBounds);
        } finally {
            borderGraphics.dispose();
        }
    }
}
