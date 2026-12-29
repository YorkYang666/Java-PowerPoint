package slides.ui;

import slides.model.MovableSlideElement;
import slides.model.ShapeElement;
import slides.model.ShapeElement.LineStyle;
import slides.model.Slide;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.geom.Point2D;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

/** 管理图形绘制工具，并用同一工具栏编辑已选中图形的样式。 */
final class ShapeDrawing {
    private final SlideCanvas canvas;
    private final JLabel status;
    private final BooleanSupplier prepareDrawing;
    private final BiConsumer<MovableSlideElement, MovableSlideElement> commitChange;
    private final Map<ShapeElement.Kind, Action> tools = new EnumMap<>(ShapeElement.Kind.class);
    private final JButton fillButton = new JButton("填充色…");
    private final JButton outlineButton = new JButton("边框色…");
    private final JComboBox<LineStyle> lineStylePicker = new JComboBox<>(LineStyle.values());
    private final JComboBox<Integer> lineWidthPicker = new JComboBox<>(
            IntStream.rangeClosed(ShapeElement.MIN_LINE_WIDTH, ShapeElement.MAX_LINE_WIDTH)
                    .boxed().toArray(Integer[]::new));
    private final JPanel fillSample = createSample();
    private final JPanel outlineSample = createSample();
    private Color defaultFill = new Color(0xCFE7FA);
    private Color defaultOutline = new Color(0x2A5E93);
    private Color defaultLineColor = new Color(0x2A5E93);
    private LineStyle defaultOutlineStyle = LineStyle.SOLID;
    private LineStyle defaultLineStyle = LineStyle.SOLID;
    private int defaultOutlineWidth = ShapeElement.DEFAULT_LINE_WIDTH;
    private int defaultLineWidth = ShapeElement.DEFAULT_LINE_WIDTH;
    private ShapeElement.Kind activeKind;
    private Point2D start;

    ShapeDrawing(SlideCanvas canvas, JLabel status, BooleanSupplier prepareDrawing,
            BiConsumer<MovableSlideElement, MovableSlideElement> commitChange) {
        this.canvas = canvas;
        this.status = status;
        this.prepareDrawing = prepareDrawing;
        this.commitChange = commitChange;
        addTool(ShapeElement.Kind.RECTANGLE, "矩形");
        addTool(ShapeElement.Kind.ELLIPSE, "椭圆");
        addTool(ShapeElement.Kind.CIRCLE, "圆");
        addTool(ShapeElement.Kind.LINE, "直线");
        addTool(ShapeElement.Kind.ROUNDED_RECTANGLE, "圆角矩形");
        addTool(ShapeElement.Kind.PARALLELOGRAM, "平行四边形");
        fillButton.addActionListener(event -> chooseFill());
        outlineButton.addActionListener(event -> chooseOutline());
        lineStylePicker.addActionListener(event -> {
            LineStyle chosen = (LineStyle) lineStylePicker.getSelectedItem();
            if (chosen != currentLineStyle()) {
                applyStyle(currentFill(), currentOutline(), chosen, currentLineWidth());
            }
        });
        lineWidthPicker.addActionListener(event -> {
            int chosen = (Integer) lineWidthPicker.getSelectedItem();
            if (chosen != currentLineWidth()) {
                applyStyle(currentFill(), currentOutline(), currentLineStyle(), chosen);
            }
        });
        canvas.addPropertyChangeListener(SlideCanvas.SELECTED_ELEMENT_PROPERTY, event -> updateControls());
        updateControls();
    }

    private void addTool(ShapeElement.Kind kind, String name) {
        tools.put(kind, new AbstractAction(name) {
            @Override
            public void actionPerformed(ActionEvent event) {
                activate(kind);
            }
        });
    }

    void addToMenu(JMenu menu) {
        for (Action tool : tools.values()) {
            menu.add(tool);
        }
    }

    void addToToolBar(JToolBar toolbar) {
        for (Action tool : tools.values()) {
            toolbar.add(new JToggleButton(tool));
        }
        toolbar.addSeparator(new Dimension(12, 1));
        JPanel styles = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        styles.setOpaque(false);
        styles.add(fillButton);
        styles.add(fillSample);
        styles.add(outlineButton);
        styles.add(outlineSample);
        JLabel lineStyleLabel = new JLabel("线型");
        lineStyleLabel.setLabelFor(lineStylePicker);
        styles.add(lineStyleLabel);
        styles.add(lineStylePicker);
        JLabel lineWidthLabel = new JLabel("线宽");
        lineWidthLabel.setLabelFor(lineWidthPicker);
        lineWidthPicker.setToolTipText("线宽（页面像素）");
        styles.add(lineWidthLabel);
        styles.add(lineWidthPicker);
        styles.setMaximumSize(styles.getPreferredSize());
        toolbar.add(styles);
    }

    void slideSelected(Slide slide) {
        cancel();
        for (Action tool : tools.values()) {
            tool.setEnabled(slide != null);
        }
    }

    boolean isActive() {
        return activeKind != null;
    }

    private void activate(ShapeElement.Kind kind) {
        if (kind == activeKind) {
            cancel();
        } else if (prepareDrawing.getAsBoolean()) {
            canvas.setSelectedElement(null);
            canvas.setDrawingPreview(null);
            start = null;
            activeKind = kind;
            canvas.setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
            status.setText("在页面内拖动绘制" + tools.get(kind).getValue(Action.NAME) + "，按 Esc 取消");
        }
        updateControls();
    }

    void cancel() {
        if (isActive()) {
            activeKind = null;
            start = null;
            canvas.setDrawingPreview(null);
            canvas.setCursor(Cursor.getDefaultCursor());
            status.setText("");
            updateControls();
        }
    }

    void startAt(Point point) {
        start = canvas.getPagePoint(point);
    }

    void previewAt(Point point) {
        canvas.setDrawingPreview(shapeAt(point));
    }

    void finishAt(Point point) {
        ShapeElement shape = shapeAt(point);
        start = null;
        if (shape == null) {
            canvas.setDrawingPreview(null);
            return;
        }
        cancel();
        commitChange.accept(null, shape);
    }

    private ShapeElement shapeAt(Point componentPoint) {
        SlideViewport viewport = canvas.getViewport();
        if (start == null || viewport == null) {
            return null;
        }
        // 鼠标可以拖到留白区域，图形的终点停留在页边。
        Point2D end = viewport.toSlidePoint(componentPoint);
        end.setLocation(Math.max(0, Math.min(end.getX(), Slide.WIDTH)),
                Math.max(0, Math.min(end.getY(), Slide.HEIGHT)));
        if (start.distance(end) * viewport.scale() < ObjectInteraction.DRAG_THRESHOLD) {
            return null;
        }
        return ShapeElement.fromDrag(
                activeKind, start, end, currentFill(), currentOutline(), currentLineStyle(), currentLineWidth());
    }

    private void chooseFill() {
        Color chosen = JColorChooser.showDialog(canvas, "填充色", currentFill());
        if (chosen != null) {
            applyStyle(chosen, currentOutline(), currentLineStyle(), currentLineWidth());
        }
    }

    private void chooseOutline() {
        Color chosen = JColorChooser.showDialog(canvas, outlineLabel(), currentOutline());
        if (chosen != null) {
            applyStyle(currentFill(), chosen, currentLineStyle(), currentLineWidth());
        }
    }

    private void applyStyle(Color fill, Color outline, LineStyle style, int width) {
        if (isActive()) {
            // 绘制工具的预设与当前对象的样式分别保存。
            if (isLine()) {
                defaultLineColor = outline;
                defaultLineStyle = style;
                defaultLineWidth = width;
            } else {
                defaultFill = fill;
                defaultOutline = outline;
                defaultOutlineStyle = style;
                defaultOutlineWidth = width;
            }
            updateControls();
            return;
        }

        ShapeElement selected = selectedShape();
        if (selected != null) {
            ShapeElement replacement = selected.withStyle(fill, outline, style, width);
            if (replacement != selected) {
                commitChange.accept(selected, replacement);
            }
        }
    }

    private ShapeElement selectedShape() {
        return canvas.getSelectedElement() instanceof ShapeElement shape ? shape : null;
    }

    private boolean isLine() {
        ShapeElement selected = selectedShape();
        ShapeElement.Kind kind = isActive() ? activeKind : selected == null ? null : selected.getKind();
        return kind == ShapeElement.Kind.LINE;
    }

    private Color currentFill() {
        ShapeElement selected = selectedShape();
        return selected == null ? defaultFill : selected.getFill();
    }

    private Color currentOutline() {
        ShapeElement selected = selectedShape();
        return selected == null ? (isLine() ? defaultLineColor : defaultOutline) : selected.getOutline();
    }

    private LineStyle currentLineStyle() {
        ShapeElement selected = selectedShape();
        return selected == null ? (isLine() ? defaultLineStyle : defaultOutlineStyle) : selected.getLineStyle();
    }

    private int currentLineWidth() {
        ShapeElement selected = selectedShape();
        return selected == null ? (isLine() ? defaultLineWidth : defaultOutlineWidth) : selected.getLineWidth();
    }

    private String outlineLabel() {
        return isLine() ? "线条色" : "边框色";
    }

    private void updateControls() {
        for (Map.Entry<ShapeElement.Kind, Action> entry : tools.entrySet()) {
            entry.getValue().putValue(Action.SELECTED_KEY, entry.getKey() == activeKind);
        }
        boolean canSetStyle = isActive() || selectedShape() != null;
        fillButton.setEnabled(canSetStyle && !isLine());
        outlineButton.setEnabled(canSetStyle);
        outlineButton.setText(outlineLabel() + "…");
        fillSample.setBackground(currentFill());
        outlineSample.setBackground(currentOutline());
        lineStylePicker.setEnabled(canSetStyle);
        lineStylePicker.setSelectedItem(currentLineStyle());
        lineWidthPicker.setEnabled(canSetStyle);
        lineWidthPicker.setSelectedItem(currentLineWidth());
    }

    private static JPanel createSample() {
        JPanel sample = new JPanel();
        sample.setPreferredSize(new Dimension(14, 14));
        sample.setBorder(BorderFactory.createLineBorder(new Color(0xB4BDC8)));
        return sample;
    }
}
