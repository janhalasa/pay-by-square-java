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

    public String encode(String dataSequence) throws IOException {
        byte[] dataBytes = dataSequence.getBytes(StandardCharsets.UTF_8);

        // 1. Calculate CRC32
        CRC32 crc = new CRC32();
        crc.update(dataBytes);
        int checksum = (int) crc.getValue();

        // 2. Concatenate [CRC32 (4 bytes LE)] + [Data]
        ByteArrayOutputStream crcAndData = new ByteArrayOutputStream();
        crcAndData.write(intToLE(checksum));
        crcAndData.write(dataBytes);
        byte[] toCompress = crcAndData.toByteArray();
        if (toCompress.length > MAX_DECOMPRESSED_SIZE) {
            throw new IllegalArgumentException("Data too long: " + toCompress.length
                    + " bytes including the checksum, maximum is " + MAX_DECOMPRESSED_SIZE);
        }

        // 3. Compress LZMA
        // Spec: LC=3, LP=0, PB=2 (the library defaults), Dict=128KB
        LZMA2Options options = new LZMA2Options();
        options.setDictSize(128 * 1024);

        ByteArrayOutputStream tempBuffer = new ByteArrayOutputStream();
        try (LZMAOutputStream lzmaOut = new LZMAOutputStream(tempBuffer, options, toCompress.length)) {
            lzmaOut.write(toCompress);
            lzmaOut.finish();
        }

        byte[] fullLzmaOutput = tempBuffer.toByteArray();
        // Strip the .lzma header: 5 bytes of properties + 8 bytes of size. The spec uses its own 2-byte size instead.
        int headerLen = 13;
        if (fullLzmaOutput.length < headerLen)
            throw new IOException("LZMA output too short");

        byte[] rawLzmaStream = new byte[fullLzmaOutput.length - headerLen];
        System.arraycopy(fullLzmaOutput, headerLen, rawLzmaStream, 0, rawLzmaStream.length);

        // 4. Prepend Decompressed Size (2 bytes LE)
        // Use the length of [CRC32 + Data]
        int decompressedSize = toCompress.length;

        ByteArrayOutputStream finalBinary = new ByteArrayOutputStream();
        finalBinary.write(shortToLE((short) decompressedSize));
        finalBinary.write(rawLzmaStream);

        byte[] binaryData = finalBinary.toByteArray();

        // 5. Prepend Custom Header (2 bytes)
        // BySquareType(4)|Version(4)|DocumentType(4)|Reserved(4)
        // 0000 | 0000 | 0000 | 0000 = 0x0000
        byte[] header = new byte[] { 0x00, 0x00 };

        ByteArrayOutputStream streamWithHeader = new ByteArrayOutputStream();
        streamWithHeader.write(header);
        streamWithHeader.write(binaryData);

        byte[] fullStream = streamWithHeader.toByteArray();

        // 6. Base32hex Encode
        return base32HexEncode(fullStream);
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

    private byte[] intToLE(int value) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
    }

    private byte[] shortToLE(short value) {
        return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value).array();
    }
}
