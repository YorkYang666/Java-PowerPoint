package slides.model;

import java.awt.geom.Rectangle2D;
import java.util.List;

/** 提供可用的缩放手柄以及对象自己的尺寸约束。 */
public interface ResizableSlideElement extends MovableSlideElement {
    List<ResizeHandle> getResizeHandles();

    /**
     * 根据手柄给出的目标边界调整大小。这一步可以重新排版或保持对象比例。
     *
     * @return 调整后的对象，尺寸不可用时返回 null
     */
    ResizableSlideElement resizedTo(Rectangle2D target, ResizeHandle handle);

    /** 默认按边框缩放，直线等对象也可以直接处理端点的位移。 */
    default ResizableSlideElement resizedBy(ResizeHandle handle, double dx, double dy) {
        Rectangle2D original = getBounds();
        Rectangle2D target = handle.dragBounds(original, dx, dy);
        return target.equals(original) ? this : resizedTo(target, handle);
    }
}
