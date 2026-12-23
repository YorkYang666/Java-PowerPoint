package slides.model;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** 描述对象边缘和角点的缩放方向。 */
public enum ResizeHandle {
    LEFT(-1, 0), RIGHT(1, 0), TOP(0, -1), BOTTOM(0, 1),
    TOP_LEFT(-1, -1), TOP_RIGHT(1, -1), BOTTOM_LEFT(-1, 1), BOTTOM_RIGHT(1, 1);

    private static final List<ResizeHandle> ALL = List.of(values());
    private final int horizontal;
    private final int vertical;

    ResizeHandle(int horizontal, int vertical) {
        this.horizontal = horizontal;
        this.vertical = vertical;
    }

    public static List<ResizeHandle> all() {
        return ALL;
    }

    int horizontalDirection() {
        return horizontal;
    }

    int verticalDirection() {
        return vertical;
    }

    /** 在逻辑边界上找出手柄中心。 */
    public Point2D centerOf(Rectangle2D bounds) {
        return new Point2D.Double(bounds.getCenterX() + horizontal * bounds.getWidth() / 2,
                bounds.getCenterY() + vertical * bounds.getHeight() / 2);
    }

    /** 只移动手柄所在的边，保持对边的位置，并将边界限制在页面内。 */
    public Rectangle2D dragBounds(Rectangle2D bounds, double dx, double dy) {
        double left = bounds.getMinX();
        double right = bounds.getMaxX();
        double top = bounds.getMinY();
        double bottom = bounds.getMaxY();
        double minWidth = Math.min(1, bounds.getWidth());
        double minHeight = Math.min(1, bounds.getHeight());
        if (horizontal < 0) {
            left = Math.max(0, Math.min(left + dx, right - minWidth));
        } else if (horizontal > 0) {
            right = Math.min(Slide.WIDTH, Math.max(right + dx, left + minWidth));
        }
        if (vertical < 0) {
            top = Math.max(0, Math.min(top + dy, bottom - minHeight));
        } else if (vertical > 0) {
            bottom = Math.min(Slide.HEIGHT, Math.max(bottom + dy, top + minHeight));
        }
        return new Rectangle2D.Double(left, top, right - left, bottom - top);
    }
}
