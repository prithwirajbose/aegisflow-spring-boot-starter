package io.github.aegisflow.masking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import io.github.aegisflow.annotation.privacy.LogIgnore;
import io.github.aegisflow.annotation.privacy.Mask;
import io.github.aegisflow.annotation.web.Sanitize;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class AegisMaskerTest {
    private final AegisMasker masker = new AegisMasker();

    @Test
    void masksSupportedStrategies() {
        assertThat(masker.maskValue("secret", config(Mask.Strategy.FULL, 0, 0, 4))).isEqualTo("******");
        assertThat(masker.maskValue("jane@gmail.com", config(Mask.Strategy.EMAIL, 0, 0, 4)))
                .isEqualTo("j***@gmail.com");
        assertThat(masker.maskValue("1234567890", config(Mask.Strategy.PHONE, 0, 0, 4)))
                .isEqualTo("******7890");
        assertThat(masker.maskValue("4111111111111111", config(Mask.Strategy.CARD, 0, 0, 4)))
                .isEqualTo("************1111");
        assertThat(masker.maskValue("abcdef", config(Mask.Strategy.PARTIAL, 1, 2, 0)))
                .isEqualTo("a***ef");
    }

    @Test
    void masksCreditCardAndBankAccountNumbersFullyOrRetainingOnlyLastFourDigits() {
        assertThat(masker.maskValue("4111-1111 1111-1234",
                config(Mask.Strategy.CREDIT_CARD_FULL, 0, 0, 4)))
                .isEqualTo("****-**** ****-****");
        assertThat(masker.maskValue("4111-1111 1111-1234",
                config(Mask.Strategy.CREDIT_CARD_PARTIAL, 0, 0, 4)))
                .isEqualTo("****-**** ****-1234");
        assertThat(masker.maskValue("001234567890",
                config(Mask.Strategy.BANK_ACCOUNT_FULL, 0, 0, 4)))
                .isEqualTo("************");
        assertThat(masker.maskValue("001234567890",
                config(Mask.Strategy.BANK_ACCOUNT_PARTIAL, 0, 0, 4)))
                .isEqualTo("********7890");
        assertThat(masker.maskValue("12-34", config(Mask.Strategy.BANK_ACCOUNT_PARTIAL, 0, 0, 4)))
                .isEqualTo("12-34");
        assertThat(masker.formatObject(new PaymentData("4111111111111234", "001234567890")).toString())
                .contains("card=****************")
                .contains("account=********7890");
    }

    @Test
    void masksCountrySpecificIdentifiersAndPreservesFormattingSeparators() {
        assertThat(masker.maskValue("123-45-6789",
                countryId(4))).isEqualTo("***-**-6789");
        assertThat(masker.maskValue("1234 5678 9012",
                countryId(4))).isEqualTo("**** **** 9012");
        assertThat(masker.maskValue("ABCTY1234D",
                countryId(4))).isEqualTo("******234D");
        assertThat(masker.maskValue("123-45-6789",
                countryId(0))).isEqualTo("***-**-****");
        assertThat(masker.maskValue("ABCD", countryId(4))).isEqualTo("*BCD");
        assertThat(masker.maskValue("\uD801\uDC00A123", countryId(1))).isEqualTo("****3");
        assertThat(masker.formatObject(new NationalId("1234 5678 9012")).toString())
                .contains("**** **** 9012");
        assertThat(masker.formatObject(new InternationalIds("1234567890", "123456789", "123456789"))
                .toString())
                .contains("******7890")
                .contains("*****6789")
                .contains("*****6789");
    }

    @Test
    void appliesRegexOrRequiresPattern() {
        MaskConfig regex = new MaskConfig(Mask.Strategy.CUSTOM_REGEX, 0, 0, 0, '*', "\\d", "x");
        assertThat(masker.maskValue("a12b", regex)).isEqualTo("axxb");
        assertThatIllegalArgumentException().isThrownBy(() -> masker.maskValue(
                "value", new MaskConfig(Mask.Strategy.CUSTOM_REGEX, 0, 0, 0, '*', "", "x")));
    }

    @Test
    void formatsObjectsRespectingMasksIgnoredFieldsAndCycles() {
        Node node = new Node();
        node.name = "visible";
        node.email = "jane@gmail.com";
        node.secret = "password";
        node.next = node;

        assertThat(masker.formatObject(node).toString())
                .contains("visible")
                .contains("j***@gmail.com")
                .contains("[Circular]")
                .doesNotContain("password");
    }

    @Test
    void jacksonModifierMasksStringsAndRemovesIgnoredProperties() throws Exception {
        SimpleModule module = new SimpleModule();
        module.setSerializerModifier(new MaskingBeanSerializerModifier(masker, '*'));
        ObjectMapper mapper = new ObjectMapper().registerModule(module);

        String json = mapper.writeValueAsString(new Customer("jane@gmail.com", "private"));

        assertThat(json).contains("j***@gmail.com").doesNotContain("private").doesNotContain("ignored");
    }

    @Test
    void sanitizesOnlyAnnotatedStringsAfterJacksonDeserialization() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        SimpleModule module = new SimpleModule();
        module.addDeserializer(String.class, new SanitizingStringDeserializer());
        mapper.registerModule(module);

        SanitizedRequest request = mapper.readValue(
                "{\"clean\":\"  <b>cafe\\u0301</b>  \",\"raw\":\"  <b>keep</b>  \"}",
                SanitizedRequest.class);

        assertThat(request.clean()).isEqualTo("café");
        assertThat(request.raw()).isEqualTo("  <b>keep</b>  ");
    }

    private static MaskConfig config(Mask.Strategy strategy, int first, int last, int keepLast) {
        return new MaskConfig(strategy, first, last, keepLast, '*', "", "******");
    }

    private static MaskConfig countryId(int keepLast) {
        return new MaskConfig(Mask.Strategy.COUNTRY_ID, 0, 0, keepLast, '*', "", "******");
    }

    static final class Node {
        String name;
        @Mask(strategy = Mask.Strategy.EMAIL)
        String email;
        @LogIgnore
        String secret;
        Node next;
    }

    record Customer(@Mask(strategy = Mask.Strategy.EMAIL) String email, @LogIgnore String ignored) {
    }

    record NationalId(
            @Mask(strategy = Mask.Strategy.COUNTRY_ID, identifier = Mask.Identifier.IN_AADHAAR)
            String value) {
    }

    record InternationalIds(
            @Mask(strategy = Mask.Strategy.COUNTRY_ID, identifier = Mask.Identifier.AU_TFN)
            String australiaTaxFileNumber,
            @Mask(strategy = Mask.Strategy.COUNTRY_ID, identifier = Mask.Identifier.NZ_IRD)
            String newZealandTaxNumber,
            @Mask(strategy = Mask.Strategy.COUNTRY_ID, identifier = Mask.Identifier.CL_RUN)
            String chileIdentityNumber) {
    }

    record PaymentData(
            @Mask(strategy = Mask.Strategy.CREDIT_CARD_FULL) String card,
            @Mask(strategy = Mask.Strategy.BANK_ACCOUNT_PARTIAL) String account) {
    }

    record SanitizedRequest(@Sanitize String clean, String raw) {
    }
}
