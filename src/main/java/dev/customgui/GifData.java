package dev.customgui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import org.w3c.dom.Node;

final class GifData {
    record Frame(BufferedImage image, int delay) {}

    static Node child(Node n, String name) {
        for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling())
            if (c.getNodeName().equals(name))
                return c;
        throw new IllegalArgumentException(name);
    }

    static String attr(Node n, String k) {
        return n.getAttributes().getNamedItem(k).getNodeValue();
    }

    static int num(Node n, String k) {
        return Integer.parseInt(attr(n, k));
    }

    static java.util.List<Frame> decode(byte[] b) throws IOException {
        if (b.length > 8 * 1024 * 1024 || b.length < 13 || !(new String(b, 0, 6, java.nio.charset.StandardCharsets.US_ASCII).matches("GIF8[79]a")))
            throw new IOException("GIF 형식 오류");
        var reader = ImageIO.getImageReadersByFormatName("gif").next();
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
            reader.setInput(in);
            Node screen = child(reader.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
            int w = num(screen, "logicalScreenWidth"), h = num(screen, "logicalScreenHeight");
            if (w < 1 || h < 1 || w > 1024 || h > 1024)
                throw new IOException("GIF 크기 초과");
            int count = reader.getNumImages(true);
            if (count < 1 || count > 600)
                throw new IOException("GIF 프레임 한도 초과: " + count + " / 600");
            double scale = Math.min(1.0, Math.sqrt(8_000_000.0 / ((long) w * h * count)));
            int ow = Math.max(1, (int)(w * scale)), oh = Math.max(1, (int)(h * scale));
            var out = new ArrayList<Frame>();
            BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int i = 0; i < count; i++) {
                Node meta = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                Node desc = child(meta, "ImageDescriptor"), ctl = child(meta, "GraphicControlExtension");
                int x = num(desc, "imageLeftPosition"), y = num(desc, "imageTopPosition"), fw = num(desc, "imageWidth"), fh = num(desc,
                    "imageHeight");
                if (x < 0 || y < 0 || fw < 1 || fh < 1 || x + fw > w || y + fh > h)
                    throw new IOException("GIF 영역 오류");
                String disposal = attr(ctl, "disposalMethod");
                BufferedImage before = copy(canvas);
                Graphics2D g = canvas.createGraphics();
                g.drawImage(reader.read(i), x, y, null);
                g.dispose();
                out.add(new Frame(resize(canvas, ow, oh), Math.max(20, num(ctl, "delayTime") * 10)));
                if (disposal.equals("restoreToPrevious"))
                    canvas = before;
                else if (disposal.equals("restoreToBackgroundColor")) {
                    g = canvas.createGraphics();
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(x, y, fw, fh);
                    g.dispose();
                }
            }
            return out;
        } catch (RuntimeException e) {
            throw new IOException("GIF 오류", e);
        } finally {
            reader.dispose();
        }
    }

    static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return dst;
    }

    static BufferedImage copy(BufferedImage src) {
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    static byte[] firstPng(byte[] b) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(decode(b).get(0).image(), "png", out);
        return out.toByteArray();
    }
}
