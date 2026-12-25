package slides.model;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.font.TextMeasurer;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 幻灯片中的文本框，位置、字号和排版都使用页面逻辑坐标。 */
public final class TextBox implements ResizableSlideElement {
    public static final int PADDING = 6;
    private static final FontRenderContext FONT_CONTEXT = new FontRenderContext(null, true, true);
    private static final String TEXT_DOES_NOT_FIT = "文字放不进一页。请缩短内容、减小字号或分到多页。";

    private final String text;
    private final Font font;
    private final Color color;
    private final double width;
    private final boolean fixedWidth;
    private final double minimumHeight;
    private final Rectangle2D.Double bounds;
    private final List<Line> lines;
    private final float insetX;
    private final float insetY;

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
        this(origin, width, text, font, color, LayoutMode.CONTENT, 0);
    }

    /** 优先按原宽度排版，高度超出页面时再尝试使用整页宽度。 */
    public static TextBox fitToPage(Point2D origin, double width, String text, Font font, Color color) {
        return new TextBox(origin, width, text, font, color, LayoutMode.FIT_PAGE, 0);
    }

    /** 从文稿恢复换行宽度和用户设定的最小高度。 */
    static TextBox restore(Point2D origin, double width, String text, Font font, Color color,
            boolean fixedWidth, double minimumHeight) {
        LayoutMode mode = fixedWidth ? LayoutMode.FIXED_WIDTH : LayoutMode.CONTENT;
        return new TextBox(origin, width, text, font, color, mode, minimumHeight);
    }

    private TextBox(Point2D origin, double width, String text, Font font, Color color,
            LayoutMode mode, double minimumHeight) {
        this.text = Objects.requireNonNull(text);
        this.font = Objects.requireNonNull(font);
        this.color = Objects.requireNonNull(color);
        this.minimumHeight = minimumHeight;
        if (!(width > 2 * PADDING && width <= Slide.WIDTH)) {
            throw new IllegalArgumentException("文本框宽度超出页面范围。");
        }
        if (text.isBlank()) {
            throw new IllegalArgumentException("请输入文字。");
        }

        List<Line> layoutLines = new ArrayList<>();
        double layoutWidth = width;
        Rectangle2D textBounds = layoutText(layoutWidth, layoutLines);
        if (textBounds == null && mode == LayoutMode.FIT_PAGE && width < Slide.WIDTH) {
            layoutWidth = Slide.WIDTH;
            layoutLines.clear();
            textBounds = layoutText(layoutWidth, layoutLines);
        }
        fixedWidth = mode == LayoutMode.FIXED_WIDTH;
        if (textBounds != null && fixedWidth && textBounds.getWidth() + 2 * PADDING > width) {
            // 斜体等字形可能超出字面宽度，用多出的空间调整换行后再排一次。
            double excess = textBounds.getWidth() + 2 * PADDING - width;
            double narrowerWidth = width - excess;
            layoutLines.clear();
            textBounds = narrowerWidth > 2 * PADDING ? layoutText(narrowerWidth, layoutLines) : null;
        }
        double widthLimit = fixedWidth ? width : Slide.WIDTH;
        if (textBounds == null || textBounds.getWidth() + 2 * PADDING > widthLimit) {
            throw new IllegalArgumentException(TEXT_DOES_NOT_FIT);
        }
        double contentWidth = fixedWidth ? width : textBounds.getWidth() + 2 * PADDING;
        double height = Math.max(minimumHeight, textBounds.getHeight() + 2 * PADDING);
        // 加宽到整页时从左边起排，让编辑区和排版使用相同的宽度。
        double x = layoutWidth > width ? 0 : Math.max(0, Math.min(origin.getX(), Slide.WIDTH - contentWidth));
        double y = Math.max(0, Math.min(origin.getY(), Slide.HEIGHT - height));
        this.width = layoutWidth;
        bounds = new Rectangle2D.Double(x, y, contentWidth, height);
        lines = List.copyOf(layoutLines);
        insetX = (float) (PADDING - textBounds.getMinX());
        insetY = (float) (PADDING - textBounds.getMinY());
    }

    private TextBox(TextBox original, double x, double y) {
        text = original.text;
        font = original.font;
        color = original.color;
        width = original.width;
        fixedWidth = original.fixedWidth;
        minimumHeight = original.minimumHeight;
        bounds = new Rectangle2D.Double(x, y, original.bounds.width, original.bounds.height);
        lines = original.lines;
        insetX = original.insetX;
        insetY = original.insetY;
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

    public boolean hasFixedWidth() {
        return fixedWidth;
    }

    double getMinimumHeight() {
        return minimumHeight;
    }

    /** 修改文字或样式时保留用户手动设置的宽度。 */
    public TextBox withText(String text, Font font, Color color) {
        Point2D origin = new Point2D.Double(bounds.x, bounds.y);
        LayoutMode mode = fixedWidth ? LayoutMode.FIXED_WIDTH : LayoutMode.FIT_PAGE;
        return new TextBox(origin, width, text, font, color, mode, minimumHeight);
    }

    /** 返回文字区域的逻辑边界，可用于在画布上命中文本框。 */
    @Override
    public Rectangle2D getBounds() {
        return (Rectangle2D) bounds.clone();
    }

    /** 移动时复用文字排版，只改变文本框在页面上的位置。 */
    @Override
    public TextBox movedTo(double x, double y) {
        return new TextBox(this, x, y);
    }

    @Override
    public List<ResizeHandle> getResizeHandles() {
        return ResizeHandle.all();
    }

    /** 横向手柄设定换行宽度，纵向手柄设定最小高度。 */
    @Override
    public TextBox resizedTo(Rectangle2D target, ResizeHandle handle) {
        boolean changesWidth = handle.horizontalDirection() != 0;
        int vertical = handle.verticalDirection();
        double resizedWidth = changesWidth ? target.getWidth() : width;
        double resizedHeight = vertical == 0 ? minimumHeight : target.getHeight();
        LayoutMode mode = changesWidth || fixedWidth ? LayoutMode.FIXED_WIDTH : LayoutMode.CONTENT;
        try {
            Point2D origin = new Point2D.Double(target.getX(), target.getY());
            TextBox resized = new TextBox(origin, resizedWidth, text, font, color, mode, resizedHeight);
            if (vertical < 0) {
                // 拖动上边时固定下边，最小高度仍受实际排版限制。
                return resized.movedTo(resized.bounds.x, Math.max(0, target.getMaxY() - resized.bounds.height));
            }
            return resized;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /** 供内联编辑器使用的软换行位置，原始字符串不插入换行符。 */
    public int lineEnd(int start, int paragraphEnd) {
        if (text.indexOf('\t') >= 0) {
            // 显示布局会展开制表符，编辑控件按自己的制表位处理这类段落。
            return -1;
        }
        for (Line line : lines) {
            if (line.wrapOffset() > start && line.wrapOffset() < paragraphEnd) {
                return line.wrapOffset();
            }
        }
        return paragraphEnd;
    }

    /** 按逻辑宽度自动换行，缓存各行的排版供主画布和缩略图共用。 */
    private Rectangle2D layoutText(double layoutWidth, List<Line> layoutLines) {
        double left = 0;
        double right = 0;
        double top = 0;
        double bottom = 0;
        float nextLineTop = 0;

        int paragraphOffset = 0;
        for (String source : text.split("\\R", -1)) {
            // 空行用一个空格参与排版，保留与当前字号相同的行高。
            String paragraph = source.isEmpty() ? " " : source.replace("\t", "    ");
            AttributedString styledText = new AttributedString(paragraph);
            styledText.addAttribute(TextAttribute.FONT, font);
            AttributedCharacterIterator characters = styledText.getIterator();
            TextMeasurer measurer = new TextMeasurer(characters, FONT_CONTEXT);
            BreakIterator wordBreaks = BreakIterator.getLineInstance();
            BreakIterator characterBreaks = BreakIterator.getCharacterInstance();
            wordBreaks.setText(paragraph);
            characterBreaks.setText(paragraph);
            for (int start = 0; start < paragraph.length();) {
                int end = nextLineEnd(measurer, wordBreaks, characterBreaks, start,
                        paragraph.length(), (float) (layoutWidth - 2 * PADDING));
                TextLayout layout = measurer.getLayout(start, end);
                float baseline = nextLineTop + layout.getAscent();
                nextLineTop = baseline + layout.getDescent() + layout.getLeading();
                int wrapOffset = end < paragraph.length() ? paragraphOffset + end : -1;
                layoutLines.add(new Line(layout, baseline, wrapOffset));
                start = end;

                // 同时考虑行高和实际字形范围，避免斜体等字形伸出文本框。
                Rectangle2D ink = layout.getBounds();
                left = Math.min(left, ink.getMinX());
                right = Math.max(right, Math.max(layout.getVisibleAdvance(), ink.getMaxX()));
                top = Math.min(top, baseline + ink.getMinY());
                bottom = Math.max(bottom, Math.max(nextLineTop, baseline + ink.getMaxY()));
                if (bottom - top + 2 * PADDING > Slide.HEIGHT) {
                    return null;
                }
            }
            paragraphOffset += source.length();
            paragraphOffset += text.startsWith("\r\n", paragraphOffset) ? 2 : 1;
        }
        return new Rectangle2D.Double(left, top, right - left, bottom - top);
    }

    private int nextLineEnd(TextMeasurer measurer, BreakIterator words, BreakIterator characters,
            int start, int length, float lineWidth) {
        int fit = measurer.getLineBreakIndex(start, lineWidth);
        if (fit == length) {
            return fit;
        }
        int wordEnd = words.preceding(fit + 1);
        // 普通单词整词移到下一行，长到一整行也放不下的串则尽量利用本行。
        if (wordEnd > start && measurer.getAdvanceBetween(wordEnd, words.following(wordEnd)) <= lineWidth) {
            return wordEnd;
        }
        int characterEnd = characters.preceding(fit + 1);
        return characterEnd > start ? characterEnd : characters.following(start);
    }

    @Override
    public void paint(Graphics2D graphics) {
        graphics.setColor(color);
        float textX = (float) (bounds.x + insetX);
        float textY = (float) (bounds.y + insetY);
        for (Line line : lines) {
            line.layout().draw(graphics, textX, textY + line.baseline());
        }
    }

    private record Line(TextLayout layout, float baseline, int wrapOffset) {
    }

    private enum LayoutMode {
        CONTENT, FIT_PAGE, FIXED_WIDTH
    }
}
