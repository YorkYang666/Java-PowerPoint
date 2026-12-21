package slides.model;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 幻灯片中的文本框，位置、字号和排版都使用页面逻辑坐标。 */
public final class TextBox implements SlideElement {
    public static final int PADDING = 6;
    private static final FontRenderContext FONT_CONTEXT = new FontRenderContext(null, true, true);
    private static final String TEXT_DOES_NOT_FIT = "文字超出单页范围，请缩短内容或减小字号。";

    private final String text;
    private final Font font;
    private final Color color;
    private final double width;
    private final Rectangle2D.Double bounds;
    private final List<Line> lines = new ArrayList<>();
    private final float textX;
    private final float textY;

    /**
     * 以指定位置为左上角插入文字，接近页边时将整个文本框移入页面。
     *
     * @param origin 文本框预定的页面位置
     * @param width 文本框的逻辑宽度，用于计算自动换行
     * @param text 要显示的文字，保留输入中的换行
     * @param font 文字使用的字体、字号和字形
     * @param color 文字颜色
     * @throws IllegalArgumentException 文字为空或无法在一页内排下
     */
    public TextBox(Point2D origin, double width, String text, Font font, Color color) {
        this.text = Objects.requireNonNull(text);
        this.font = Objects.requireNonNull(font);
        this.color = Objects.requireNonNull(color);
        if (!(width > 2 * PADDING && width <= Slide.WIDTH)) {
            throw new IllegalArgumentException("文本框宽度超出页面范围。");
        }
        this.width = width;
        if (text.isBlank()) {
            throw new IllegalArgumentException("请输入文字。");
        }

        Rectangle2D textBounds = layoutText();
        double contentWidth = textBounds.getWidth() + 2 * PADDING;
        double height = textBounds.getHeight() + 2 * PADDING;
        double occupiedWidth = Math.max(width, contentWidth);
        if (occupiedWidth > Slide.WIDTH || height > Slide.HEIGHT) {
            throw new IllegalArgumentException(TEXT_DOES_NOT_FIT);
        }
        double x = Math.max(0, Math.min(origin.getX(), Slide.WIDTH - occupiedWidth));
        double y = Math.max(0, Math.min(origin.getY(), Slide.HEIGHT - height));
        bounds = new Rectangle2D.Double(x, y, contentWidth, height);
        textX = (float) (x + PADDING - textBounds.getMinX());
        textY = (float) (y + PADDING - textBounds.getMinY());
    }

    public String getText() {
        return text;
    }

    public Font getFont() {
        return font;
    }

    public Color getColor() {
        return color;
    }

    /** 返回自动换行使用的逻辑宽度。 */
    public double getWidth() {
        return width;
    }

    /** 返回文字区域的逻辑边界，可用于在画布上命中文本框。 */
    public Rectangle2D getBounds() {
        return (Rectangle2D) bounds.clone();
    }

    /** 按逻辑宽度自动换行，缓存各行的排版供主画布和缩略图共用。 */
    private Rectangle2D layoutText() {
        double left = 0;
        double right = 0;
        double top = 0;
        double bottom = 0;
        float nextLineTop = 0;

        String[] paragraphs = text.replace("\t", "    ").split("\\R", -1);
        for (String paragraph : paragraphs) {
            // 空行用一个空格参与排版，保留与当前字号相同的行高。
            AttributedString styledText = new AttributedString(paragraph.isEmpty() ? " " : paragraph);
            styledText.addAttribute(TextAttribute.FONT, font);
            AttributedCharacterIterator characters = styledText.getIterator();
            LineBreakMeasurer measurer = new LineBreakMeasurer(characters, FONT_CONTEXT);
            while (measurer.getPosition() < characters.getEndIndex()) {
                TextLayout layout = measurer.nextLayout((float) (width - 2 * PADDING));
                float baseline = nextLineTop + layout.getAscent();
                nextLineTop = baseline + layout.getDescent() + layout.getLeading();
                lines.add(new Line(layout, baseline));

                // 同时考虑行高和实际字形范围，避免斜体等字形伸出文本框。
                Rectangle2D ink = layout.getBounds();
                left = Math.min(left, ink.getMinX());
                right = Math.max(right, Math.max(layout.getAdvance(), ink.getMaxX()));
                top = Math.min(top, baseline + ink.getMinY());
                bottom = Math.max(bottom, Math.max(nextLineTop, baseline + ink.getMaxY()));
                if (bottom - top + 2 * PADDING > Slide.HEIGHT) {
                    throw new IllegalArgumentException(TEXT_DOES_NOT_FIT);
                }
            }
        }
        return new Rectangle2D.Double(left, top, right - left, bottom - top);
    }

    @Override
    public void paint(Graphics2D graphics) {
        graphics.setColor(color);
        for (Line line : lines) {
            line.layout().draw(graphics, textX, textY + line.baseline());
        }
    }

    private record Line(TextLayout layout, float baseline) {
    }
}
