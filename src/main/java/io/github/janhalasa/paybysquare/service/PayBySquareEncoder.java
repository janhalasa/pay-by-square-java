package io.github.janhalasa.paybysquare.service;

import org.tukaani.xz.LZMA2Options;

import org.tukaani.xz.LZMAOutputStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

public class PayBySquareEncoder {

    // Base32hex Alphabet: 0-9 A-V
    private static final char[] BASE32_HEX = "0123456789ABCDEFGHIJKLMNOPQRSTUV".toCharArray();

    // The size is stored as a 2-byte unsigned integer
    private static final int MAX_DECOMPRESSED_SIZE = 65535;

    // 5 bytes of properties + 8 bytes of size
    private static final int LZMA_HEADER_SIZE = 13;

    public String encode(String dataSequence) throws IOException {
        byte[] dataBytes = dataSequence.getBytes(StandardCharsets.UTF_8);

        int decompressedSize = Integer.BYTES + dataBytes.length; // CRC32 + data
        if (decompressedSize > MAX_DECOMPRESSED_SIZE) {
            throw new IllegalArgumentException("Data too long: " + decompressedSize
                    + " bytes including the checksum, maximum is " + MAX_DECOMPRESSED_SIZE);
        }

        // 1. Concatenate [CRC32 (4 bytes LE)] + [Data]
        CRC32 crc = new CRC32();
        crc.update(dataBytes);
        byte[] toCompress = ByteBuffer.allocate(decompressedSize).order(ByteOrder.LITTLE_ENDIAN)
                .putInt((int) crc.getValue())
                .put(dataBytes)
                .array();

        // 2. Compress LZMA
        // Spec: LC=3, LP=0, PB=2 (the library defaults), Dict=128KB
        LZMA2Options options = new LZMA2Options();
        options.setDictSize(128 * 1024);

        ByteArrayOutputStream lzmaBuffer = new ByteArrayOutputStream();
        try (LZMAOutputStream lzmaOut = new LZMAOutputStream(lzmaBuffer, options, decompressedSize)) {
            lzmaOut.write(toCompress);
        }
        byte[] lzma = lzmaBuffer.toByteArray();

        // 3. Replace the .lzma header with the by square header and the 2-byte decompressed size
        int lzmaLength = lzma.length - LZMA_HEADER_SIZE;
        byte[] binaryData = ByteBuffer.allocate(2 * Short.BYTES + lzmaLength).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) 0) // BySquareType(4)|Version(4)|DocumentType(4)|Reserved(4), all zeros
                .putShort((short) decompressedSize)
                .put(lzma, LZMA_HEADER_SIZE, lzmaLength)
                .array();

        // 4. Base32hex Encode
        return base32HexEncode(binaryData);
    }

    private String base32HexEncode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        int buffer = 0;
        int bitsLeft = 0;

        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                sb.append(BASE32_HEX[index]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            sb.append(BASE32_HEX[index]);
        }
        return sb.toString();
    }
}
