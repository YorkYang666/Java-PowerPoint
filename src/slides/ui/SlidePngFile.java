package slides.ui;

import slides.model.Slide;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 将一页文稿以固定分辨率写成 PNG。 */
final class SlidePngFile {
    private static final int SCALE = 2;

    private SlidePngFile() {
    }

    static void write(Slide slide, Path target) throws IOException {
        BufferedImage image = new BufferedImage(
                Slide.WIDTH * SCALE, Slide.HEIGHT * SCALE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            // 从图片左上角绘制页面，只传入文稿中已经提交的元素。
            SlideCanvas.paintPage(graphics, new SlideViewport(0, 0, SCALE), slide.getElements());
        } finally {
            graphics.dispose();
        }

        // 先完整写入同目录的临时文件，避免编码中途失败时损坏原图。
        Path temporary = Files.createTempFile(target.getParent(), ".slide-png-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                if (!ImageIO.write(image, "png", output)) {
                    throw new IOException("无法编码 PNG 图片。");
                }
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
