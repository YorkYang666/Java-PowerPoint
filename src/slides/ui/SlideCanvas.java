package slides.ui;

import slides.model.Slide;
import slides.model.SlideElement;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

/** 在可用区域中等比显示页面，可用于编辑画布和页面缩略图。 */
@SuppressWarnings("serial")
final class SlideCanvas extends JPanel {
    private static final Color PAGE_BORDER = new Color(0xCFD7E1);

    private Slide slide;

    // 切换显示的页面后，请 Swing 在下一次重绘时刷新画布。
    void setSlide(Slide slide) {
        this.slide = slide;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (slide == null) {
            return;
        }

        // 扣除画布留白，按受限的一边缩放，让整页保持原比例。
        Insets insets = getInsets();
        int availableWidth = getWidth() - insets.left - insets.right;
        int availableHeight = getHeight() - insets.top - insets.bottom;
        double scale = Math.min((double) availableWidth / Slide.WIDTH,
                (double) availableHeight / Slide.HEIGHT);
        if (scale <= 0) {
            return;
        }

        // 计算页面在组件中的像素尺寸和居中位置。
        int width = (int) Math.round(Slide.WIDTH * scale);
        int height = (int) Math.round(Slide.HEIGHT * scale);
        int x = insets.left + (availableWidth - width) / 2;
        int y = insets.top + (availableHeight - height) / 2;
        Graphics2D pageGraphics = (Graphics2D) graphics.create();
        try {
            pageGraphics.setColor(Color.WHITE);
            pageGraphics.fillRect(x, y, width, height);
            // 将绘制范围限制在页面内，再把原点移到页面左上角。
            pageGraphics.clipRect(x, y, width, height);
            pageGraphics.translate(x, y);
            // 主画布和缩略图的显示尺寸不同，元素使用相同的页面坐标。
            pageGraphics.scale(scale, scale);
            pageGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            for (SlideElement element : slide.getElements()) {
                // 每个元素使用独立的绘图上下文，避免颜色和变换影响后续元素。
                Graphics2D elementGraphics = (Graphics2D) pageGraphics.create();
                try {
                    element.paint(elementGraphics);
                } finally {
                    elementGraphics.dispose();
                }
            }
        } finally {
            pageGraphics.dispose();
        }

        // 边框在组件坐标下绘制，缩略图和主画布都保留一像素宽的轮廓。
        Graphics borderGraphics = graphics.create();
        try {
            borderGraphics.setColor(PAGE_BORDER);
            borderGraphics.drawRect(x, y, width - 1, height - 1);
        } finally {
            borderGraphics.dispose();
        }
    }
}
