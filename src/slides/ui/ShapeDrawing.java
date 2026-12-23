package slides.ui;

import slides.model.ShapeElement;
import slides.model.Slide;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.geom.Point2D;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** 管理图形工具和拖拽草稿，只有松开鼠标时才将图形加入页面。 */
final class ShapeDrawing {
    private final SlideCanvas canvas;
    private final JLabel status;
    private final BooleanSupplier prepareDrawing;
    private final Runnable onCommit;
    private final Map<ShapeElement.Kind, Action> tools = new EnumMap<>(ShapeElement.Kind.class);
    private final JButton fillButton = new JButton("填充色…");
    private final JButton outlineButton = new JButton("边框色…");
    private final JPanel fillSample = createSample();
    private final JPanel outlineSample = createSample();
    private Color fill = new Color(0xCFE7FA);
    private Color outline = new Color(0x2A5E93);
    private Color lineColor = new Color(0x2A5E93);
    private ShapeElement.Kind activeKind;
    private Point2D start;

    ShapeDrawing(SlideCanvas canvas, JLabel status, BooleanSupplier prepareDrawing, Runnable onCommit) {
        this.canvas = canvas;
        this.status = status;
        this.prepareDrawing = prepareDrawing;
        this.onCommit = onCommit;
        addTool(ShapeElement.Kind.RECTANGLE, "矩形");
        addTool(ShapeElement.Kind.ELLIPSE, "椭圆");
        addTool(ShapeElement.Kind.CIRCLE, "圆");
        addTool(ShapeElement.Kind.LINE, "直线");
        fillButton.addActionListener(event -> chooseFill());
        outlineButton.addActionListener(event -> chooseOutline());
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
        JPanel colors = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        colors.setOpaque(false);
        colors.add(fillButton);
        colors.add(fillSample);
        colors.add(outlineButton);
        colors.add(outlineSample);
        colors.setMaximumSize(colors.getPreferredSize());
        toolbar.add(colors);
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
        canvas.getSlide().addElement(shape);
        cancel();
        canvas.setSelectedElement(shape);
        onCommit.run();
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
        return ShapeElement.fromDrag(activeKind, start, end, fill, currentOutline());
    }

    private void chooseFill() {
        Color chosen = JColorChooser.showDialog(canvas, "填充色", fill);
        if (chosen != null) {
            fill = chosen;
            updateControls();
        }
    }

    private void chooseOutline() {
        Color chosen = JColorChooser.showDialog(canvas, outlineLabel(), currentOutline());
        if (chosen != null) {
            if (activeKind == ShapeElement.Kind.LINE) {
                lineColor = chosen;
            } else {
                outline = chosen;
            }
            updateControls();
        }
    }

    private Color currentOutline() {
        return activeKind == ShapeElement.Kind.LINE ? lineColor : outline;
    }

    private String outlineLabel() {
        return activeKind == ShapeElement.Kind.LINE ? "线条色" : "边框色";
    }

    private void updateControls() {
        for (Map.Entry<ShapeElement.Kind, Action> entry : tools.entrySet()) {
            entry.getValue().putValue(Action.SELECTED_KEY, entry.getKey() == activeKind);
        }
        fillButton.setEnabled(isActive() && activeKind != ShapeElement.Kind.LINE);
        outlineButton.setEnabled(isActive());
        outlineButton.setText(outlineLabel() + "…");
        fillSample.setBackground(fill);
        outlineSample.setBackground(currentOutline());
    }

    private static JPanel createSample() {
        JPanel sample = new JPanel();
        sample.setPreferredSize(new Dimension(14, 14));
        sample.setBorder(BorderFactory.createLineBorder(new Color(0xB4BDC8)));
        return sample;
    }
}
