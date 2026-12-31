package slides.model;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/** 提供对象选取和移动所需的页面坐标。 */
public interface MovableSlideElement extends SlideElement {
    /** 返回对象在页面上的边界。 */
    Rectangle2D getBounds();

    /** 默认使用边界命中，线条等对象可以按自身轮廓判断。 */
    default boolean hitTest(Point2D point) {
        return getBounds().contains(point);
    }

    /** 容差使用页面坐标，细线可以用它扩大命中范围。 */
    default boolean hitTest(Point2D point, double tolerance) {
        return hitTest(point);
    }

    /** 返回指定左上角位置的新对象，允许使用原来的坐标来复制对象。 */
    MovableSlideElement movedTo(double x, double y);
}
