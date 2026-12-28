package slides.model;

import java.util.ArrayList;
import java.util.List;

/** 逐次记录一份文稿的修改，复用已有对象保存修改前后的状态。 */
public final class DocumentHistory {
    private final Presentation presentation;
    private final List<Edit> edits = new ArrayList<>();
    private int position;
    private int savedPosition;

    public DocumentHistory(Presentation presentation) {
        this.presentation = presentation;
    }

    public boolean canUndo() {
        return position > 0;
    }

    public boolean canRedo() {
        return position < edits.size();
    }

    public boolean isModified() {
        return position != savedPosition;
    }

    public void markSaved() {
        savedPosition = position;
    }

    public void insertBlankSlide(int index) {
        record(new PageInsertion(index, new Slide()));
    }

    /** 只有新对象表示插入，只有旧对象表示删除，两者都有表示替换。 */
    public void changeElement(Slide slide, SlideElement previous, SlideElement next) {
        if (previous == next) {
            return;
        }
        if (presentation.indexOf(slide) < 0) {
            throw new IllegalArgumentException("页面不属于当前文稿。");
        }
        int index = previous == null ? slide.getElements().size() : elementIndex(slide, previous);
        record(new ElementChange(slide, index, previous, next));
    }

    private int elementIndex(Slide slide, SlideElement element) {
        List<SlideElement> elements = slide.getElements();
        for (int index = 0; index < elements.size(); index++) {
            if (elements.get(index) == element) {
                return index;
            }
        }
        throw new IllegalArgumentException("对象不在当前页。");
    }

    private void record(Edit edit) {
        edit.apply(presentation, true);
        if (savedPosition > position) {
            // 撤销后进行了新修改，原重做分支上的保存点也随之失效。
            savedPosition = -1;
        }
        edits.subList(position, edits.size()).clear();
        edits.add(edit);
        position++;
    }

    public Result undo() {
        if (!canUndo()) {
            return null;
        }
        Result result = edits.get(position - 1).apply(presentation, false);
        position--;
        return result;
    }

    public Result redo() {
        if (!canRedo()) {
            return null;
        }
        Result result = edits.get(position).apply(presentation, true);
        position++;
        return result;
    }

    /** 用受影响的页面、页数变化和对象定位编辑界面。 */
    public record Result(int pageIndex, int pageCountChange, SlideElement selectedElement) {
    }

    private interface Edit {
        Result apply(Presentation presentation, boolean forward);
    }

    private record ElementChange(Slide slide, int index, SlideElement previous, SlideElement next) implements Edit {
        @Override
        public Result apply(Presentation presentation, boolean forward) {
            SlideElement replacement = forward ? next : previous;
            slide.applyElementChange(index, forward ? previous : next, replacement);
            return new Result(presentation.indexOf(slide), 0, replacement);
        }
    }

    private record PageInsertion(int index, Slide slide) implements Edit {
        @Override
        public Result apply(Presentation presentation, boolean forward) {
            if (forward) {
                presentation.insertSlide(index, slide);
            } else {
                presentation.removeSlide(index, slide);
            }
            return new Result(index, forward ? 1 : -1, null);
        }
    }
}
