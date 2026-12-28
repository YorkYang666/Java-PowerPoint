package slides.ui;

import slides.model.Slide;

import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.TransferHandler;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.util.function.BiPredicate;

/** 用 Swing 的插入式拖放排序，同一次拖放只在松手时修改文稿。 */
@SuppressWarnings("serial")
final class SlideReorderHandler extends TransferHandler {
    private static final DataFlavor PAGE_FLAVOR = new DataFlavor(
            DataFlavor.javaJVMLocalObjectMimeType + ";class=" + DraggedPage.class.getName(), "缩略图页面");

    private final JList<Slide> slides;
    private final BiPredicate<Slide, Integer> movePage;

    SlideReorderHandler(JList<Slide> slides, BiPredicate<Slide, Integer> movePage) {
        this.slides = slides;
        this.movePage = movePage;
    }

    @Override
    public int getSourceActions(JComponent component) {
        return MOVE;
    }

    @Override
    protected Transferable createTransferable(JComponent component) {
        Slide page = slides.getSelectedValue();
        return page == null || slides.getModel().getSize() <= 1 ? null : new DraggedPage(slides, page);
    }

    @Override
    public boolean canImport(TransferSupport support) {
        if (!support.isDrop() || support.getComponent() != slides || !support.isDataFlavorSupported(PAGE_FLAVOR)
                || (support.getSourceDropActions() & MOVE) == 0) {
            return false;
        }
        support.setDropAction(MOVE);
        return true;
    }

    @Override
    public boolean importData(TransferSupport support) {
        if (!canImport(support) || !(support.getDropLocation() instanceof JList.DropLocation location)
                || !location.isInsert()) {
            return false;
        }
        try {
            DraggedPage dragged = (DraggedPage) support.getTransferable().getTransferData(PAGE_FLAVOR);
            // 只在同一个缩略图列表内重排，移动时不再从拖放源删除页面。
            return dragged.source() == slides && movePage.test(dragged.page(), location.getIndex());
        } catch (UnsupportedFlavorException | IOException exception) {
            return false;
        }
    }

    private record DraggedPage(JList<Slide> source, Slide page) implements Transferable {
        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{PAGE_FLAVOR};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return PAGE_FLAVOR.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return this;
        }
    }
}
