package io.github.janhalasa.paybysquare.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import io.github.janhalasa.paybysquare.model.PayBySquareDocument;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

public class PayBySquareGenerator {

    private final PayBySquareSerializer serializer = new PayBySquareSerializer();
    private final PayBySquareEncoder encoder = new PayBySquareEncoder();

    public String generateString(PayBySquareDocument document) throws IOException {
        String serialized = serializer.serialize(document);
        return encoder.encode(serialized);
    }

    public byte[] generateQrCode(PayBySquareDocument document, int size) throws IOException, WriterException {
        String code = generateString(document);
        return generateQrCodeFromCode(code, size);
    }

    public byte[] generateQrCodeFromCode(String code, int size) throws IOException, WriterException {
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

        ByteArrayOutputStream pngOutputStream = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", pngOutputStream);
        return pngOutputStream.toByteArray();
    }
}
