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

    /** 沿手柄方向等比缩放，侧边固定对边中点，角点固定对角。 */
    Rectangle2D preserveAspectRatio(Rectangle2D original, Rectangle2D target) {
        Point2D anchor = new Point2D.Double(
                original.getCenterX() - horizontal * original.getWidth() / 2,
                original.getCenterY() - vertical * original.getHeight() / 2);
        double width = original.getWidth();
        double height = original.getHeight();
        double scale;
        if (horizontal == 0) {
            scale = target.getHeight() / height;
        } else if (vertical == 0) {
            scale = target.getWidth() / width;
        } else {
            // 将目标宽高投影到原宽高的方向，让两轴使用同一个比例。
            scale = (target.getWidth() * width + target.getHeight() * height)
                    / (width * width + height * height);
        }
        scale = Math.min(scale, Math.min(availableSize(anchor.getX(), horizontal, Slide.WIDTH) / width,
                availableSize(anchor.getY(), vertical, Slide.HEIGHT) / height));
        width *= scale;
        height *= scale;
        double x = anchor.getX() - (1 - horizontal) * width / 2;
        double y = anchor.getY() - (1 - vertical) * height / 2;
        return new Rectangle2D.Double(x, y, width, height);
    }

    private double availableSize(double anchor, int direction, double pageSize) {
        return switch (direction) {
            case -1 -> anchor;
            case 1 -> pageSize - anchor;
            default -> 2 * Math.min(anchor, pageSize - anchor);
        };
    }
}
