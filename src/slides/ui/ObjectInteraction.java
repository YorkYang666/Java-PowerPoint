package slides.ui;

import slides.model.MovableSlideElement;
import slides.model.Slide;
import slides.model.SlideElement;
import slides.model.TextBox;

import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** 处理主画布上的对象命中、选取和拖动。 */
final class ObjectInteraction extends MouseAdapter {
    static final int DRAG_THRESHOLD = 4;
    private static final double HIT_TOLERANCE = 5;

    private final SlideCanvas canvas;
    private final TextEditing textEditing;
    private final ShapeDrawing shapeDrawing;
    private final Runnable onCommit;
    private Drag drag;
    private boolean dragStarted;
    private boolean drawingGesture;

    ObjectInteraction(SlideCanvas canvas, TextEditing textEditing, ShapeDrawing shapeDrawing, Runnable onCommit) {
        this.canvas = canvas;
        this.textEditing = textEditing;
        this.shapeDrawing = shapeDrawing;
        this.onCommit = onCommit;
    }

    @Override
    public void mousePressed(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }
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

        Point2D pagePoint = canvas.getPagePoint(event.getPoint());
        MovableSlideElement selected = findObject(pagePoint);
        canvas.setSelectedElement(selected);
        if (selected != null) {
            Rectangle2D bounds = selected.getBounds();
            // 记住鼠标在对象边界内的偏移，拖动时保持原来的抓取点。
            drag = new Drag(selected, event.getPoint(),
                    pagePoint.getX() - bounds.getX(), pagePoint.getY() - bounds.getY());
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
        canvas.setMovePreview(positionAt(event.getPoint()));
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
            MovableSlideElement moved = positionAt(event.getPoint());
            if (moved != drag.original()) {
                canvas.getSlide().replaceElement(drag.original(), moved);
                onCommit.run();
            }
            canvas.setSelectedElement(moved);
        }
        drag = null;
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
        } else if (event.getClickCount() == 2 && findObject(point) instanceof TextBox box) {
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

    private MovableSlideElement positionAt(Point point) {
        SlideViewport viewport = canvas.getViewport();
        if (viewport == null) {
            return drag.original();
        }
        // 允许鼠标移出页面，最后把对象的位置限制在页边。
        Point2D pagePoint = viewport.toSlidePoint(point);
        Rectangle2D bounds = drag.original().getBounds();
        double x = Math.max(0, Math.min(pagePoint.getX() - drag.offsetX(), Slide.WIDTH - bounds.getWidth()));
        double y = Math.max(0, Math.min(pagePoint.getY() - drag.offsetY(), Slide.HEIGHT - bounds.getHeight()));
        if (Point2D.distanceSq(x, y, bounds.getX(), bounds.getY()) < 1e-12) {
            return drag.original();
        }
        return drag.original().movedTo(x, y);
    }

    private record Drag(MovableSlideElement original, Point pressedAt, double offsetX, double offsetY) {
    }
}
