package slides.model;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** 使用页面坐标保存几何图形和样式。 */
public final class ShapeElement implements ResizableSlideElement {
    public enum Kind {
        RECTANGLE, ELLIPSE, CIRCLE, LINE
    }

    private static final BasicStroke STROKE = new BasicStroke(2);

    private final Kind kind;
    private final double startX;
    private final double startY;
    private final double endX;
    private final double endY;
    private final Shape geometry;
    private final Color fill;
    private final Color outline;

    private ShapeElement(Kind kind, double startX, double startY, double endX, double endY,
            Color fill, Color outline) {
        this.kind = kind;
        this.startX = startX;
        this.startY = startY;
        this.endX = endX;
        this.endY = endY;
        this.fill = kind == Kind.LINE ? null : fill;
        this.outline = outline;
        geometry = createGeometry();
    }

    /** 根据两个拖拽端点创建图形，范围为空时返回 null。 */
    public static ShapeElement fromDrag(Kind kind, Point2D start, Point2D end, Color fill, Color outline) {
        double startX = start.getX();
        double startY = start.getY();
        double endX = end.getX();
        double endY = end.getY();
        double dx = endX - startX;
        double dy = endY - startY;
        boolean empty = kind == Kind.LINE ? dx == 0 && dy == 0 : dx == 0 || dy == 0;
        if (empty) {
            return null;
        }
        if (kind == Kind.CIRCLE) {
            // 取拖拽范围的短边做直径，让圆留在矩形范围内并保留拖拽方向。
            double diameter = Math.min(Math.abs(dx), Math.abs(dy));
            endX = startX + Math.copySign(diameter, dx);
            endY = startY + Math.copySign(diameter, dy);
        }
        return new ShapeElement(kind, startX, startY, endX, endY, fill, outline);
    }

    private Shape createGeometry() {
        // 有面积的图形用规范化的左上角和宽高，直线保留端点方向。
        double x = Math.min(startX, endX);
        double y = Math.min(startY, endY);
        double width = Math.abs(endX - startX);
        double height = Math.abs(endY - startY);
        return switch (kind) {
            case RECTANGLE -> new Rectangle2D.Double(x, y, width, height);
            case ELLIPSE, CIRCLE -> new Ellipse2D.Double(x, y, width, height);
            case LINE -> new Line2D.Double(startX, startY, endX, endY);
        };
    }

    @Override
    public Rectangle2D getBounds() {
        return geometry.getBounds2D();
    }

    @Override
    public boolean hitTest(Point2D point) {
        return hitTest(point, 0);
    }

    /** 直线按点到有限线段的距离命中，避免整块边界矩形都能点中。 */
    @Override
    public boolean hitTest(Point2D point, double tolerance) {
        if (geometry instanceof Line2D line) {
            return line.ptSegDist(point) <= Math.max(tolerance, STROKE.getLineWidth() / 2);
        }
        return geometry.contains(point);
    }

    /** 移动只平移端点，保留形状、方向和颜色。 */
    @Override
    public ShapeElement movedTo(double x, double y) {
        Rectangle2D bounds = getBounds();
        double dx = x - bounds.getX();
        double dy = y - bounds.getY();
        return new ShapeElement(kind, startX + dx, startY + dy, endX + dx, endY + dy, fill, outline);
    }

    @Override
    public List<ResizeHandle> getResizeHandles() {
        if (kind != Kind.LINE) {
            return ResizeHandle.all();
        }
        if (startX == endX) {
            return List.of(ResizeHandle.TOP, ResizeHandle.BOTTOM);
        }
        if (startY == endY) {
            return List.of(ResizeHandle.LEFT, ResizeHandle.RIGHT);
        }
        return (endX > startX) == (endY > startY)
                ? List.of(ResizeHandle.TOP_LEFT, ResizeHandle.BOTTOM_RIGHT)
                : List.of(ResizeHandle.TOP_RIGHT, ResizeHandle.BOTTOM_LEFT);
    }

    @Override
    public ShapeElement resizedTo(Rectangle2D target, ResizeHandle handle) {
        if (kind == Kind.LINE) {
            Point2D current = handle.centerOf(getBounds());
            Point2D requested = handle.centerOf(target);
            return moveEndpoint(handle, requested.getX() - current.getX(), requested.getY() - current.getY());
        }
        Rectangle2D bounds = kind == Kind.CIRCLE ? circleBounds(target, handle) : target;
        return new ShapeElement(kind, bounds.getMinX(), bounds.getMinY(),
                bounds.getMaxX(), bounds.getMaxY(), fill, outline);
    }

    @Override
    public ResizableSlideElement resizedBy(ResizeHandle handle, double dx, double dy) {
        return kind == Kind.LINE ? moveEndpoint(handle, dx, dy)
                : ResizableSlideElement.super.resizedBy(handle, dx, dy);
    }

    private ShapeElement moveEndpoint(ResizeHandle handle, double dx, double dy) {
        Point2D center = handle.centerOf(getBounds());
        boolean first = center.distanceSq(startX, startY) <= center.distanceSq(endX, endY);
        double x = Math.max(0, Math.min(Slide.WIDTH, (first ? startX : endX) + dx));
        double y = Math.max(0, Math.min(Slide.HEIGHT, (first ? startY : endY) + dy));
        if (x == (first ? startX : endX) && y == (first ? startY : endY)) {
            return this;
        }
        if (x == (first ? endX : startX) && y == (first ? endY : startY)) {
            return null;
        }
        return first ? new ShapeElement(kind, x, y, endX, endY, fill, outline)
                : new ShapeElement(kind, startX, startY, x, y, fill, outline);
    }

    /** 侧边以对边中点为基准，角点以对角为基准，圆的两轴始终等长。 */
    private Rectangle2D circleBounds(Rectangle2D target, ResizeHandle handle) {
        Rectangle2D original = getBounds();
        int horizontal = handle.horizontalDirection();
        int vertical = handle.verticalDirection();
        double anchorX = original.getCenterX() - horizontal * original.getWidth() / 2;
        double anchorY = original.getCenterY() - vertical * original.getHeight() / 2;
        double diameter = horizontal == 0 ? target.getHeight()
                : vertical == 0 ? target.getWidth() : (target.getWidth() + target.getHeight()) / 2;
        diameter = Math.min(diameter, Math.min(availableSize(anchorX, horizontal, Slide.WIDTH),
                availableSize(anchorY, vertical, Slide.HEIGHT)));
        double x = anchorX - (1 - horizontal) * diameter / 2;
        double y = anchorY - (1 - vertical) * diameter / 2;
        return new Rectangle2D.Double(x, y, diameter, diameter);
    }

    private double availableSize(double anchor, int direction, double pageSize) {
        return switch (direction) {
            case -1 -> anchor;
            case 1 -> pageSize - anchor;
            default -> 2 * Math.min(anchor, pageSize - anchor);
        };
    }

    @Override
    public void paint(Graphics2D graphics) {
        if (fill != null) {
            graphics.setColor(fill);
            graphics.fill(geometry);
        }
        graphics.setColor(outline);
        graphics.setStroke(STROKE);
        graphics.draw(geometry);
    }
}
