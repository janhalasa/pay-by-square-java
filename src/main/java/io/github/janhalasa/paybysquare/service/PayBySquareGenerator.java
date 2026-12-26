package io.github.janhalasa.paybysquare.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import io.github.janhalasa.paybysquare.model.PayBySquareDocument;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

public class PayBySquareGenerator {

    // Dimensions of the logo in frame.txt
    private static final double FRAME_WIDTH = 146.99;
    private static final double FRAME_HEIGHT = 172.26;
    private static final double FRAME_LINE_WIDTH = 2.48;

    private final PayBySquareSerializer serializer = new PayBySquareSerializer();
    private final PayBySquareEncoder encoder = new PayBySquareEncoder();

    public String generateString(PayBySquareDocument document) throws IOException {
        String serialized = serializer.serialize(document);
        return encoder.encode(serialized);
    }

    public byte[] generateQrCode(PayBySquareDocument document, int size) throws IOException, WriterException {
        return generateQrCode(document, size, false);
    }

    /**
     * @param size size of the QR code in pixels, including its white border
     * @param generateQrCodeFrame whether to draw the "PAY by square" logo frame around the QR code.
     *                            The frame is added to the size, so the image is about 4 % wider and 21 % higher.
     */
    public byte[] generateQrCode(PayBySquareDocument document, int size, boolean generateQrCodeFrame)
            throws IOException, WriterException {
        String code = generateString(document);
        return generateQrCodeFromCode(code, size, generateQrCodeFrame);
    }

    public byte[] generateQrCodeFromCode(String code, int size) throws IOException, WriterException {
        return generateQrCodeFromCode(code, size, false);
    }

    /** See {@link #generateQrCode(PayBySquareDocument, int, boolean)} for the parameters. */
    public byte[] generateQrCodeFromCode(String code, int size, boolean generateQrCodeFrame)
            throws IOException, WriterException {
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8"); // Content is Base32, so ASCII, but UTF-8 is safe default
        hints.put(EncodeHintType.MARGIN, 4); // White border required by the QR standard, in modules

        BitMatrix bitMatrix = qrCodeWriter.encode(code, BarcodeFormat.QR_CODE, size, size, hints);

        int width = bitMatrix.getWidth();
        int height = bitMatrix.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_BINARY);
        WritableRaster raster = image.getRaster();
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                row[x] = bitMatrix.get(x, y) ? 0 : 1; // 0 = black, 1 = white
            }
            raster.setPixels(0, y, width, 1, row);
        }

        if (generateQrCodeFrame) {
            image = addFrame(image);
        }

        ByteArrayOutputStream pngOutputStream = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", pngOutputStream);
        return pngOutputStream.toByteArray();
    }

    private static BufferedImage addFrame(BufferedImage qrCode) throws IOException {
        // Rounded up, so that the frame never covers the white border of the QR code
        int line = (int) Math.ceil(qrCode.getWidth() * FRAME_LINE_WIDTH / (FRAME_WIDTH - 2 * FRAME_LINE_WIDTH));
        int width = qrCode.getWidth() + 2 * line;
        double scale = width / FRAME_WIDTH;
        int height = (int) Math.ceil(FRAME_HEIGHT * scale);

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.drawImage(qrCode, line, line, null);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.scale(scale, scale);
        drawFrame(graphics);
        graphics.dispose();
        return image;
    }

    /**
     * Draws frame.txt - vector paths of the logo from page 2 of the by square logo manual 1.0.4.
     * Every line is one shape: its RGB color followed by SVG path commands.
     */
    private static void drawFrame(Graphics2D graphics) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                PayBySquareGenerator.class.getResourceAsStream("frame.txt"), StandardCharsets.US_ASCII))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] tokens = line.split(" ");
                Path2D path = new Path2D.Double(Path2D.WIND_NON_ZERO);
                int i = 1;
                while (i < tokens.length) {
                    String command = tokens[i++];
                    double[] p = new double[6];
                    int count = command.equals("C") ? 6 : command.equals("Z") ? 0 : 2;
                    for (int j = 0; j < count; j++) {
                        p[j] = Double.parseDouble(tokens[i++]);
                    }
                    switch (command) {
                        case "M": path.moveTo(p[0], p[1]); break;
                        case "L": path.lineTo(p[0], p[1]); break;
                        case "C": path.curveTo(p[0], p[1], p[2], p[3], p[4], p[5]); break;
                        case "Z": path.closePath(); break;
                        default: throw new IOException("Unknown path command: " + command);
                    }
                }
                graphics.setColor(new Color(Integer.parseInt(tokens[0], 16)));
                graphics.fill(path);
            }
        }
    }
}
