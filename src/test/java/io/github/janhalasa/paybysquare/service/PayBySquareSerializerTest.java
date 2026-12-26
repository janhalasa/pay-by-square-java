package io.github.janhalasa.paybysquare.service;

import io.github.janhalasa.paybysquare.model.BankAccount;
import io.github.janhalasa.paybysquare.model.DirectDebit;
import io.github.janhalasa.paybysquare.model.PayBySquareDocument;
import io.github.janhalasa.paybysquare.model.Payment;
import io.github.janhalasa.paybysquare.model.PaymentOption;
import io.github.janhalasa.paybysquare.model.StandingOrder;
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

    @Test
    void givenTabsInPaymentNote_whenSerialized_thenBankAccountCannotBeInjected() {
        Payment payment = new Payment();
        payment.setPaymentNote("note\t1\tINJECTED_IBAN\tINJECTED_BIC");
        payment.addBankAccount(new BankAccount("SK3883300000002503144937", "FIOZSKBAXXX"));
        PayBySquareDocument document = new PayBySquareDocument();
        document.addPayment(payment);

        String[] fields = new PayBySquareSerializer().serialize(document).split("\t", -1);

        assertEquals("note 1 INJECTED_IBAN INJECTED_BIC", fields[10], "PaymentNote");
        assertEquals("1", fields[11], "BankAccountsCount");
        assertEquals("SK3883300000002503144937", fields[12], "IBAN");
        assertEquals("FIOZSKBAXXX", fields[13], "BIC");
    }

    @Test
    void givenTwoPayments_whenSerialized_thenBeneficiaryWrittenForEachPaymentAtTheEnd() {
        PayBySquareDocument document = new PayBySquareDocument();
        document.setBeneficiaryName("Name");
        document.setBeneficiaryAddress1("Street");
        document.setBeneficiaryAddress2("City");
        for (String amount : new String[] { "1", "2" }) {
            Payment payment = new Payment();
            payment.setAmount(new BigDecimal(amount));
            document.addPayment(payment);
        }

        assertEquals("\t2\t"
                + "1\t1\tEUR\t\t\t\t\t\t\t0\t0\t0\t"
                + "1\t2\tEUR\t\t\t\t\t\t\t0\t0\t0\t"
                + "Name\tStreet\tCity\t"
                + "Name\tStreet\tCity\t",
                new PayBySquareSerializer().serialize(document));
    }

    @Test
    void givenExtensions_whenSerialized_thenPaymentOptionsIncludeThem() {
        assertPaymentOptionsSerializedAs("1", PaymentOption.PAYMENT_ORDER, null, null);
        assertPaymentOptionsSerializedAs("3", PaymentOption.PAYMENT_ORDER, new StandingOrder(), null);
        assertPaymentOptionsSerializedAs("5", PaymentOption.PAYMENT_ORDER, null, new DirectDebit());
        // Already set explicitly, must not be added twice
        assertPaymentOptionsSerializedAs("2", PaymentOption.STANDING_ORDER, new StandingOrder(), null);
        assertPaymentOptionsSerializedAs("4", PaymentOption.DIRECT_DEBIT, null, new DirectDebit());
    }

    private void assertPaymentOptionsSerializedAs(
            String expected, PaymentOption option, StandingOrder standingOrder, DirectDebit directDebit) {
        Payment payment = new Payment();
        payment.setPaymentOptions(option);
        payment.setStandingOrder(standingOrder);
        payment.setDirectDebit(directDebit);
        PayBySquareDocument document = new PayBySquareDocument();
        document.addPayment(payment);

        assertEquals(expected, new PayBySquareSerializer().serialize(document).split("\t", -1)[2]);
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
