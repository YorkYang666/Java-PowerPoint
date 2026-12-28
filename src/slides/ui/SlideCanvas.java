package slides.ui;

import slides.model.*;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/** 在可用区域中等比显示页面，可用于编辑画布和页面缩略图。 */
@SuppressWarnings("serial")
final class SlideCanvas extends JPanel {
    static final String SELECTED_ELEMENT_PROPERTY = "selectedElement";
    static final String TEXT_EDITOR_PROPERTY = "textEditor";
    private static final Color PAGE_BORDER = new Color(0xCFD7E1);
    private static final Color SELECTION_BORDER = new Color(0x2875BD);
    private static final int HANDLE_SIZE = 7;
    private static final int HANDLE_HIT_RADIUS = 6;

    private final boolean showPageBorder;
    private Slide slide;
    private InlineTextEditor textEditor;
    private MovableSlideElement selectedElement;
    private MovableSlideElement elementPreview;
    private SlideElement drawingPreview;

    SlideCanvas() {
        this(true);
    }

    SlideCanvas(boolean showPageBorder) {
        this.showPageBorder = showPageBorder;
        // 编辑控件由页面视口定位，缩略图只使用绘制部分。
        setLayout(null);
    }

    // 切换显示的页面后，请 Swing 在下一次重绘时刷新画布。
    void setSlide(Slide slide) {
        this.slide = slide;
        setSelectedElement(null);
        drawingPreview = null;
        repaint();
    }

    Slide getSlide() {
        return slide;
    }

    MovableSlideElement getSelectedElement() {
        return selectedElement;
    }

    void setSelectedElement(MovableSlideElement element) {
        if (selectedElement != element || elementPreview != null) {
            MovableSlideElement previous = selectedElement;
            selectedElement = element;
            elementPreview = null;
            firePropertyChange(SELECTED_ELEMENT_PROPERTY, previous, element);
            repaint();
        }
    }

    MovableSlideElement getElementPreview() {
        return elementPreview;
    }

    void setElementPreview(MovableSlideElement element) {
        elementPreview = element;
        repaint();
    }

    ResizeHandle findResizeHandle(Point2D point) {
        SlideViewport viewport = getViewport();
        if (viewport == null || textEditor != null || !(selectedElement instanceof ResizableSlideElement element)) {
            return null;
        }
        Rectangle2D outline = selectionBounds(element, viewport);
        ResizeHandle nearest = null;
        double nearestDistanceSquared = HANDLE_HIT_RADIUS * HANDLE_HIT_RADIUS;
        for (ResizeHandle handle : element.getResizeHandles()) {
            double distanceSquared = handle.centerOf(outline).distanceSq(point);
            if (distanceSquared <= nearestDistanceSquared) {
                nearest = handle;
                nearestDistanceSquared = distanceSquared;
            }
        }
        return nearest;
    }

    void setDrawingPreview(SlideElement element) {
        drawingPreview = element;
        repaint();
    }

    InlineTextEditor getTextEditor() {
        return textEditor;
    }

    void setTextEditor(InlineTextEditor editor) {
        InlineTextEditor previous = textEditor;
        if (textEditor != null) {
            remove(textEditor);
        }
        textEditor = editor;
        if (textEditor != null) {
            add(textEditor);
        }
        firePropertyChange(TEXT_EDITOR_PROPERTY, previous, editor);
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
        paintPage(graphics, viewport, visibleElements());

        // 边框在组件坐标下绘制，使其宽度不随页面缩放。
        Graphics2D borderGraphics = (Graphics2D) graphics.create();
        try {
            if (showPageBorder) {
                borderGraphics.setColor(PAGE_BORDER);
                borderGraphics.draw(pageBounds);
            }
            if (selectedElement != null && textEditor == null) {
                paintSelection(borderGraphics, viewport);
            }
        } finally {
            borderGraphics.dispose();
        }
    }

    /** 编辑预览只影响本次绘制，文稿里的元素顺序保持不变。 */
    private List<SlideElement> visibleElements() {
        List<SlideElement> elements = slide.getElements();
        if (textEditor == null && elementPreview == null && drawingPreview == null) {
            return elements;
        }
        List<SlideElement> visible = new ArrayList<>(elements.size() + 1);
        for (SlideElement element : elements) {
            // 正在编辑的文字由输入控件显示，避免将原内容重复绘制。
            if (textEditor == null || element != textEditor.getOriginal()) {
                visible.add(element == selectedElement && elementPreview != null ? elementPreview : element);
            }
        }
        if (drawingPreview != null) {
            visible.add(drawingPreview);
        }
        return visible;
    }

    /** 绘制白色页面和指定元素，供编辑画布、缩略图、放映和导出共用。 */
    static void paintPage(Graphics graphics, SlideViewport viewport, List<SlideElement> elements) {
        Graphics2D pageGraphics = (Graphics2D) graphics.create();
        try {
            Rectangle2D pageBounds = viewport.getComponentBounds();
            pageGraphics.setColor(Color.WHITE);
            pageGraphics.fill(pageBounds);
            // 先在目标坐标里裁剪，再转换到页面的逻辑坐标绘制元素。
            pageGraphics.clip(pageBounds);
            pageGraphics.transform(viewport.toComponentTransform());
            pageGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            pageGraphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (SlideElement element : elements) {
                paintElement(pageGraphics, element);
            }
        } finally {
            pageGraphics.dispose();
        }
    }

    private static void paintElement(Graphics2D pageGraphics, SlideElement element) {
        // 每个元素使用独立的绘图上下文，避免颜色和变换影响后续元素。
        Graphics2D elementGraphics = (Graphics2D) pageGraphics.create();
        try {
            element.paint(elementGraphics);
        } finally {
            elementGraphics.dispose();
        }
    }

    /** 选中边框使用组件坐标，在不同缩放比例下保持同样的线宽。 */
    private void paintSelection(Graphics2D graphics, SlideViewport viewport) {
        MovableSlideElement visibleElement = elementPreview == null ? selectedElement : elementPreview;
        Rectangle2D outline = selectionBounds(visibleElement, viewport);
        graphics.setColor(SELECTION_BORDER);
        graphics.draw(outline);
        if (visibleElement instanceof ResizableSlideElement element) {
            for (ResizeHandle handle : element.getResizeHandles()) {
                Point2D center = handle.centerOf(outline);
                Rectangle2D square = new Rectangle2D.Double(center.getX() - HANDLE_SIZE / 2.0,
                        center.getY() - HANDLE_SIZE / 2.0, HANDLE_SIZE, HANDLE_SIZE);
                graphics.setColor(Color.WHITE);
                graphics.fill(square);
                graphics.setColor(SELECTION_BORDER);
                graphics.draw(square);
            }
        }
    }

    private Rectangle2D selectionBounds(MovableSlideElement element, SlideViewport viewport) {
        Rectangle2D bounds = viewport.toComponentTransform()
                .createTransformedShape(element.getBounds()).getBounds2D();
        double gap = 2;
        return new Rectangle2D.Double(bounds.getX() - gap, bounds.getY() - gap,
                bounds.getWidth() + 2 * gap, bounds.getHeight() + 2 * gap);
    }
}
