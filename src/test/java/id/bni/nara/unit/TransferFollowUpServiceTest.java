package id.bni.nara.unit;

import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.module.assistant.service.TransferFollowUpService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TransferFollowUpServiceTest {

    private final TransferFollowUpService service =
            new TransferFollowUpService(new JdbcTemplate(), new Tier0IndonesianParser(), null, new ObjectMapper());

    private static Account account(String id, String number, String productName) {
        Account a = new Account();
        a.setId(id);
        a.setAccountNumber(number);
        a.setProductName(productName);
        a.setStatus("ACTIVE");
        return a;
    }

    // Mirrors the demo seed: TAPLUS BNI (primary), TAPLUS BISNIS, TAPLUS.
    private final List<Account> accounts = List.of(
            account("acc_01", "1000000001", "TAPLUS BNI"),
            account("acc_02", "1000000002", "TAPLUS BISNIS"),
            account("acc_03", "1000000003", "TAPLUS")
    );

    @Test
    void amountOnlyFollowUp() {
        var slots = service.extractSlots("jadinya 500k aja deh", accounts);
        assertThat(slots.amount()).isEqualTo(500_000L);
        assertThat(slots.recipientQuery()).isNull();
        assertThat(slots.sourceAccount()).isNull();
        assertThat(slots.isEmpty()).isFalse();

        assertThat(service.extractSlots("eh setengah juta aja", accounts).amount()).isEqualTo(500_000L);
    }

    @Test
    void recipientOnlyFollowUp() {
        var slots = service.extractSlots("eh ke budi aja", accounts);
        assertThat(slots.recipientQuery()).isEqualTo("budi");
        assertThat(slots.amount()).isNull();
        assertThat(slots.sourceAccount()).isNull();
    }

    @Test
    void sourceAccountFollowUpByNameOrDigits() {
        var byName = service.extractSlots("pakai rekening bisnis aja", accounts);
        assertThat(byName.sourceAccount().getId()).isEqualTo("acc_02");
        assertThat(byName.recipientQuery()).isNull();
        assertThat(byName.amount()).isNull();

        // "ganti ke rekening ..." must not be mistaken for a recipient called "rekening bisnis".
        var switchTo = service.extractSlots("ganti ke rekening bisnis", accounts);
        assertThat(switchTo.sourceAccount().getId()).isEqualTo("acc_02");
        assertThat(switchTo.recipientQuery()).isNull();

        // Account digits are not an amount.
        var byDigits = service.extractSlots("pakai rekening 0002", accounts);
        assertThat(byDigits.sourceAccount().getId()).isEqualTo("acc_02");
        assertThat(byDigits.amount()).isNull();

        // Plain "taplus" prefers the exact TAPLUS account over TAPLUS BNI / TAPLUS BISNIS.
        assertThat(service.extractSlots("pake taplus", accounts).sourceAccount().getId()).isEqualTo("acc_03");
    }

    @Test
    void combinedFollowUp() {
        var slots = service.extractSlots("ke siti 300rb pakai rekening bisnis", accounts);
        assertThat(slots.amount()).isEqualTo(300_000L);
        assertThat(slots.recipientQuery()).isEqualTo("siti");
        assertThat(slots.sourceAccount().getId()).isEqualTo("acc_02");
    }

    @Test
    void unrelatedOrAmbiguousMessagesYieldNoSlots() {
        assertThat(service.extractSlots("makasih ya", accounts).isEmpty()).isTrue();
        // Unknown account names are ignored rather than guessed.
        assertThat(service.extractSlots("pakai rekening mandiri", accounts).sourceAccount()).isNull();
    }

    @Test
    void bareAmountRevisionDetection() {
        assertThat(service.isBareAmountRevision("300k aja")).isTrue();
        assertThat(service.isBareAmountRevision("jadinya 500k aja deh")).isTrue();
        assertThat(service.isBareAmountRevision("eh ganti jadi setengah juta")).isTrue();
        assertThat(service.isBareAmountRevision("Rp 250.000 aja ya")).isTrue();
        // Extra content means the NLU model should get a say.
        assertThat(service.isBareAmountRevision("kenapa saldo 500k ku hilang")).isFalse();
        assertThat(service.isBareAmountRevision("isi gopay 300k aja")).isFalse();
        assertThat(service.isBareAmountRevision("makasih ya")).isFalse();
    }

    @Test
    void classifiesConfirmationReplies() {
        for (String yes : List.of("iya", "Iya betul", "ya", "yaa itu", "betul", "ok lanjut", "oke", "sip")) {
            assertThat(service.classifyReply(yes)).as(yes).isEqualTo(TransferFollowUpService.ConfirmationReply.YES);
        }
        for (String no : List.of("bukan", "Bukan itu", "salah", "gak", "nggak jadi", "batal")) {
            assertThat(service.classifyReply(no)).as(no).isEqualTo(TransferFollowUpService.ConfirmationReply.NO);
        }
        assertThat(service.classifyReply("rina kartika")).isEqualTo(TransferFollowUpService.ConfirmationReply.NONE);
        assertThat(service.classifyReply("yang wijaya")).isEqualTo(TransferFollowUpService.ConfirmationReply.NONE);
    }

    @Test
    void picksSuggestedCandidateByName() {
        var wijaya = new TransferFollowUpService.SuggestedRecipient("rcp_01", "ANDI WIJAYA", "ANDI WIJAYA");
        var pratama = new TransferFollowUpService.SuggestedRecipient("rcp_06", "ANDI PRATAMA", "ANDI PRATAMA");
        var both = List.of(wijaya, pratama);
        assertThat(service.pickCandidateByName("yang wijaya", both)).contains(wijaya);
        assertThat(service.pickCandidateByName("andi pratama", both)).contains(pratama);
        assertThat(service.pickCandidateByName("andi", both)).isEmpty();
        assertThat(service.pickCandidateByName("iya", both)).isEmpty();
    }
}
