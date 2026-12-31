package slides.ui;

import slides.model.*;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** 连接文稿、页列表和主画布，所有切页操作通过列表选择同步。 */
@SuppressWarnings("serial")
public final class EditorFrame extends JFrame {
    private static final Color TEXT = new Color(0x213347);
    private static final Color SECONDARY_TEXT = new Color(0x54677B);
    private static final Color DIVIDER = new Color(0xD9E1E9);
    private static final Color SIDEBAR = new Color(0xF6F8FA);
    private static final Color WORKSPACE = new Color(0xE8EDF3);
    private static final Color SELECTION = new Color(0xDDEBFA);
    private static final Color SELECTION_BORDER = new Color(0x7FA9D6);

    private final JList<Slide> slideList = new JList<>();
    private final SlideCanvas canvas = new SlideCanvas();
    private final JLabel pageStatus = new JLabel();
    private final JLabel toolStatus = new JLabel("", SwingConstants.CENTER);
    private final ObjectClipboard objectClipboard = new ObjectClipboard();
    private final TextEditing textEditing;
    private final ShapeDrawing shapeDrawing;
    private final ObjectInteraction objectInteraction;

    // 同一个操作可由菜单、工具栏按钮或菜单快捷键触发。
    private final Action newDocumentAction;
    private final Action openDocumentAction;
    private final Action saveDocumentAction;
    private final Action saveAsAction;
    private final Action exportPngAction;
    private final Action undoAction;
    private final Action redoAction;
    private final Action copyObjectAction;
    private final Action pasteObjectAction;
    private final Action addSlideAction;
    private final Action duplicateSlideAction;
    private final Action deleteSlideAction;
    private final Action previousSlideAction;
    private final Action nextSlideAction;
    private final Action insertPictureAction;
    private final Action startShowAction;
    private final Action startShowFromCurrentAction;
    private final Action exitAction;

    private SlideListModel slideListModel;
    private DocumentHistory history;
    private Path documentPath;

    /** 创建编辑器界面，并打开一份含有一张空白页的文稿。 */
    public EditorFrame() {
        shapeDrawing = new ShapeDrawing(canvas, toolStatus, this::prepareDrawing, this::commitElementChange);
        textEditing = new TextEditing(canvas, getRootPane(), toolStatus,
                this::commitElementChange, shapeDrawing::cancel);
        // 使用操作系统的菜单快捷键修饰键，例如 Windows 的 Ctrl。
        int shortcutMask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        newDocumentAction = createAction("新建文稿",
                KeyStroke.getKeyStroke(KeyEvent.VK_N, shortcutMask), this::newDocument);
        openDocumentAction = createAction("打开…",
                KeyStroke.getKeyStroke(KeyEvent.VK_O, shortcutMask), this::openDocument);
        saveDocumentAction = createAction("保存",
                KeyStroke.getKeyStroke(KeyEvent.VK_S, shortcutMask), () -> saveDocument(false));
        saveAsAction = createAction("另存为…",
                KeyStroke.getKeyStroke(KeyEvent.VK_S, shortcutMask | InputEvent.SHIFT_DOWN_MASK),
                () -> saveDocument(true));
        exportPngAction = createAction("导出当前页为 PNG…", null, this::exportCurrentSlide);
        undoAction = createAction("撤销",
                KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcutMask), () -> navigateHistory(true));
        redoAction = createAction("重做",
                KeyStroke.getKeyStroke(KeyEvent.VK_Y, shortcutMask), () -> navigateHistory(false));
        copyObjectAction = createAction("复制对象",
                KeyStroke.getKeyStroke(KeyEvent.VK_C, shortcutMask), this::copyObject);
        pasteObjectAction = createAction("粘贴对象",
                KeyStroke.getKeyStroke(KeyEvent.VK_V, shortcutMask), this::pasteObject);
        canvas.addPropertyChangeListener(SlideCanvas.SELECTED_ELEMENT_PROPERTY, event -> updateClipboardActions());
        canvas.addPropertyChangeListener(SlideCanvas.TEXT_EDITOR_PROPERTY, event -> {
            updateHistoryActions();
            updateClipboardActions();
        });
        objectInteraction = new ObjectInteraction(canvas, textEditing, shapeDrawing,
                this::commitElementChange, this::commitLayerChange, copyObjectAction, pasteObjectAction);
        canvas.addMouseListener(objectInteraction);
        canvas.addMouseMotionListener(objectInteraction);
        canvas.setFocusable(true);
        getRootPane().registerKeyboardAction(event -> deleteFocusedSelection(),
                KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        addSlideAction = createAction("添加空白页",
                KeyStroke.getKeyStroke(KeyEvent.VK_M, shortcutMask), this::addSlide);
        duplicateSlideAction = createAction("复制此页", null, this::duplicateSlide);
        deleteSlideAction = createAction("删除此页", null, this::deleteSlide);
        previousSlideAction = createAction("上一页",
                KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK),
                () -> selectAdjacentSlide(-1));
        nextSlideAction = createAction("下一页",
                KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, InputEvent.ALT_DOWN_MASK),
                () -> selectAdjacentSlide(1));
        insertPictureAction = createAction("图片…", null, this::insertPicture);
        startShowAction = createAction("从头放映",
                KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), () -> startShow(0));
        startShowFromCurrentAction = createAction("从当前页放映",
                KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK),
                () -> startShow(slideList.getSelectedIndex()));
        exitAction = createAction("退出", null, this::closeEditor);

        setTitle("Java 幻灯片");
        // 点击窗口关闭按钮与点击「退出」共用未保存更改的确认流程。
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                closeEditor();
            }
        });

        // 装配主窗口的菜单、工具栏、页面列表、画布和状态栏。
        setJMenuBar(createMenuBar());
        add(createToolBars(), BorderLayout.NORTH);
        add(createSidebar(), BorderLayout.WEST);
        canvas.setBackground(WORKSPACE);
        canvas.setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));
        add(canvas, BorderLayout.CENTER);
        add(createStatusBar(), BorderLayout.SOUTH);

        setMinimumSize(new Dimension(760, 500));
        setSize(1120, 720);
        setLocationRelativeTo(null);
        newDocument();
    }

    /** 将文稿、编辑、页面、插入和放映操作放入对应菜单。 */
    private JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        JMenu fileMenu = new JMenu("文件");
        fileMenu.add(newDocumentAction);
        fileMenu.add(openDocumentAction);
        fileMenu.addSeparator();
        fileMenu.add(saveDocumentAction);
        fileMenu.add(saveAsAction);
        fileMenu.addSeparator();
        fileMenu.add(exportPngAction);
        fileMenu.addSeparator();
        fileMenu.add(exitAction);
        menuBar.add(fileMenu);

        JMenu editMenu = new JMenu("编辑");
        editMenu.add(undoAction);
        editMenu.add(redoAction);
        editMenu.addSeparator();
        editMenu.add(copyObjectAction);
        editMenu.add(pasteObjectAction);
        menuBar.add(editMenu);

        JMenu slideMenu = new JMenu("幻灯片");
        slideMenu.add(addSlideAction);
        slideMenu.add(duplicateSlideAction);
        slideMenu.add(deleteSlideAction);
        slideMenu.addSeparator();
        slideMenu.add(previousSlideAction);
        slideMenu.add(nextSlideAction);
        menuBar.add(slideMenu);

        JMenu insertMenu = new JMenu("插入");
        insertMenu.add(textEditing.getInsertAction());
        insertMenu.add(insertPictureAction);
        insertMenu.addSeparator();
        shapeDrawing.addToMenu(insertMenu);
        menuBar.add(insertMenu);

        JMenu showMenu = new JMenu("放映");
        showMenu.add(startShowAction);
        showMenu.add(startShowFromCurrentAction);
        menuBar.add(showMenu);
        return menuBar;
    }

    /** 文稿、文字和图形各占一行，在较窄的窗口里也能使用样式控件。 */
    private JPanel createToolBars() {
        JToolBar toolBar = createToolBar();
        toolBar.add(newDocumentAction);
        toolBar.addSeparator(new Dimension(12, 1));
        toolBar.add(addSlideAction);
        toolBar.addSeparator(new Dimension(12, 1));
        toolBar.add(previousSlideAction);
        toolBar.add(nextSlideAction);
        toolBar.addSeparator(new Dimension(12, 1));
        toolBar.add(insertPictureAction);

        JToolBar text = createToolBar();
        text.add(textEditing.getInsertAction());
        textEditing.addStyleControls(text);

        JToolBar shapes = createToolBar();
        shapeDrawing.addToToolBar(shapes);
        JPanel toolBars = new JPanel(new GridLayout(0, 1));
        toolBars.add(toolBar);
        toolBars.add(text);
        toolBars.add(shapes);
        return toolBars;
    }

    private JToolBar createToolBar() {
        JToolBar toolBar = new JToolBar();
        toolBar.setFloatable(false);
        toolBar.setBackground(Color.WHITE);
        toolBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, DIVIDER),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)));
        return toolBar;
    }

    /** 创建单选的缩略图列表，页面较多时可垂直滚动。 */
    private JPanel createSidebar() {
        slideList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        slideList.setCellRenderer(new ThumbnailRenderer());
        slideList.setFixedCellHeight(106);
        slideList.setBackground(SIDEBAR);
        slideList.setBorder(BorderFactory.createEmptyBorder(2, 8, 8, 8));
        slideList.setTransferHandler(new SlideReorderHandler(slideList, this::moveSlide));
        slideList.setDropMode(DropMode.INSERT);
        slideList.setDragEnabled(true);
        installThumbnailActions();
        slideList.addListSelectionListener(event -> {
            // 等列表选中状态稳定后，再刷新画布和翻页控件。
            if (!event.getValueIsAdjusting()) {
                updateSelection();
            }
        });

        JScrollPane scrollPane = new JScrollPane(slideList,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(24);

        JLabel heading = new JLabel("页面");
        heading.setForeground(TEXT);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD));
        heading.setBorder(BorderFactory.createEmptyBorder(14, 15, 8, 8));
        heading.setLabelFor(slideList);

        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(226, 0));
        sidebar.setBackground(SIDEBAR);
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, DIVIDER));
        sidebar.add(heading, BorderLayout.NORTH);
        sidebar.add(scrollPane, BorderLayout.CENTER);
        return sidebar;
    }

    private void installThumbnailActions() {
        JPopupMenu menu = new JPopupMenu();
        menu.add(duplicateSlideAction);
        menu.add(deleteSlideAction);
        slideList.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                showPageMenu(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                showPageMenu(event);
            }

            private void showPageMenu(MouseEvent event) {
                if (!event.isPopupTrigger()) {
                    return;
                }
                int index = slideList.locationToIndex(event.getPoint());
                // 列表的空白位置也会返回最近的一项，需要同时检查缩略图范围。
                if (index < 0 || !slideList.getCellBounds(index, index).contains(event.getPoint())) {
                    return;
                }
                selectSlide(index);
                if (slideList.getSelectedIndex() == index) {
                    slideList.requestFocusInWindow();
                    menu.show(slideList, event.getX(), event.getY());
                }
            }
        });
        int shortcutMask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        slideList.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_D, shortcutMask), "duplicateSlide");
        slideList.getActionMap().put("duplicateSlide", duplicateSlideAction);
        // 点击缩略图切页后，粘贴仍应用到当前幻灯片。
        slideList.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_V, shortcutMask), "pasteObject");
        slideList.getActionMap().put("pasteObject", pasteObjectAction);
    }

    /** 左侧显示当前页和总页数，右侧显示文稿页面比例。 */
    private JPanel createStatusBar() {
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBackground(Color.WHITE);
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, DIVIDER),
                BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        pageStatus.setForeground(SECONDARY_TEXT);
        toolStatus.setForeground(SECONDARY_TEXT);
        JLabel aspectRatio = new JLabel("16:9");
        aspectRatio.setForeground(SECONDARY_TEXT);
        statusBar.add(pageStatus, BorderLayout.WEST);
        statusBar.add(toolStatus, BorderLayout.CENTER);
        statusBar.add(aspectRatio, BorderLayout.EAST);
        return statusBar;
    }

    /** 确认可以放弃当前更改后，换用新的文稿并定位到第一页。 */
    private void newDocument() {
        if (textEditing.finishEditing() && confirmDocumentChange()) {
            replaceDocument(new Presentation(), null);
        }
    }

    private void openDocument() {
        if (!textEditing.finishEditing()) {
            return;
        }
        Path path = chooseDocumentPath(false);
        if (path == null || !confirmDocumentChange()) {
            return;
        }
        try {
            Presentation presentation = PresentationFile.open(path);
            replaceDocument(presentation, path);
        } catch (IOException exception) {
            showDocumentError("无法打开文稿", exception);
        }
    }

    private void replaceDocument(Presentation presentation, Path path) {
        documentPath = path;
        history = new DocumentHistory(presentation);
        objectClipboard.clear();
        slideListModel = new SlideListModel(presentation);
        slideList.setModel(slideListModel);
        selectSlide(0);
        updateDocumentTitle();
        updateHistoryActions();
    }

    private boolean saveDocument(boolean saveAs) {
        if (!textEditing.finishEditing()) {
            return false;
        }
        Path path = documentPath;
        if (path == null || saveAs) {
            path = chooseDocumentPath(true);
            if (path == null || !confirmOverwrite(path)) {
                return false;
            }
        }
        try {
            PresentationFile.save(slideListModel.presentation, path);
            documentPath = path;
            history.markSaved();
            updateDocumentTitle();
            return true;
        } catch (IOException exception) {
            showDocumentError("无法保存文稿", exception);
            return false;
        }
    }

    private Path chooseDocumentPath(boolean saving) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(saving ? "保存文稿" : "打开文稿");
        chooser.setAcceptAllFileFilterUsed(false);
        String extension = PresentationFile.EXTENSION;
        chooser.setFileFilter(new FileNameExtensionFilter("Java 幻灯片 (*" + extension + ")", extension.substring(1)));
        if (documentPath != null) {
            chooser.setCurrentDirectory(documentPath.getParent().toFile());
            if (saving) {
                chooser.setSelectedFile(documentPath.toFile());
            }
        }
        int choice = saving ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        if (choice != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath();
        String name = path.getFileName().toString();
        return saving && !name.toLowerCase(Locale.ROOT).endsWith(extension)
                ? path.resolveSibling(name + extension) : path;
    }

    /** 导出只读的页面图像，正在编辑的文字在确认导出后提交。 */
    private void exportCurrentSlide() {
        Slide slide = canvas.getSlide();
        if (slide == null) {
            return;
        }
        int pageNumber = slideList.getSelectedIndex() + 1;
        Path path = choosePngPath(pageNumber);
        if (path == null) {
            return;
        }
        if (Files.isDirectory(path)) {
            showDocumentError("无法导出 PNG", new IOException("请选择文件名作为导出目标。"));
            return;
        }
        if (!confirmOverwrite(path) || !textEditing.finishEditing()) {
            return;
        }
        try {
            SlidePngFile.write(slide, path);
            JOptionPane.showMessageDialog(this, "已导出第 " + pageNumber + " 页。\n" + path,
                    "导出完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException exception) {
            showDocumentError("无法导出 PNG", exception);
        }
    }

    private Path choosePngPath(int pageNumber) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("导出当前页为 PNG");
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("PNG 图片 (*.png)", "png"));
        if (documentPath != null) {
            chooser.setCurrentDirectory(documentPath.getParent().toFile());
        }
        String defaultName = "第" + pageNumber + "页.png";
        chooser.setSelectedFile(chooser.getCurrentDirectory().toPath().resolve(defaultName).toFile());
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath();
        String name = path.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith(".png") ? path : path.resolveSibling(name + ".png");
    }

    private boolean confirmOverwrite(Path path) {
        return !Files.exists(path) || JOptionPane.showConfirmDialog(this,
                "已存在同名文件「" + path.getFileName() + "」。要替换它吗？", "确认替换",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void showDocumentError(String title, IOException exception) {
        JOptionPane.showMessageDialog(this, exception.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }

    private void updateDocumentTitle() {
        String name = documentPath == null ? "未命名文稿" : documentPath.getFileName().toString();
        setTitle(name + (history.isModified() ? " *" : "") + " - Java 幻灯片");
    }

    /** 在当前页之后插入一张空白页，并将其选中。 */
    private void addSlide() {
        if (!textEditing.finishEditing()) {
            return;
        }
        int index = slideList.getSelectedIndex() + 1;
        applyEditResult(history.insertBlankSlide(index));
    }

    private void duplicateSlide() {
        int index = slideList.getSelectedIndex();
        if (index >= 0 && textEditing.finishEditing()) {
            applyEditResult(history.duplicateSlide(index));
        }
    }

    private void deleteSlide() {
        int index = slideList.getSelectedIndex();
        if (index >= 0 && slideListModel.getSize() > 1 && textEditing.finishEditing()) {
            applyEditResult(history.deleteSlide(index));
        }
    }

    private void deleteFocusedSelection() {
        if (slideList.isFocusOwner()) {
            deleteSlide();
        } else {
            objectInteraction.deleteSelected();
        }
    }

    /** 把拖放的插槽索引换算为移走原页后的最终页码。 */
    private boolean moveSlide(Slide slide, int slot) {
        int from = slideListModel.presentation.indexOf(slide);
        if (from < 0 || slot < 0 || slot > slideListModel.getSize()) {
            return false;
        }
        int to = slot > from ? slot - 1 : slot;
        if (from == to || !textEditing.finishEditing()) {
            return false;
        }
        applyEditResult(history.moveSlide(from, to));
        return true;
    }

    private void commitElementChange(MovableSlideElement previous, MovableSlideElement next) {
        history.changeElement(canvas.getSlide(), previous, next);
        canvas.setSelectedElement(next);
        updateAfterEdit();
    }

    private void copyObject() {
        MovableSlideElement selected = canvas.getSelectedElement();
        if (selected != null && canvas.getTextEditor() == null) {
            objectClipboard.copy(canvas.getSlide(), selected);
            updateClipboardActions();
        }
    }

    private void pasteObject() {
        if (canvas.getTextEditor() != null) {
            return;
        }
        MovableSlideElement pasted = objectClipboard.paste(canvas.getSlide());
        if (pasted != null) {
            textEditing.cancelPlacement();
            shapeDrawing.cancel();
            objectInteraction.cancelDrag();
            commitElementChange(null, pasted);
            canvas.requestFocusInWindow();
        }
    }

    private void updateClipboardActions() {
        boolean editingText = canvas.getTextEditor() != null;
        copyObjectAction.setEnabled(!editingText && canvas.getSelectedElement() != null);
        pasteObjectAction.setEnabled(!editingText && canvas.getSlide() != null && objectClipboard.hasObject());
    }

    private void commitLayerChange(MovableSlideElement element, int destination) {
        DocumentHistory.Result result = history.moveElement(canvas.getSlide(), element, destination);
        if (result != null) {
            applyEditResult(result);
        }
    }

    private void updateAfterEdit() {
        updateDocumentTitle();
        updateHistoryActions();
        slideList.repaint();
    }

    private void updateHistoryActions() {
        if (history != null) {
            boolean editingText = canvas.getTextEditor() != null;
            undoAction.setEnabled(history.canUndo() || editingText);
            redoAction.setEnabled(history.canRedo() && !editingText);
        }
    }

    private void navigateHistory(boolean undo) {
        if (!textEditing.finishEditing()) {
            return;
        }
        DocumentHistory.Result result = undo ? history.undo() : history.redo();
        if (result == null) {
            return;
        }

        textEditing.cancelPlacement();
        shapeDrawing.cancel();
        objectInteraction.cancelDrag();
        applyEditResult(result);
    }

    /** 等列表索引和选中项都更新后，再把主画布切到最终页面。 */
    private void applyEditResult(DocumentHistory.Result result) {
        ListSelectionModel selection = slideList.getSelectionModel();
        selection.setValueIsAdjusting(true);
        try {
            slideListModel.pagesChanged(result.fromPage(), result.toPage());
            selectSlide(result.selectedPage());
        } finally {
            selection.setValueIsAdjusting(false);
        }
        updateSelection();
        canvas.setSelectedElement(result.selectedElement() instanceof MovableSlideElement element ? element : null);
        canvas.repaint();
        updateAfterEdit();
    }

    private void startShow(int startPage) {
        if (!isEnabled() || startPage < 0 || !textEditing.finishEditing()) {
            return;
        }
        new SlideShowWindow(this, slideListModel.presentation, startPage).showFullScreen();
    }

    /** 从本地读取图片，成功后才把它加入当前页。 */
    private void insertPicture() {
        if (canvas.getSlide() == null || !textEditing.finishEditing()) {
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("插入图片");
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("图片（PNG、JPEG、GIF、BMP）",
                "png", "jpg", "jpeg", "gif", "bmp"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        BufferedImage image;
        try {
            image = ImageIO.read(chooser.getSelectedFile());
            if (image == null) {
                throw new IOException("无法识别图片格式");
            }
        } catch (IOException exception) {
            JOptionPane.showMessageDialog(this, "无法读取所选图片。请选择有效的 PNG、JPEG、GIF 或 BMP 文件。",
                    "插入图片失败", JOptionPane.ERROR_MESSAGE);
            return;
        }

        shapeDrawing.cancel();
        textEditing.cancelPlacement();
        commitElementChange(null, new PictureElement(image));
    }

    private boolean prepareDrawing() {
        if (!textEditing.finishEditing()) {
            return false;
        }
        textEditing.cancelPlacement();
        return true;
    }

    private void selectAdjacentSlide(int offset) {
        int index = slideList.getSelectedIndex() + offset;
        // 第一页和最后一页是翻页边界。
        if (index >= 0 && index < slideListModel.getSize()) {
            selectSlide(index);
        }
    }

    /** 通过列表选择事件切换当前页，并滚动到对应的缩略图。 */
    private void selectSlide(int index) {
        slideList.setSelectedIndex(index);
        slideList.ensureIndexIsVisible(index);
    }

    /** 根据列表选中项更新画布、页码和翻页操作的启用状态。 */
    private void updateSelection() {
        Slide selected = slideList.getSelectedValue();
        if (selected != canvas.getSlide()) {
            if (!textEditing.finishEditing()) {
                // 草稿无法提交时仍停留在它所属的页面。
                slideList.setSelectedValue(canvas.getSlide(), true);
                return;
            }
            canvas.setSlide(selected);
            textEditing.slideSelected(selected);
            shapeDrawing.slideSelected(selected);
        }
        int index = slideList.getSelectedIndex();
        int count = slideListModel.getSize();
        // 模型索引从 0 开始，界面显示的页码从 1 开始。
        pageStatus.setText(index < 0 ? "共 " + count + " 页"
                : "第 " + (index + 1) + " 页 / 共 " + count + " 页");
        previousSlideAction.setEnabled(index > 0);
        nextSlideAction.setEnabled(index >= 0 && index < count - 1);
        duplicateSlideAction.setEnabled(selected != null);
        deleteSlideAction.setEnabled(selected != null && count > 1);
        exportPngAction.setEnabled(selected != null);
        insertPictureAction.setEnabled(selected != null);
        startShowAction.setEnabled(selected != null);
        startShowFromCurrentAction.setEnabled(selected != null);
        updateClipboardActions();
    }

    private void closeEditor() {
        if (textEditing.finishEditing() && confirmDocumentChange()) {
            dispose();
        }
    }

    /** 切换或关闭文稿前，可保存、放弃更改或取消当前操作。 */
    private boolean confirmDocumentChange() {
        if (history == null || !history.isModified()) {
            return true;
        }
        String[] options = {"保存", "不保存", "取消"};
        int choice = JOptionPane.showOptionDialog(this, "要保存当前文稿的更改吗？", "未保存的更改",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        return choice == 1 || (choice == 0 && saveDocument(false));
    }

    /** 将显示名称、菜单快捷键和执行代码绑定到一个 Swing 操作。 */
    private static Action createAction(String name, KeyStroke shortcut, Runnable command) {
        Action action = new AbstractAction(name) {
            @Override
            public void actionPerformed(ActionEvent event) {
                command.run();
            }
        };
        action.putValue(Action.ACCELERATOR_KEY, shortcut);
        return action;
    }

    /** 将文稿中的页面直接提供给 Swing 列表。 */
    private static final class SlideListModel extends AbstractListModel<Slide> {
        private final Presentation presentation;

        private SlideListModel(Presentation presentation) {
            this.presentation = presentation;
        }

        @Override
        public int getSize() {
            return presentation.getSlideCount();
        }

        @Override
        public Slide getElementAt(int index) {
            return presentation.getSlide(index);
        }

        private void pagesChanged(int from, int to) {
            if (from < 0) {
                fireIntervalAdded(this, to, to);
            } else if (to < 0) {
                fireIntervalRemoved(this, from, from);
            } else if (from != to) {
                // 拖动后，中间各页的缩略图与页码也会跟着移动。
                fireContentsChanged(this, Math.min(from, to), Math.max(from, to));
            }
        }

    }

    /** 列表重复使用同一个渲染器来显示每页的页码、缩略图和选中状态。 */
    private static final class ThumbnailRenderer extends JPanel implements ListCellRenderer<Slide> {
        private final JLabel slideNumber = new JLabel("", SwingConstants.CENTER);
        private final SlideCanvas thumbnail = new SlideCanvas();
        private final Border normalBorder = createCellBorder(SIDEBAR);
        private final Border selectedBorder = createCellBorder(SELECTION_BORDER);

        private ThumbnailRenderer() {
            super(new BorderLayout(5, 0));
            slideNumber.setPreferredSize(new Dimension(30, 0));
            thumbnail.setOpaque(false);
            add(slideNumber, BorderLayout.WEST);
            add(thumbnail, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Slide> list, Slide slide,
                int index, boolean selected, boolean cellHasFocus) {
            setBackground(selected ? SELECTION : SIDEBAR);
            setBorder(selected ? selectedBorder : normalBorder);
            slideNumber.setText(Integer.toString(index + 1));
            slideNumber.setForeground(selected ? TEXT : SECONDARY_TEXT);
            thumbnail.setSlide(slide);
            return this;
        }

        private static Border createCellBorder(Color outline) {
            return BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(outline),
                    BorderFactory.createEmptyBorder(5, 3, 5, 9));
        }
    }
}
