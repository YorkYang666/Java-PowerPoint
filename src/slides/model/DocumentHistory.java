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

    public Result insertBlankSlide(int index) {
        return record(new PagePresenceChange(index, new Slide(), true));
    }

    public Result duplicateSlide(int index) {
        return record(new PagePresenceChange(index + 1, presentation.getSlide(index).copy(), true));
    }

    public Result deleteSlide(int index) {
        return presentation.getSlideCount() <= 1 ? null
                : record(new PagePresenceChange(index, presentation.getSlide(index), false));
    }

    public Result moveSlide(int from, int to) {
        return from == to ? null : record(new PageMove(from, to, presentation.getSlide(from)));
    }

    /** 只有新对象表示插入，只有旧对象表示删除，两者都有表示替换。 */
    public void changeElement(Slide slide, SlideElement previous, SlideElement next) {
        if (previous == next) {
            return;
        }
        requirePage(slide);
        int index = previous == null ? slide.getElements().size() : elementIndex(slide, previous);
        record(new ElementChange(slide, index, previous, next));
    }

    /** 保存对象的原图层和目标图层，相同位置无需产生历史记录。 */
    public Result moveElement(Slide slide, SlideElement element, int to) {
        requirePage(slide);
        int from = elementIndex(slide, element);
        return from == to ? null : record(new ElementMove(slide, element, from, to));
    }

    private void requirePage(Slide slide) {
        if (presentation.indexOf(slide) < 0) {
            throw new IllegalArgumentException("页面不属于当前文稿。");
        }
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

    private Result record(Edit edit) {
        Result result = edit.apply(presentation, true);
        if (savedPosition > position) {
            // 撤销后进行了新修改，原重做分支上的保存点也随之失效。
            savedPosition = -1;
        }
        edits.subList(position, edits.size()).clear();
        edits.add(edit);
        position++;
        return result;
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

    /**
     * 记录页面变化和操作后的选中目标。起点为 -1 表示插入，终点为 -1 表示移除。
     * 两个索引相同时只修改了页内对象。
     */
    public record Result(int fromPage, int toPage, int selectedPage, SlideElement selectedElement) {
    }

    private interface Edit {
        Result apply(Presentation presentation, boolean forward);
    }

    private record ElementChange(Slide slide, int index, SlideElement previous, SlideElement next) implements Edit {
        @Override
        public Result apply(Presentation presentation, boolean forward) {
            SlideElement replacement = forward ? next : previous;
            slide.applyElementChange(index, forward ? previous : next, replacement);
            int page = presentation.indexOf(slide);
            return new Result(page, page, page, replacement);
        }
    }

    private record ElementMove(Slide slide, SlideElement element, int from, int to) implements Edit {
        @Override
        public Result apply(Presentation presentation, boolean forward) {
            slide.moveElement(forward ? from : to, forward ? to : from, element);
            int page = presentation.indexOf(slide);
            return new Result(page, page, page, element);
        }
    }

    /** 插入、复制和删除都可以通过在原位置加回或移除同一页来撤销。 */
    private record PagePresenceChange(int index, Slide slide, boolean insertOnEdit) implements Edit {
        @Override
        public Result apply(Presentation presentation, boolean forward) {
            if (forward == insertOnEdit) {
                presentation.insertSlide(index, slide);
                return new Result(-1, index, index, null);
            }
            presentation.removeSlide(index, slide);
            // 撤销插入或复制时回到上一页，主动删除则优先选中下一页。
            int adjacent = insertOnEdit ? index - 1 : index;
            int selected = Math.max(0, Math.min(adjacent, presentation.getSlideCount() - 1));
            return new Result(index, -1, selected, null);
        }
    }

    private record PageMove(int from, int to, Slide slide) implements Edit {
        @Override
        public Result apply(Presentation presentation, boolean forward) {
            int source = forward ? from : to;
            int target = forward ? to : from;
            presentation.moveSlide(source, target, slide);
            return new Result(source, target, target, null);
        }
    }
}
