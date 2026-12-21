package slides.model;

import java.awt.Graphics2D;

/** 文本、图形和图片可通过同一接口绘制在幻灯片上。 */
public interface SlideElement {
    /**
     * 按页面逻辑坐标绘制当前元素，页面位置和缩放由画布处理。
     *
     * @param graphics 已转换到页面坐标的绘图上下文
     */
    void paint(Graphics2D graphics);
}
