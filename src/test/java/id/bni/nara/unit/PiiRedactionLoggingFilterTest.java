package id.bni.nara.unit;

import id.bni.nara.common.config.PiiRedactionLoggingFilter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PiiRedactionLoggingFilterTest {

    @Test
    void masksPinAndPasswordWithFixedLengthMask() {
        assertThat(PiiRedactionLoggingFilter.redact("{\"pin\":\"123456\",\"password\":\"Rahasia#2026\"}"))
                .isEqualTo("{\"pin\":\"******\",\"password\":\"******\"}");
        assertThat(PiiRedactionLoggingFilter.redact("{\"PIN\" : 123456}"))
                .isEqualTo("{\"PIN\":\"******\"}");
    }

    @Test
    void masksTokensKeepingOnlyLastFourCharacters() {
        String raw = "{\"refreshToken\":\"rt_9f8e7d6c5b4a3c2d\",\"biometricToken\":\"bio-0011223344556677\","
                + "\"authorization\":\"Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig1\"}";

        assertThat(PiiRedactionLoggingFilter.redact(raw)).isEqualTo(
                "{\"refreshToken\":\"******3c2d\",\"biometricToken\":\"******6677\","
                        + "\"authorization\":\"Bearer ******sig1\"}");
    }

    @Test
    void fullyMasksShortTokens() {
        assertThat(PiiRedactionLoggingFilter.redact("{\"refreshToken\":\"abc\"}"))
                .isEqualTo("{\"refreshToken\":\"******\"}");
    }

    @Test
    void masksPinTypedInFreeText() {
        assertThat(PiiRedactionLoggingFilter.redact("transfer 50rb ke budi pin saya 123456"))
                .isEqualTo("transfer 50rb ke budi pin saya ******");
        assertThat(PiiRedactionLoggingFilter.redact("Password: 654321 ya"))
                .isEqualTo("Password: ****** ya");
    }

    @Test
    void masksAccountNumbersNikAndPhoneInFreeTextKeepingLastThreeDigits() {
        assertThat(PiiRedactionLoggingFilter.redact("kirim 250000 ke rekening 1000000001"))
                .isEqualTo("kirim 250000 ke rekening ******001");
        assertThat(PiiRedactionLoggingFilter.redact("NIK 3174012345678901, hp 081234567890"))
                .isEqualTo("NIK ******901, hp ******890");
    }

    @Test
    void masksEmailsAndFormattedPhoneNumbersWithoutTouchingAmounts() {
        assertThat(PiiRedactionLoggingFilter.redact("kirim bukti ke budi.santoso@bni.co.id"))
                .isEqualTo("kirim bukti ke ******");
        assertThat(PiiRedactionLoggingFilter.redact("hubungi +62 812-3456-7890 atau 0812 3456 7890"))
                .isEqualTo("hubungi ******890 atau ******890");
        assertThat(PiiRedactionLoggingFilter.redact("transfer 2500000 ke Siti"))
                .isEqualTo("transfer 2500000 ke Siti");
    }

    @Test
    void leavesOrdinaryMessagesUnchanged() {
        String raw = "transfer 1500000 ke Siti buat bayar pinjaman, topup gopay 50000";
        assertThat(PiiRedactionLoggingFilter.redact(raw)).isEqualTo(raw);
        assertThat(PiiRedactionLoggingFilter.redact(null)).isNull();
        assertThat(PiiRedactionLoggingFilter.redact("  ")).isEqualTo("  ");
    }
}
