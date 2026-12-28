package slides.model;

import java.util.ArrayList;
import java.util.List;

/** 一份文稿按页序保存内容，创建时至少有一张空白页。 */
public final class Presentation {
    private final List<Slide> slides = new ArrayList<>();

    /** 创建一份含有一张空白页的文稿。 */
    public Presentation() {
        insertBlankSlide(0);
    }

    public int getSlideCount() {
        return slides.size();
    }

    /**
     * 读取指定位置的页面。
     *
     * @param index 从 0 开始的页面索引
     * @return 文稿中的页面对象
     */
    public Slide getSlide(int index) {
        return slides.get(index);
    }

    /**
     * 在指定位置插入一张新的空白页，后续页面依次后移。
     *
     * @param index 插入位置，等于当前页数时追加到文稿末尾
     */
    public void insertBlankSlide(int index) {
        insertSlide(index, new Slide());
    }

    int indexOf(Slide slide) {
        return slides.indexOf(slide);
    }

    void insertSlide(int index, Slide slide) {
        slides.add(index, slide);
    }

    void removeSlide(int index, Slide expected) {
        if (slides.size() <= 1 || slides.get(index) != expected) {
            throw new IllegalStateException("无法移除历史记录对应的页面。");
        }
        slides.remove(index);
    }
}
