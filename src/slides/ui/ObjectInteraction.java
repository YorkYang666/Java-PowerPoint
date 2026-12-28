package slides.ui;

import slides.model.*;

import javax.swing.SwingUtilities;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.function.BiConsumer;

/** 处理主画布上的对象选取、移动、缩放和删除。 */
final class ObjectInteraction extends MouseAdapter {
    static final int DRAG_THRESHOLD = 4;
    private static final double HIT_TOLERANCE = 5;

    private final SlideCanvas canvas;
    private final TextEditing textEditing;
    private final ShapeDrawing shapeDrawing;
    private final BiConsumer<MovableSlideElement, MovableSlideElement> commitChange;
    private Drag drag;
    private boolean dragStarted;
    private boolean drawingGesture;

    ObjectInteraction(SlideCanvas canvas, TextEditing textEditing, ShapeDrawing shapeDrawing,
            BiConsumer<MovableSlideElement, MovableSlideElement> commitChange) {
        this.canvas = canvas;
        this.textEditing = textEditing;
        this.shapeDrawing = shapeDrawing;
        this.commitChange = commitChange;
    }

    /** 删除当前选中的对象，文字输入时由编辑控件处理 Delete。 */
    void deleteSelected() {
        MovableSlideElement selected = canvas.getSelectedElement();
        if (selected == null || canvas.getTextEditor() != null || textEditing.isPlacing()) {
            return;
        }
        drag = null;
        commitChange.accept(selected, null);
        canvas.setCursor(Cursor.getDefaultCursor());
    }

    void cancelDrag() {
        drag = null;
        canvas.setElementPreview(null);
        canvas.setCursor(Cursor.getDefaultCursor());
    }

    @Override
    public void mousePressed(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }
        // 从缩略图回到画布后，Delete 对应画布上选中的对象。
        canvas.requestFocusInWindow();
        drag = null;
        dragStarted = false;
        drawingGesture = shapeDrawing.isActive();
        if (drawingGesture) {
            shapeDrawing.startAt(event.getPoint());
            return;
        }
        if (textEditing.isPlacing() || !textEditing.finishEditing()) {
            return;
        }

        Point componentPoint = event.getPoint();
        ResizeHandle handle = canvas.findResizeHandle(componentPoint);
        if (handle != null && canvas.getSelectedElement() instanceof ResizableSlideElement selected) {
            // 手柄可略伸出白色页面，仍使用当前视口计算拖动量。
            drag = new Drag(selected, componentPoint, canvas.getViewport().toSlidePoint(componentPoint), handle);
            return;
        }

        Point2D pagePoint = canvas.getPagePoint(componentPoint);
        MovableSlideElement selected = findObject(pagePoint);
        canvas.setSelectedElement(selected);
        if (selected != null) {
            drag = new Drag(selected, componentPoint, pagePoint, null);
        }
    }

    @Override
    public void mouseMoved(MouseEvent event) {
        if (shapeDrawing.isActive() || textEditing.isPlacing()) {
            return;
        }
        ResizeHandle handle = canvas.findResizeHandle(event.getPoint());
        int cursor = handle == null ? Cursor.DEFAULT_CURSOR : switch (handle) {
            case LEFT, RIGHT -> Cursor.E_RESIZE_CURSOR;
            case TOP, BOTTOM -> Cursor.N_RESIZE_CURSOR;
            case TOP_LEFT, BOTTOM_RIGHT -> Cursor.NW_RESIZE_CURSOR;
            case TOP_RIGHT, BOTTOM_LEFT -> Cursor.NE_RESIZE_CURSOR;
        };
        if (canvas.getCursor().getType() != cursor) {
            canvas.setCursor(Cursor.getPredefinedCursor(cursor));
        }
    }

    @Override
    public void mouseDragged(MouseEvent event) {
        if (drawingGesture) {
            shapeDrawing.previewAt(event.getPoint());
            return;
        }
        if (drag == null || canvas.getSelectedElement() != drag.original()) {
            return;
        }
        if (!dragStarted && drag.pressedAt().distanceSq(event.getPoint()) < DRAG_THRESHOLD * DRAG_THRESHOLD) {
            return;
        }

        dragStarted = true;
        // 拖动时只替换画布中的绘制对象，文稿和缩略图继续显示原位置。
        MovableSlideElement preview = adjustedAt(event.getPoint());
        if (preview != null) {
            canvas.setElementPreview(preview);
        }
    }

    @Override
    public void mouseReleased(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }
        if (drawingGesture) {
            shapeDrawing.finishAt(event.getPoint());
            return;
        }
        if (dragStarted && drag != null && canvas.getSelectedElement() == drag.original()) {
            MovableSlideElement adjusted = adjustedAt(event.getPoint());
            if (adjusted == null) {
                // 拖到无法排下的宽度时，保留最后一次可用的预览。
                adjusted = canvas.getElementPreview();
                if (adjusted == null) {
                    adjusted = drag.original();
                }
            }
            if (adjusted != drag.original()) {
                commitChange.accept(drag.original(), adjusted);
            } else {
                canvas.setSelectedElement(adjusted);
            }
        }
        drag = null;
        mouseMoved(event);
    }

    @Override
    public void mouseClicked(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event) || drawingGesture || dragStarted
                || !textEditing.finishEditing()) {
            return;
        }

        Point2D point = canvas.getPagePoint(event.getPoint());
        if (textEditing.isPlacing()) {
            if (point != null) {
                textEditing.begin(point, null);
            }
        } else if (event.getClickCount() == 2 && canvas.findResizeHandle(event.getPoint()) == null
                && findObject(point) instanceof TextBox box) {
            textEditing.begin(point, box);
        }
    }

    /** 按绘制顺序倒查，重叠时优先命中最上层对象。 */
    private MovableSlideElement findObject(Point2D point) {
        if (point == null) {
            return null;
        }
        // 将显示像素换算成页面距离，缩放窗口后细线仍有接近的可点范围。
        double tolerance = HIT_TOLERANCE / canvas.getViewport().scale();
        List<SlideElement> elements = canvas.getSlide().getElements();
        for (int index = elements.size() - 1; index >= 0; index--) {
            if (elements.get(index) instanceof MovableSlideElement element && element.hitTest(point, tolerance)) {
                return element;
            }
        }
        return null;
    }

    private MovableSlideElement adjustedAt(Point point) {
        SlideViewport viewport = canvas.getViewport();
        if (viewport == null) {
            return drag.original();
        }
        // 使用相对按下位置的逻辑坐标差，让对象和手柄都保留原抓取偏移。
        Point2D pagePoint = viewport.toSlidePoint(point);
        double dx = pagePoint.getX() - drag.pageStart().getX();
        double dy = pagePoint.getY() - drag.pageStart().getY();
        Rectangle2D bounds = drag.original().getBounds();
        if (drag.handle() != null && drag.original() instanceof ResizableSlideElement element) {
            return element.resizedBy(drag.handle(), dx, dy);
        }

        double x = Math.max(0, Math.min(bounds.getX() + dx, Slide.WIDTH - bounds.getWidth()));
        double y = Math.max(0, Math.min(bounds.getY() + dy, Slide.HEIGHT - bounds.getHeight()));
        if (Point2D.distanceSq(x, y, bounds.getX(), bounds.getY()) < 1e-12) {
            return drag.original();
        }
        return drag.original().movedTo(x, y);
    }

    private record Drag(MovableSlideElement original, Point pressedAt, Point2D pageStart, ResizeHandle handle) {
    }
}
