package slides.model;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.*;
import java.util.List;
import java.util.Objects;

/** 使用页面坐标保存几何图形和样式。 */
public final class ShapeElement implements ResizableSlideElement {
    public static final int MIN_LINE_WIDTH = 1;
    public static final int MAX_LINE_WIDTH = 20;
    public static final int DEFAULT_LINE_WIDTH = 2;

    public enum Kind {
        RECTANGLE, ELLIPSE, CIRCLE, LINE, ROUNDED_RECTANGLE, PARALLELOGRAM
    }

    public enum LineStyle {
        SOLID("实线"), DASHED("虚线"), DOTTED("点线");

        private final String label;

        LineStyle(String label) {
            this.label = label;
        }

        private BasicStroke createStroke(int width) {
            // 虚线和点线的间距随线宽变化，粗线也能保留可见的间隔。
            return switch (this) {
                case SOLID -> new BasicStroke(width);
                case DASHED -> new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                        10, new float[]{4f * width, 2.5f * width}, 0);
                case DOTTED -> new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                        10, new float[]{0.5f * width, 2.5f * width}, 0);
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final Kind kind;
    private final double startX;
    private final double startY;
    private final double endX;
    private final double endY;
    private final Shape geometry;
    private final Color fill;
    private final Color outline;
    private final LineStyle lineStyle;
    private final BasicStroke stroke;

    ShapeElement(Kind kind, double startX, double startY, double endX, double endY,
            Color fill, Color outline, LineStyle lineStyle, int lineWidth) {
        if (lineWidth < MIN_LINE_WIDTH || lineWidth > MAX_LINE_WIDTH) {
            throw new IllegalArgumentException("图形线宽超出范围。");
        }
        this.kind = kind;
        this.startX = startX;
        this.startY = startY;
        this.endX = endX;
        this.endY = endY;
        this.fill = kind == Kind.LINE ? null : fill;
        this.outline = outline;
        this.lineStyle = lineStyle;
        stroke = lineStyle.createStroke(lineWidth);
        geometry = createGeometry();
    }

    public Kind getKind() {
        return kind;
    }

    Point2D getStart() {
        return new Point2D.Double(startX, startY);
    }

    Point2D getEnd() {
        return new Point2D.Double(endX, endY);
    }

    public Color getFill() {
        return fill;
    }

    public Color getOutline() {
        return outline;
    }

    public LineStyle getLineStyle() {
        return lineStyle;
    }

    public int getLineWidth() {
        return (int) stroke.getLineWidth();
    }

    public ShapeElement withStyle(Color fill, Color outline, LineStyle style) {
        return withStyle(fill, outline, style, getLineWidth());
    }

    /** 修改填充和描边样式时保留图形的形状和原有端点。 */
    public ShapeElement withStyle(Color fill, Color outline, LineStyle style, int lineWidth) {
        Color nextFill = kind == Kind.LINE ? null : fill;
        if (Objects.equals(this.fill, nextFill) && this.outline.equals(outline)
                && lineStyle == style && getLineWidth() == lineWidth) {
            return this;
        }
        return new ShapeElement(kind, startX, startY, endX, endY, nextFill, outline, style, lineWidth);
    }

    /** 根据两个拖拽端点创建图形，范围为空时返回 null。 */
    public static ShapeElement fromDrag(Kind kind, Point2D start, Point2D end, Color fill, Color outline) {
        return fromDrag(kind, start, end, fill, outline, LineStyle.SOLID);
    }

    public static ShapeElement fromDrag(Kind kind, Point2D start, Point2D end,
            Color fill, Color outline, LineStyle lineStyle) {
        return fromDrag(kind, start, end, fill, outline, lineStyle, DEFAULT_LINE_WIDTH);
    }

    public static ShapeElement fromDrag(Kind kind, Point2D start, Point2D end,
            Color fill, Color outline, LineStyle lineStyle, int lineWidth) {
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
        return new ShapeElement(kind, startX, startY, endX, endY, fill, outline, lineStyle, lineWidth);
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
            case ROUNDED_RECTANGLE -> {
                // 圆角直径随短边缩放，横向或纵向拉伸时仍保持圆弧。
                double arc = Math.min(width, height) / 3;
                yield new RoundRectangle2D.Double(x, y, width, height, arc, arc);
            }
            case PARALLELOGRAM -> createParallelogram(x, y, width, height);
        };
    }

    private static Shape createParallelogram(double x, double y, double width, double height) {
        // 短边限制倾斜量，缩成窄图形时仍为上下边留出空间。
        double skew = Math.min(width / 4, height / 2);
        Path2D polygon = new Path2D.Double();
        polygon.moveTo(x + skew, y);
        polygon.lineTo(x + width, y);
        polygon.lineTo(x + width - skew, y + height);
        polygon.lineTo(x, y + height);
        polygon.closePath();
        return polygon;
    }

    @Override
    public Rectangle2D getBounds() {
        return geometry.getBounds2D();
    }

    @Override
    public boolean hitTest(Point2D point) {
        return hitTest(point, 0);
    }

    /** 直线按点到线段的距离命中，封闭图形也接受点击其实际边框。 */
    @Override
    public boolean hitTest(Point2D point, double tolerance) {
        if (geometry instanceof Line2D line) {
            return line.ptSegDist(point) <= Math.max(tolerance, stroke.getLineWidth() / 2);
        }
        return geometry.contains(point) || stroke.createStrokedShape(geometry).contains(point);
    }

    /** 移动只平移端点，保留形状、方向和颜色。 */
    @Override
    public ShapeElement movedTo(double x, double y) {
        Rectangle2D bounds = getBounds();
        double dx = x - bounds.getX();
        double dy = y - bounds.getY();
        return new ShapeElement(kind, startX + dx, startY + dy, endX + dx, endY + dy,
                fill, outline, lineStyle, getLineWidth());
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
        Rectangle2D bounds = kind == Kind.CIRCLE ? handle.preserveAspectRatio(getBounds(), target) : target;
        return new ShapeElement(kind, bounds.getMinX(), bounds.getMinY(),
                bounds.getMaxX(), bounds.getMaxY(), fill, outline, lineStyle, getLineWidth());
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
        return first ? new ShapeElement(kind, x, y, endX, endY, fill, outline, lineStyle, getLineWidth())
                : new ShapeElement(kind, startX, startY, x, y, fill, outline, lineStyle, getLineWidth());
    }

    @Override
    public void paint(Graphics2D graphics) {
        if (fill != null) {
            graphics.setColor(fill);
            graphics.fill(geometry);
        }
        graphics.setColor(outline);
        graphics.setStroke(stroke);
        graphics.draw(geometry);
    }
}
