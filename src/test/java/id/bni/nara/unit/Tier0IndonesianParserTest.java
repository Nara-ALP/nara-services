package id.bni.nara.unit;

import id.bni.nara.modules.assistant.parser.Tier0IndonesianParser;
import id.bni.nara.modules.assistant.parser.Tier0IndonesianParser.ParsedAction;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Tier0IndonesianParserTest {

    private final Tier0IndonesianParser parser = new Tier0IndonesianParser();

    @Test
    void parsesInformalIndonesianAmounts() {
        assertThat(parser.parseIndonesianAmount("Transfer ke Andi 500rb")).isEqualTo(500_000L);
        assertThat(parser.parseIndonesianAmount("kirim 1,5 jt ke Siti")).isEqualTo(1_500_000L);
        assertThat(parser.parseIndonesianAmount("transfer setengah juta ke Andi")).isEqualTo(500_000L);
        assertThat(parser.parseIndonesianAmount("isi gopay sejuta")).isEqualTo(1_000_000L);
        assertThat(parser.parseIndonesianAmount("transfer Rp 250.000 buat Rama")).isEqualTo(250_000L);
        assertThat(parser.parseIndonesianAmount("eh tolong kirimin siti dua ratus dong")).isEqualTo(200_000L);
        assertThat(parser.parseIndonesianAmount("isi gopay cepek dong")).isEqualTo(100_000L);
        assertThat(parser.parseIndonesianAmount("kasih budi gocap ya")).isEqualTo(50_000L);
    }

    @Test
    void detectsIntentsAndExtractsParameters() {
        var tx = parser.parse("Tolong transfer ke Andi 500rb ya");
        assertThat(tx.action()).isEqualTo(ParsedAction.TRANSFER);
        assertThat(tx.recipientAlias()).isEqualTo("Andi");
        assertThat(tx.amount()).isEqualTo(500_000L);

        var topup = parser.parse("Isi GoPay nomor biasa 100rb");
        assertThat(topup.action()).isEqualTo(ParsedAction.TOPUP_EWALLET);
        assertThat(topup.ewalletProvider()).isEqualTo("GOPAY");
        assertThat(topup.ewalletHint()).isEqualTo("biasa");
        assertThat(topup.amount()).isEqualTo(100_000L);

        var mut = parser.parse("Pengeluaran makan bulan november habis berapa?");
        assertThat(mut.action()).isEqualTo(ParsedAction.MUTATION_QUERY);
        assertThat(mut.mutationCriteria().categoryCode()).isEqualTo("FOOD_BEVERAGE");
        assertThat(mut.mutationCriteria().period()).endsWith("-11");

        var anom = parser.parse("Kenapa pengeluaran bulan ini bengkak?");
        assertThat(anom.action()).isEqualTo(ParsedAction.SPENDING_ANOMALY);

        var quest = parser.parse("Cek progres quest dan badge aku");
        assertThat(quest.action()).isEqualTo(ParsedAction.QUEST_PROGRESS);
    }

    @Test
    void parsesAllIndonesianMonthsDynamically() {
        var des = parser.parse("Pengeluaran makan bulan desember habis berapa?");
        assertThat(des.action()).isEqualTo(ParsedAction.MUTATION_QUERY);
        assertThat(des.mutationCriteria().period()).endsWith("-12");

        var ags = parser.parse("Riwayat transaksi agustus berapa?");
        assertThat(ags.action()).isEqualTo(ParsedAction.MUTATION_QUERY);
        assertThat(ags.mutationCriteria().period()).endsWith("-08");

        var feb = parser.parse("Pengeluaran januari berapa?");
        assertThat(feb.action()).isEqualTo(ParsedAction.MUTATION_QUERY);
        assertThat(feb.mutationCriteria().period()).endsWith("-01");

        var prev = parser.parse("Habis berapa bulan lalu?");
        assertThat(prev.action()).isEqualTo(ParsedAction.MUTATION_QUERY);
        assertThat(prev.mutationCriteria().periodLabel()).contains("bulan lalu");
    }
}
