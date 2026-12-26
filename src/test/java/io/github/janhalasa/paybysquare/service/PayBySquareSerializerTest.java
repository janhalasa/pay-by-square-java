package io.github.janhalasa.paybysquare.service;

import io.github.janhalasa.paybysquare.model.DirectDebit;
import io.github.janhalasa.paybysquare.model.PayBySquareDocument;
import io.github.janhalasa.paybysquare.model.Payment;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PayBySquareSerializerTest {

    @Test
    void givenComplicatedDecimalNumberAsAmount_whenFormated_thenAllNumbersUsed() {
        String expected = "12345.1234";
        BigDecimal bd = new BigDecimal(expected);

        String result = PayBySquareSerializer.DECIMAL_FORMAT.format(bd);
        assertEquals(expected, result);
    }

    // Surefire runs the tests with the Slovak locale (see pom.xml), which would use a decimal comma by default.
    @Test
    void givenDecimalAmounts_whenSerialized_thenFormattedAccordingToSpec() {
        assertAmountsSerializedAs("0", "0");
        assertAmountsSerializedAs("0.05", "0.05");
        assertAmountsSerializedAs("100", "100.00");
        assertAmountsSerializedAs("123.45", "123.45");
        assertAmountsSerializedAs("1234567.89", "1234567.89"); // no grouping separator
        assertAmountsSerializedAs("1000", "1E+3"); // no scientific notation
        assertAmountsSerializedAs("0.123456789", "0.123456789"); // max 9 decimal places
    }

    private void assertAmountsSerializedAs(String expected, String amount) {
        DirectDebit directDebit = new DirectDebit();
        directDebit.setMaxAmount(new BigDecimal(amount));
        Payment payment = new Payment();
        payment.setAmount(new BigDecimal(amount));
        payment.setDirectDebit(directDebit);
        PayBySquareDocument document = new PayBySquareDocument();
        document.addPayment(payment);

        String[] fields = new PayBySquareSerializer().serialize(document).split("\t", -1);

        assertEquals(expected, fields[3], "Amount");
        assertEquals(expected, fields[22], "MaxAmount");
    }
}
