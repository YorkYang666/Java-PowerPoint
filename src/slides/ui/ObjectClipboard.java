package slides.ui;

import slides.model.MovableSlideElement;
import slides.model.Slide;

import java.awt.geom.Rectangle2D;

/** 保存复制时的对象快照，为每次粘贴创建一个独立对象。 */
final class ObjectClipboard {
    private static final int PASTE_OFFSET = 16;

    private Entry copied;
    private Entry lastPaste;

    void copy(Slide page, MovableSlideElement object) {
        copied = new Entry(page, object);
        lastPaste = null;
    }

    boolean hasObject() {
        return copied != null;
    }

    void clear() {
        copied = null;
        lastPaste = null;
    }

    MovableSlideElement paste(Slide page) {
        if (copied == null || page == null) {
            return null;
        }
        Entry reference = copied;
        if (lastPaste != null && lastPaste.page() == page && page.getElements().contains(lastPaste.object())) {
            reference = lastPaste;
        }
        Rectangle2D bounds = reference.object().getBounds();
        double x = bounds.getX();
        double y = bounds.getY();
        if (reference.page() == page) {
            x = offset(x, Slide.WIDTH - bounds.getWidth());
            y = offset(y, Slide.HEIGHT - bounds.getHeight());
        }
        MovableSlideElement pasted = copied.object().movedTo(x, y);
        lastPaste = new Entry(page, pasted);
        return pasted;
    }

    private static double offset(double position, double limit) {
        // 优先往右下错开，靠近页边时改向页内移动并保留原尺寸。
        if (position + PASTE_OFFSET <= limit) {
            return position + PASTE_OFFSET;
        }
        return position > 0 ? Math.max(0, position - PASTE_OFFSET) : Math.max(0, limit);
    }

    private record Entry(Slide page, MovableSlideElement object) {
    }
}
