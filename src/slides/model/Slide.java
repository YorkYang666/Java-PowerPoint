package slides.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** 单页内容使用固定的逻辑坐标，元素按照从底到顶的顺序排列。 */
public final class Slide {
    // 页面尺寸使用逻辑坐标，画布按可用空间计算实际显示尺寸。
    public static final int WIDTH = 960;
    public static final int HEIGHT = 540;

    private final List<SlideElement> elements = new ArrayList<>();
    private final List<SlideElement> elementsView = Collections.unmodifiableList(elements);

    /**
     * 返回随页面内容更新的只读视图。
     *
     * @return 按绘制顺序排列的元素
     */
    public List<SlideElement> getElements() {
        return elementsView;
    }

    /** 复制本页的图层列表。页面编辑通过替换元素完成，副本可以独立修改。 */
    Slide copy() {
        Slide copy = new Slide();
        copy.elements.addAll(elements);
        return copy;
    }

    /**
     * 将新元素加入最上层，使它在已有元素之后绘制。
     *
     * @param element 要放入本页的非空元素
     */
    public void addElement(SlideElement element) {
        elements.add(Objects.requireNonNull(element));
    }

    /** 保留原来的绘制顺序，把已有元素换成编辑后的元素。 */
    public void replaceElement(SlideElement original, SlideElement replacement) {
        int index = elements.indexOf(original);
        if (index < 0) {
            throw new IllegalArgumentException("原元素不在当前页。");
        }
        elements.set(index, Objects.requireNonNull(replacement));
    }

    /** 从本页移除指定元素。 */
    public void removeElement(SlideElement element) {
        elements.remove(element);
    }

    /** 按记录中的层级应用对象变化，撤销删除时原样恢复绘制顺序。 */
    void applyElementChange(int index, SlideElement previous, SlideElement next) {
        if (previous == null) {
            elements.add(index, Objects.requireNonNull(next));
            return;
        }
        if (elements.get(index) != previous) {
            throw new IllegalStateException("历史记录对应的对象位置已改变。");
        }
        if (next == null) {
            elements.remove(index);
        } else {
            elements.set(index, next);
        }
    }

    /** 将指定对象移到最终图层索引，其他对象保持相对顺序。 */
    void moveElement(int from, int to, SlideElement expected) {
        Objects.checkIndex(to, elements.size());
        if (elements.get(from) != expected) {
            throw new IllegalStateException("历史记录对应的对象位置已改变。");
        }
        elements.add(to, elements.remove(from));
    }
}
