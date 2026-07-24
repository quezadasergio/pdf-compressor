package com.pdfcompressor;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * Comprime PDFs recomprimiendo imágenes embebidas según la calidad indicada
 * y guardando el documento con compresión de flujos.
 */
public final class PdfCompressor {

    private PdfCompressor() {
    }

    public record Result(Path outputPath, long originalBytes, long compressedBytes) {
        public double ratioPercent() {
            if (originalBytes <= 0) {
                return 100.0;
            }
            return (compressedBytes * 100.0) / originalBytes;
        }
    }

    public static Path compressedSibling(Path input) {
        String fileName = input.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : ".pdf";
        return input.resolveSibling(base + "_compressed" + ext);
    }

    public static Result compress(Path input, Path output, float quality) throws IOException {
        if (quality < 0.05f || quality > 1.0f) {
            throw new IllegalArgumentException("La calidad debe estar entre 0.05 y 1.0");
        }

        long originalBytes = Files.size(input);
        float scale = scaleForQuality(quality);

        try (PDDocument document = Loader.loadPDF(input.toFile())) {
            Set<COSName> visited = new HashSet<>();
            for (PDPage page : document.getPages()) {
                compressResources(document, page.getResources(), quality, scale, visited);
            }

            document.getDocumentInformation().setProducer("PDF Compressor");
            document.setAllSecurityToBeRemoved(true);
            document.save(output.toFile());
        }

        long compressedBytes = Files.size(output);
        return new Result(output, originalBytes, compressedBytes);
    }

    private static float scaleForQuality(float quality) {
        // Calidad baja → más reducción de resolución; calidad alta → mantiene tamaño.
        if (quality >= 0.85f) {
            return 1.0f;
        }
        if (quality >= 0.60f) {
            return 0.85f;
        }
        if (quality >= 0.40f) {
            return 0.70f;
        }
        if (quality >= 0.25f) {
            return 0.55f;
        }
        return 0.40f;
    }

    private static void compressResources(
            PDDocument document,
            PDResources resources,
            float quality,
            float scale,
            Set<COSName> visited
    ) throws IOException {
        if (resources == null) {
            return;
        }

        for (COSName name : resources.getXObjectNames()) {
            PDXObject xObject = resources.getXObject(name);
            if (xObject instanceof PDImageXObject image) {
                // Evita recomprimir la misma imagen compartida varias veces por nombre de recurso.
                COSName key = COSName.getPDFName(System.identityHashCode(image.getCOSObject()) + ":" + name.getName());
                if (!visited.add(key)) {
                    continue;
                }
                PDImageXObject compressed = recompressImage(document, image, quality, scale);
                if (compressed != null) {
                    resources.put(name, compressed);
                }
            } else if (xObject instanceof PDFormXObject form) {
                compressResources(document, form.getResources(), quality, scale, visited);
            }
        }
    }

    private static PDImageXObject recompressImage(
            PDDocument document,
            PDImageXObject image,
            float quality,
            float scale
    ) throws IOException {
        BufferedImage buffered = image.getImage();
        if (buffered == null) {
            return null;
        }

        BufferedImage rgb = toRgb(buffered);
        BufferedImage scaled = scaleImage(rgb, scale);
        byte[] jpegBytes = encodeJpeg(scaled, quality);

        long originalLength = image.getCOSObject().getInt(COSName.LENGTH, Integer.MAX_VALUE);
        if (jpegBytes.length >= originalLength && scale >= 0.999f) {
            return null;
        }

        try (InputStream in = new ByteArrayInputStream(jpegBytes)) {
            return JPEGFactory.createFromStream(document, in);
        }
    }

    private static BufferedImage toRgb(BufferedImage source) {
        if (source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }
        BufferedImage rgb = new BufferedImage(
                source.getWidth(),
                source.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }

    private static BufferedImage scaleImage(BufferedImage source, float scale) {
        if (scale >= 0.999f) {
            return source;
        }
        int width = Math.max(1, Math.round(source.getWidth() * scale));
        int height = Math.max(1, Math.round(source.getHeight() * scale));
        if (width == source.getWidth() && height == source.getHeight()) {
            return source;
        }

        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return scaled;
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("No hay encoder JPEG disponible en esta JVM.");
        }

        ImageWriter writer = writers.next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        if (param.canWriteCompressed()) {
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(Math.max(0.05f, Math.min(1.0f, quality)));
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(image, null, null), param);
            writer.dispose();
            return baos.toByteArray();
        }
    }
}
