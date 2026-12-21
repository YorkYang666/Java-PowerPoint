package slides.ui;

import slides.model.Slide;

import java.awt.Insets;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/** 保存页面在当前组件中的显示位置和缩放比例。 */
record SlideViewport(double x, double y, double scale) {
    /**
     * 计算留白范围内等比居中的页面位置。
     *
     * @return 有可用显示空间时返回视口，否则返回 null
     */
    static SlideViewport fit(int width, int height, Insets insets) {
        double availableWidth = width - insets.left - insets.right;
        double availableHeight = height - insets.top - insets.bottom;
        if (availableWidth <= 0 || availableHeight <= 0) {
            return null;
        }

        double scale = Math.min(availableWidth / Slide.WIDTH, availableHeight / Slide.HEIGHT);
        double x = insets.left + (availableWidth - Slide.WIDTH * scale) / 2;
        double y = insets.top + (availableHeight - Slide.HEIGHT * scale) / 2;
        return new SlideViewport(x, y, scale);
    }

    Rectangle2D getComponentBounds() {
        return new Rectangle2D.Double(x, y, Slide.WIDTH * scale, Slide.HEIGHT * scale);
    }

    /** 将页面坐标用于组件绘制，先按比例缩放，再平移到页面左上角。 */
    AffineTransform toComponentTransform() {
        return new AffineTransform(scale, 0, 0, scale, x, y);
    }

    /** 反算组件坐标，保留页外的坐标供拖拽等操作使用。 */
    Point2D.Double toSlidePoint(Point2D componentPoint) {
        double slideX = (componentPoint.getX() - x) / scale;
        double slideY = (componentPoint.getY() - y) / scale;
        return new Point2D.Double(slideX, slideY);
    }
}
