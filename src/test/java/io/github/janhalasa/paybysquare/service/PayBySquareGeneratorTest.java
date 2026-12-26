package io.github.janhalasa.paybysquare.service;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import io.github.janhalasa.paybysquare.model.BankAccount;
import io.github.janhalasa.paybysquare.model.DirectDebit;
import io.github.janhalasa.paybysquare.model.DirectDebitScheme;
import io.github.janhalasa.paybysquare.model.DirectDebitType;
import io.github.janhalasa.paybysquare.model.MonthClassifier;
import io.github.janhalasa.paybysquare.model.PayBySquareDocument;
import io.github.janhalasa.paybysquare.model.Payment;
import io.github.janhalasa.paybysquare.model.PaymentOption;
import io.github.janhalasa.paybysquare.model.Periodicity;
import io.github.janhalasa.paybysquare.model.StandingOrder;
import org.junit.jupiter.api.Test;
import org.tukaani.xz.LZMAInputStream;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class PayBySquareGeneratorTest {

    @Test
    public void givenAllOptionsSet_whenGenerate_thenQrCodeGenerated() throws Exception {
        // 1. Create the Document
        PayBySquareDocument doc = new PayBySquareDocument();
        doc.setInvoiceId("INV-2023-001");
        doc.setBeneficiaryName("Ján Halaša");
        doc.setBeneficiaryAddress1("P. O. Hviezdoslava 843");
        doc.setBeneficiaryAddress2("Vyšný Kubín, Slovensko");

        // 2. Create a Payment
        Payment payment = new Payment();
        payment.setPaymentOptions(PaymentOption.PAYMENT_ORDER); // This is the default value, not necessary to be set
        payment.setAmount(new BigDecimal("123.45"));
        payment.setCurrencyCode(Payment.CURRENCY_EUR); // This is the default value, not necessary to be set
        payment.setPaymentDueDate(LocalDate.of(2026, 1, 31));
        payment.setVariableSymbol("1234567890");
        payment.setConstantSymbol("0008");
        payment.setSpecificSymbol("9999");
        payment.setOriginatorsReference("/VS12345/SS9999/KS0008");
        payment.setPaymentNote("Payment for Invoice 001 - Full Service");

        // 3. Add Bank Account (IBAN & BIC)
        BankAccount account = new BankAccount();
        account.setIban("SK3883300000002503144937");
        account.setBic("FIOZSKBAXXX");
        payment.addBankAccount(account);

        // 4. (Optional) Add Standing Order details
        StandingOrder so = new StandingOrder();
        so.setDay(15);
        so.setMonth(MonthClassifier.APRIL);
        so.setPeriodicity(Periodicity.MONTHLY);
        so.setLastDate(LocalDate.of(2025, 12, 31)); // Dec 31, 2025
        payment.setStandingOrder(so);

        // 5. (Optional) Add Direct Debit details
        DirectDebit dd = new DirectDebit();
        dd.setDirectDebitScheme(DirectDebitScheme.SEPA);
        dd.setDirectDebitType(DirectDebitType.ONE_OFF);
        dd.setVariableSymbol("1234567890");
        dd.setSpecificSymbol("1111");
        dd.setOriginatorsReference("MANDATE-001");
        dd.setMandateID("MND-102030");
        dd.setCreditorID("CID-998877");
        dd.setContractID("CTR-554433");
        dd.setMaxAmount(new BigDecimal(500));
        dd.setValidTillDate(LocalDate.of(2030, 1, 1));
        payment.setDirectDebit(dd);

        // Add the payment to the document
        doc.addPayment(payment);

        // 6. Generate the QR Code
        PayBySquareGenerator generator = new PayBySquareGenerator();

        // Generate raw PayBySquare string (LZMA compressed, Base32hex encoded)
        String stringCode = generator.generateString(doc);
        assertEquals(String.join("\t",
                "INV-2023-001", "1", // InvoiceID, PaymentsCount
                "7", "123.45", "EUR", "20260131", "1234567890", "0008", "9999", // 7 = all payment options
                "/VS12345/SS9999/KS0008", "Payment for Invoice 001 - Full Service",
                "1", "SK3883300000002503144937", "FIOZSKBAXXX", // BankAccounts
                "1", "15", "8", "m", "20251231", // StandingOrderExt
                "1", "1", "0", "1234567890", "1111", "MANDATE-001", // DirectDebitExt
                "MND-102030", "CID-998877", "CTR-554433", "500", "20300101",
                "Ján Halaša", "P. O. Hviezdoslava 843", "Vyšný Kubín, Slovensko", ""), decode(stringCode));

        // Generate PNG image
        byte[] qrImage = generator.generateQrCode(doc, 256); // 256x256 pixels
        assertEquals(stringCode, readQrCode(qrImage));
        assertEquals(stringCode, readQrCode(generator.generateQrCode(doc, 256, true)));
    }

    @Test
    public void givenSimplePaymentOptions_whenGenerate_thenQrCodeGenerated() throws Exception {
        // 1. Create the Document
        PayBySquareDocument doc = new PayBySquareDocument();
        doc.setBeneficiaryName("Ján Halaša");

        // 2. Create a Payment
        Payment payment = new Payment();
        payment.setAmount(new BigDecimal("123.45"));
        payment.setPaymentDueDate(LocalDate.of(2026, 1, 31));
        payment.setVariableSymbol("1234567890");
        payment.setConstantSymbol("0008");
        payment.setSpecificSymbol("9999");

        // 3. Add Bank Account (IBAN & BIC)
        BankAccount account = new BankAccount();
        account.setIban("SK3883300000002503144937");
        account.setBic("FIOZSKBAXXX");
        payment.addBankAccount(account);

        // Add the payment to the document
        doc.addPayment(payment);

        // 6. Generate the QR Code
        PayBySquareGenerator generator = new PayBySquareGenerator();

        // Generate raw PayBySquare string (LZMA compressed, Base32hex encoded)
        String stringCode = generator.generateString(doc);
        assertEquals(String.join("\t",
                "", "1", // InvoiceID, PaymentsCount
                "1", "123.45", "EUR", "20260131", "1234567890", "0008", "9999", "", "",
                "1", "SK3883300000002503144937", "FIOZSKBAXXX", // BankAccounts
                "0", "0", // StandingOrderExt, DirectDebitExt
                "Ján Halaša", "", "", ""), decode(stringCode));

        // Generate PNG image
        byte[] qrImage = generator.generateQrCode(doc, 256); // 256x256 pixels
        assertEquals(stringCode, readQrCode(qrImage));
        assertEquals(stringCode, readQrCode(generator.generateQrCode(doc, 256, true)));
    }

    @Test
    public void whenGenerateQrCode_thenItHasWhiteBorderOf4Modules() throws Exception {
        // Size 1 is too small, so the image gets the smallest possible size: 1 pixel per module
        byte[] png = new PayBySquareGenerator().generateQrCodeFromCode("0004", 1);
        BufferedImage image = readImage(png);

        int white = 0xFFFFFFFF;
        int black = 0xFF000000;
        int last = image.getWidth() - 1;
        for (int i = 0; i <= last; i++) {
            for (int border = 0; border < 4; border++) {
                assertEquals(white, image.getRGB(i, border), "top");
                assertEquals(white, image.getRGB(i, last - border), "bottom");
                assertEquals(white, image.getRGB(border, i), "left");
                assertEquals(white, image.getRGB(last - border, i), "right");
            }
        }
        assertEquals(black, image.getRGB(4, 4), "corner of the QR code");
    }

    @Test
    public void givenFrameEnabled_whenGenerateQrCode_thenLogoDrawnAroundUnchangedQrCode() throws Exception {
        PayBySquareGenerator generator = new PayBySquareGenerator();
        for (int size : new int[] { 1, 100, 256, 300, 1000 }) {
            BufferedImage plain = readImage(generator.generateQrCodeFromCode("0004", size, false));
            BufferedImage framed = readImage(generator.generateQrCodeFromCode("0004", size, true));

            // Proportions from the logo manual: 31.044 x 36.379 mm
            assertEquals(framed.getWidth() * 36.379 / 31.044, framed.getHeight(), 1.1);

            int line = (framed.getWidth() - plain.getWidth()) / 2;
            for (int y = 0; y < plain.getHeight(); y++) {
                for (int x = 0; x < plain.getWidth(); x++) {
                    // The rounded inner corners and antialiasing may only touch the outermost pixels
                    if (Math.min(x, y) > 0 && Math.max(x, y) < plain.getWidth() - 1) {
                        assertEquals(plain.getRGB(x, y), framed.getRGB(x + line, y + line), size + ": " + x + "," + y);
                    }
                }
            }
        }

        BufferedImage framed = readImage(generator.generateQrCodeFromCode("0004", 1000, true));
        int blue = 0xFF6FA4D7;
        int width = framed.getWidth();
        int middle = width / 2;
        assertEquals(blue, framed.getRGB(middle, 8), "top line");
        assertEquals(blue, framed.getRGB(8, middle), "left line");
        assertEquals(blue, framed.getRGB(width - 9, middle), "right line");
        assertEquals(blue, framed.getRGB(middle, width - 9), "bottom line");
        assertEquals(blue, framed.getRGB(width - 9, framed.getHeight() - 60), "card icon");
        assertEquals(0xFFFFFFFF, framed.getRGB(8, framed.getHeight() - 9), "background");
    }

    @Test
    public void givenFrameNotRequested_whenGenerateQrCode_thenNoFrame() throws Exception {
        PayBySquareGenerator generator = new PayBySquareGenerator();
        assertArrayEquals(generator.generateQrCodeFromCode("0004", 256, false),
                generator.generateQrCodeFromCode("0004", 256));
        assertEquals(256, readImage(generator.generateQrCodeFromCode("0004", 256)).getHeight());
    }

    /** Reverses the encoding process from the specification and returns the tab-separated data. */
    private static String decode(String code) throws IOException {
        // Base32hex; the padding bits at the end are ignored
        ByteBuffer binary = ByteBuffer.allocate(code.length() * 5 / 8).order(ByteOrder.LITTLE_ENDIAN);
        int buffer = 0;
        int bits = 0;
        for (char c : code.toCharArray()) {
            buffer = (buffer << 5) | Character.digit(c, 32);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                binary.put((byte) (buffer >> bits));
            }
        }
        binary.flip();

        assertEquals(0, binary.getShort(), "by square header");
        int size = Short.toUnsignedInt(binary.getShort());

        byte lzmaProperties = (2 * 5 + 0) * 9 + 3; // (PB * 5 + LP) * 9 + LC
        ByteArrayInputStream compressed = new ByteArrayInputStream(
                binary.array(), binary.position(), binary.remaining());
        byte[] checksumAndData;
        try (LZMAInputStream lzma = new LZMAInputStream(compressed, size, lzmaProperties, 128 * 1024)) {
            checksumAndData = lzma.readAllBytes();
        }

        CRC32 crc = new CRC32();
        crc.update(checksumAndData, 4, size - 4);
        int checksum = ByteBuffer.wrap(checksumAndData).order(ByteOrder.LITTLE_ENDIAN).getInt();
        assertEquals((int) crc.getValue(), checksum, "CRC32");

        return new String(checksumAndData, 4, size - 4, StandardCharsets.UTF_8);
    }

    private static BufferedImage readImage(byte[] png) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    private static String readQrCode(byte[] png) throws Exception {
        BufferedImage image = readImage(png);
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                new RGBLuminanceSource(width, height, pixels)))).getText();
    }
}
