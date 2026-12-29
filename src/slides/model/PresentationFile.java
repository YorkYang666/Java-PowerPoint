package slides.model;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** 将可编辑文稿保存为带版本号的 ZIP 容器，图片以无损 PNG 嵌入。 */
public final class PresentationFile {
    public static final String EXTENSION = ".jslides";
    private static final String MANIFEST = "presentation.dat";
    private static final int MAGIC = 0x4A534C44; // JSLD
    private static final int VERSION = 3;
    private static final int TEXT = 1;
    private static final int SHAPE = 2;
    private static final int PICTURE = 3;
    private static final double EDGE_TOLERANCE = 1e-7;

    private PresentationFile() {
    }

    /** 先完整写入同目录临时文件，再替换目标文稿。 */
    public static void save(Presentation presentation, Path path) throws IOException {
        Path target = path.toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), ".jslides-", ".tmp");
        try {
            writeArchive(presentation, temporary);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void writeArchive(Presentation presentation, Path path) throws IOException {
        List<PictureElement> pictures = new ArrayList<>();
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))) {
            zip.putNextEntry(new ZipEntry(MANIFEST));
            DataOutputStream data = new DataOutputStream(zip);
            data.writeInt(MAGIC);
            data.writeInt(VERSION);
            data.writeInt(presentation.getSlideCount());
            for (int index = 0; index < presentation.getSlideCount(); index++) {
                List<SlideElement> elements = presentation.getSlide(index).getElements();
                data.writeInt(elements.size());
                for (SlideElement element : elements) {
                    writeElement(data, element, pictures);
                }
            }
            data.flush();
            zip.closeEntry();

            for (int index = 0; index < pictures.size(); index++) {
                zip.putNextEntry(new ZipEntry(imageName(index)));
                if (!ImageIO.write(pictures.get(index).getImage(), "png", zip)) {
                    throw new IOException("无法编码文稿中的图片。");
                }
                zip.closeEntry();
            }
        }
    }

    private static void writeElement(DataOutputStream data, SlideElement element, List<PictureElement> pictures)
            throws IOException {
        if (element instanceof TextBox text) {
            data.writeByte(TEXT);
            Rectangle2D bounds = text.getBounds();
            data.writeDouble(bounds.getX());
            data.writeDouble(bounds.getY());
            data.writeDouble(text.getWidth());
            data.writeBoolean(text.hasFixedWidth());
            data.writeDouble(text.getMinimumHeight());
            Font font = text.getFont();
            data.writeUTF(font.getName());
            data.writeInt(font.getStyle());
            data.writeInt(font.getSize());
            data.writeInt(text.getColor().getRGB());
            byte[] utf8 = text.getText().getBytes(StandardCharsets.UTF_8);
            data.writeInt(utf8.length);
            data.write(utf8);
        } else if (element instanceof ShapeElement shape) {
            data.writeByte(SHAPE);
            data.writeUTF(shape.getKind().name());
            writePoint(data, shape.getStart());
            writePoint(data, shape.getEnd());
            Color fill = shape.getFill();
            data.writeBoolean(fill != null);
            if (fill != null) {
                data.writeInt(fill.getRGB());
            }
            data.writeInt(shape.getOutline().getRGB());
            data.writeUTF(shape.getLineStyle().name());
            data.writeInt(shape.getLineWidth());
        } else if (element instanceof PictureElement picture) {
            data.writeByte(PICTURE);
            Rectangle2D bounds = picture.getBounds();
            data.writeDouble(bounds.getX());
            data.writeDouble(bounds.getY());
            data.writeDouble(bounds.getWidth());
            data.writeDouble(bounds.getHeight());
            data.writeInt(pictures.size());
            pictures.add(picture);
        } else {
            throw new IOException("文稿中有无法保存的对象。");
        }
    }

    private static void writePoint(DataOutputStream data, Point2D point) throws IOException {
        data.writeDouble(point.getX());
        data.writeDouble(point.getY());
    }

    /** 新建并完整读取文稿，调用方可以在读取成功后再切换当前页面。 */
    public static Presentation open(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile());
                DataInputStream data = new DataInputStream(new BufferedInputStream(openEntry(zip, MANIFEST)))) {
            if (data.readInt() != MAGIC) {
                throw new IOException("无法识别文稿格式。");
            }
            int version = data.readInt();
            if (version < 1 || version > VERSION) {
                throw new IOException("当前程序不支持该文稿版本。");
            }

            int pageCount = data.readInt();
            if (pageCount < 1) {
                throw new IOException("文稿至少需要一张页面。");
            }
            Presentation presentation = new Presentation();
            for (int index = 0; index < pageCount; index++) {
                if (index > 0) {
                    presentation.insertBlankSlide(index);
                }
                Slide slide = presentation.getSlide(index);
                int elementCount = data.readInt();
                if (elementCount < 0) {
                    throw new IOException("页面对象数量无效。");
                }
                for (int element = 0; element < elementCount; element++) {
                    slide.addElement(readElement(data, zip, version));
                }
            }
            if (data.read() != -1) {
                throw new IOException("文稿含有无法识别的数据。");
            }
            return presentation;
        } catch (EOFException exception) {
            throw new IOException("文稿内容不完整。", exception);
        } catch (IllegalArgumentException exception) {
            throw new IOException("文稿中的对象数据无效。", exception);
        }
    }

    private static SlideElement readElement(DataInputStream data, ZipFile zip, int version) throws IOException {
        return switch (data.readUnsignedByte()) {
            case TEXT -> readText(data);
            case SHAPE -> readShape(data, version);
            case PICTURE -> readPicture(data, zip);
            default -> throw new IOException("文稿含有未知的对象类型。");
        };
    }

    private static TextBox readText(DataInputStream data) throws IOException {
        Point2D origin = readPoint(data);
        double width = Math.min(Slide.WIDTH, readCoordinate(data, Slide.WIDTH));
        boolean fixed = data.readBoolean();
        double minimumHeight = Math.min(Slide.HEIGHT, readCoordinate(data, Slide.HEIGHT));
        String fontName = data.readUTF();
        int fontStyle = data.readInt();
        int fontSize = data.readInt();
        if (fontName.isBlank() || fontStyle < 0 || fontStyle > (Font.BOLD | Font.ITALIC)
                || fontSize < 1 || fontSize > Slide.HEIGHT) {
            throw new IOException("文字样式无效。");
        }
        Color color = new Color(data.readInt(), true);
        int length = data.readInt();
        if (length < 0) {
            throw new IOException("文字长度无效。");
        }
        byte[] utf8 = data.readNBytes(length);
        if (utf8.length != length) {
            throw new EOFException();
        }
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(utf8)).toString();
        return TextBox.restore(origin, width, text, new Font(fontName, fontStyle, fontSize), color,
                fixed, minimumHeight);
    }

    private static ShapeElement readShape(DataInputStream data, int version) throws IOException {
        ShapeElement.Kind kind = ShapeElement.Kind.valueOf(data.readUTF());
        Point2D start = readPoint(data);
        Point2D end = readPoint(data);
        Color fill = data.readBoolean() ? new Color(data.readInt(), true) : null;
        Color outline = new Color(data.readInt(), true);
        // 第一版的图形统一用实线，旧文稿也按实线恢复。
        ShapeElement.LineStyle lineStyle = version == 1 ? ShapeElement.LineStyle.SOLID
                : ShapeElement.LineStyle.valueOf(data.readUTF());
        // 旧文稿中的形状和直线都使用 2 像素线宽。
        int lineWidth = version >= 3 ? data.readInt() : ShapeElement.DEFAULT_LINE_WIDTH;
        double width = Math.abs(end.getX() - start.getX());
        double height = Math.abs(end.getY() - start.getY());
        boolean empty = kind == ShapeElement.Kind.LINE ? width == 0 && height == 0 : width == 0 || height == 0;
        if (empty || kind == ShapeElement.Kind.CIRCLE && Math.abs(width - height) > EDGE_TOLERANCE) {
            throw new IOException("图形尺寸无效。");
        }
        return new ShapeElement(kind, start.getX(), start.getY(), end.getX(), end.getY(),
                fill, outline, lineStyle, lineWidth);
    }

    private static PictureElement readPicture(DataInputStream data, ZipFile zip) throws IOException {
        Point2D origin = readPoint(data);
        double width = readCoordinate(data, Slide.WIDTH);
        double height = readCoordinate(data, Slide.HEIGHT);
        int imageIndex = data.readInt();
        if (width <= 0 || height <= 0 || origin.getX() + width > Slide.WIDTH + EDGE_TOLERANCE
                || origin.getY() + height > Slide.HEIGHT + EDGE_TOLERANCE || imageIndex < 0) {
            throw new IOException("图片位置或尺寸无效。");
        }
        try (InputStream imageData = openEntry(zip, imageName(imageIndex))) {
            BufferedImage image = ImageIO.read(imageData);
            if (image == null) {
                throw new IOException("无法读取文稿内的图片。");
            }
            return new PictureElement(image, new Rectangle2D.Double(origin.getX(), origin.getY(), width, height));
        }
    }

    private static Point2D readPoint(DataInputStream data) throws IOException {
        return new Point2D.Double(readCoordinate(data, Slide.WIDTH), readCoordinate(data, Slide.HEIGHT));
    }

    private static double readCoordinate(DataInputStream data, double limit) throws IOException {
        double value = data.readDouble();
        if (!Double.isFinite(value) || value < -EDGE_TOLERANCE || value > limit + EDGE_TOLERANCE) {
            throw new IOException("对象坐标或尺寸超出页面范围。");
        }
        return value;
    }

    private static InputStream openEntry(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null || entry.isDirectory()) {
            throw new IOException("文稿缺少页面数据或图片。");
        }
        return zip.getInputStream(entry);
    }

    private static String imageName(int index) {
        return "images/" + index + ".png";
    }
}
