package slides.model;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** 保存图片像素和页面上的显示范围。移动和缩放共用同一份像素。 */
public final class PictureElement implements ResizableSlideElement {
    private final BufferedImage image;
    private final Rectangle2D bounds;

    /** 将本地图片放在页中央，超出页面尺寸时等比缩小。 */
    public PictureElement(BufferedImage image) {
        this(image, fitToSlide(image));
    }

    PictureElement(BufferedImage image, Rectangle2D bounds) {
        this.image = image;
        this.bounds = bounds;
    }

    BufferedImage getImage() {
        return image;
    }

    private static Rectangle2D fitToSlide(BufferedImage image) {
        double scale = Math.min(1, Math.min((double) Slide.WIDTH / image.getWidth(),
                (double) Slide.HEIGHT / image.getHeight()));
        double width = image.getWidth() * scale;
        double height = image.getHeight() * scale;
        return new Rectangle2D.Double((Slide.WIDTH - width) / 2, (Slide.HEIGHT - height) / 2, width, height);
    }

    @Override
    public Rectangle2D getBounds() {
        return (Rectangle2D) bounds.clone();
    }

    /** 给尺寸很小的图片保留足够的命中范围。 */
    @Override
    public boolean hitTest(Point2D point, double tolerance) {
        return Math.abs(point.getX() - bounds.getCenterX()) <= Math.max(bounds.getWidth() / 2, tolerance)
                && Math.abs(point.getY() - bounds.getCenterY()) <= Math.max(bounds.getHeight() / 2, tolerance);
    }

    @Override
    public PictureElement movedTo(double x, double y) {
        return new PictureElement(image, new Rectangle2D.Double(x, y, bounds.getWidth(), bounds.getHeight()));
    }

    @Override
    public List<ResizeHandle> getResizeHandles() {
        return ResizeHandle.all();
    }

    @Override
    public PictureElement resizedTo(Rectangle2D target, ResizeHandle handle) {
        Rectangle2D resized = handle.preserveAspectRatio(bounds, target);
        return resized.equals(bounds) ? this : new PictureElement(image, resized);
    }

    @Override
    public void paint(Graphics2D graphics) {
        AffineTransform transform = AffineTransform.getTranslateInstance(bounds.getX(), bounds.getY());
        transform.scale(bounds.getWidth() / image.getWidth(), bounds.getHeight() / image.getHeight());
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(image, transform, null);
    }
}
