package id.bni.nara.module.assistant.parser;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.assistant.parser.Tier0IndonesianParser.ParsedMutationCriteria;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parser for Indonesian mutation/spending query criteria: date windows, month names,
 * merchant/category/counterparty keywords, and income vs expense direction (extracted from Tier0IndonesianParser per SRP).
 */
@Component
public class MutationCriteriaParser {

    private record DateWindow(String label, OffsetDateTime start, OffsetDateTime end) {
    }

    private static final String ME = "(?:aku|saya|gue|gua|gw)";
    private static final String SEND = "(?:transfer(?:in|kan)?|kirim(?:in|kan)?|ngirim(?:in)?|tf(?:in|kan)?|trf(?:in)?)";

    private static final Pattern LAST_TIME_QUESTION = Pattern.compile(
            "(?i)\\b(?:kapan\\b.*\\b(?:terakhir|pernah)|terakhir\\s+kali|kali\\s+terakhir|last\\s+transfer|siapa\\b.*\\bterakhir)\\b");
    private static final Pattern EVER_QUESTION = Pattern.compile("\\bpernah\\b");
    private static final Pattern INCOMING_TRANSFER = Pattern.compile(
            "\\b(?:transfer(?:an)?|kiriman)\\b(?:\\s+\\w+){0,6}\\s+masuk\\b|\\bincoming\\s+transfer"
                    + "|\\b" + SEND + "\\s+(?:(?:uang|duit|dana)\\s+)?ke\\s+(?:rekeningku|(?:rekening\\s+)?" + ME + ")\\b");
    private static final Pattern OUTGOING_TRANSFER = Pattern.compile("\\b(?:" + SEND + "|uang keluar)\\b");
    private static final Pattern COUNTERPARTY = Pattern.compile(
            "\\b(ke|dari)\\s+(?:(?:rekening|rek|pak|bapak|bu|mas|mbak|mba|kak|bang|om|tante|si)\\s+)*(\\p{L}{3,})\\b");
    private static final Set<String> NOT_A_COUNTERPARTY = Set.of(
            "aku", "saya", "gue", "gua", "rekening", "rekeningku", "siapa", "orang", "mana", "sini", "sana", "luar",
            "semua", "bank", "awal", "akhir", "bulan", "minggu", "tahun", "hari", "tanggal", "kemarin", "kemaren",
            "ibu", "bapak", "ayah", "mama", "mamah", "papa", "papah", "bunda", "umi", "abi", "adik", "adek", "kakak",
            "kakek", "nenek", "anak", "istri", "suami", "pacar", "keluarga", "ortu", "teman", "temen", "tante",
            "gopay", "ovo", "dana", "linkaja", "shopeepay", "ewallet", "wallet", "wondr", "tabungan", "yang", "ada"
    );

    private static final Map<Integer, String> MONTH_NAMES_ID = Map.ofEntries(
            Map.entry(1, "Januari"), Map.entry(2, "Februari"), Map.entry(3, "Maret"),
            Map.entry(4, "April"), Map.entry(5, "Mei"), Map.entry(6, "Juni"),
            Map.entry(7, "Juli"), Map.entry(8, "Agustus"), Map.entry(9, "September"),
            Map.entry(10, "Oktober"), Map.entry(11, "November"), Map.entry(12, "Desember")
    );

    private static final Map<String, Integer> MONTH_KEYWORDS = Map.ofEntries(
            Map.entry("januari", 1), Map.entry("jan", 1),
            Map.entry("februari", 2), Map.entry("feb", 2),
            Map.entry("maret", 3), Map.entry("mar", 3),
            Map.entry("april", 4), Map.entry("apr", 4),
            Map.entry("mei", 5),
            Map.entry("juni", 6), Map.entry("jun", 6),
            Map.entry("juli", 7), Map.entry("jul", 7),
            Map.entry("agustus", 8), Map.entry("agu", 8), Map.entry("agt", 8),
            Map.entry("september", 9), Map.entry("sep", 9),
            Map.entry("oktober", 10), Map.entry("okt", 10),
            Map.entry("november", 11), Map.entry("nov", 11),
            Map.entry("desember", 12), Map.entry("des", 12)
    );

    private static final Pattern YEAR_PHRASE = Pattern.compile("\\btahun\\s+(ini|lalu|kemarin|kemaren|(\\d{4}))\\b");
    private static final Pattern MONEY_THAT_CAME_IN = Pattern.compile(
            "\\b(?:yang|duit|dana)\\s+masuk\\b(?!\\s+(?:kategori|akal))");
    private static final Pattern MERCHANT = Pattern.compile(
            "\\b(?:gofood|grabfood|shopeefood|gojek|grab|maxim|indomaret|alfamart|alfamidi|superindo|tokopedia|shopee|lazada"
                    + "|tiktok|netflix|spotify|youtube|disney|starbucks|listrik|pln|pulsa|kuota|pdam|indihome|wifi|bpjs)\\b");

    public static boolean isLastTimeQuestion(String message) {
        return message != null && LAST_TIME_QUESTION.matcher(message).find();
    }

    public ParsedMutationCriteria parse(String message, OffsetDateTime nowWib, Long exactAmountForSingleTx) {
        String lower = message.toLowerCase();
        ParsedMutationCriteria base = monthCriteria(lower, YearMonth.from(nowWib));
        if (exactAmountForSingleTx != null) {
            return new ParsedMutationCriteria(
                    base.period(),
                    "3 bulan terakhir",
                    null,
                    base.isIncomeQuery() ? "Uang masuk" : "Uang keluar",
                    null,
                    base.isIncomeQuery(),
                    nowWib.minusMonths(3),
                    null,
                    exactAmountForSingleTx
            );
        }
        DateWindow window = dateWindow(lower, nowWib);
        if (window == null && (isLastTimeQuestion(lower) || EVER_QUESTION.matcher(lower).find())
                && !lower.matches(".*\\bbulan (ini|lalu|kemarin)\\b.*") && !mentionsMonth(lower)) {
            window = new DateWindow("12 bulan terakhir", nowWib.minusMonths(12), null);
        }
        if (window == null) {
            return base;
        }
        String period = YearMonth.from(window.start().atZoneSameInstant(WibTimeUtil.WIB_ZONE)).toString();
        return base.withRange(period, window.label(), window.start(), window.end());
    }

    private static DateWindow dateWindow(String lower, OffsetDateTime now) {
        OffsetDateTime today = now.toLocalDate().atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
        OffsetDateTime monday = today.minusDays(now.getDayOfWeek().getValue() - 1L);
        DateWindow year = yearWindow(lower, now);
        if (year != null) {
            return year;
        }
        if (lower.matches(".*\\bhari ini\\b.*")) {
            return new DateWindow("hari ini", today, null);
        }
        if (lower.matches(".*\\bkemarin\\b.*") && !lower.matches(".*\\bbulan kemarin\\b.*")) {
            return new DateWindow("kemarin", today.minusDays(1), today);
        }
        if (lower.matches(".*\\b(minggu|pekan) (lalu|kemarin)\\b.*")) {
            return new DateWindow("minggu lalu", monday.minusWeeks(1), monday);
        }
        if (lower.matches(".*\\b(minggu|pekan) ini\\b.*")) {
            return new DateWindow("minggu ini", monday, null);
        }
        if (lower.matches(".*\\b(7|tujuh) hari\\b.*|.*\\bseminggu (terakhir|belakangan)\\b.*")) {
            return new DateWindow("7 hari terakhir", now.minusDays(7), null);
        }
        if (lower.matches(".*\\b(30|tiga puluh) hari\\b.*|.*\\bsebulan (terakhir|belakangan)\\b.*")) {
            return new DateWindow("30 hari terakhir", now.minusDays(30), null);
        }
        if (lower.matches(".*\\b(3|tiga) bulan (terakhir|belakangan)\\b.*")) {
            return new DateWindow("3 bulan terakhir", now.minusMonths(3), null);
        }
        return null;
    }

    private static DateWindow yearWindow(String lower, OffsetDateTime now) {
        Matcher m = YEAR_PHRASE.matcher(lower);
        if (!m.find() || mentionsMonth(lower)) {
            return null;
        }
        int currentYear = now.getYear();
        int year = m.group(2) != null ? Integer.parseInt(m.group(2))
                : "ini".equals(m.group(1)) ? currentYear : currentYear - 1;
        OffsetDateTime start = LocalDate.of(year, 1, 1).atStartOfDay(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
        String label = "ini".equals(m.group(1)) ? "tahun ini (" + year + ")"
                : m.group(2) != null ? "tahun " + year : "tahun lalu (" + year + ")";
        return new DateWindow(label, start, year == currentYear ? null : start.plusYears(1));
    }

    private static boolean mentionsMonth(String lower) {
        for (String word : lower.split("[^\\p{L}]+")) {
            if (MONTH_KEYWORDS.containsKey(word)) {
                return true;
            }
        }
        return false;
    }

    private ParsedMutationCriteria monthCriteria(String lower, YearMonth currentYm) {
        String period = currentYm.toString();
        String periodLabel = WibTimeUtil.formatMonthLabel(period) + " (bulan ini)";

        if (lower.matches(".*\\b(bulan lalu|bulan kemarin)\\b.*")) {
            YearMonth prev = currentYm.minusMonths(1);
            period = prev.toString();
            periodLabel = WibTimeUtil.formatMonthLabel(period) + " (bulan lalu)";
        } else {
            for (Map.Entry<String, Integer> entry : MONTH_KEYWORDS.entrySet()) {
                if (lower.matches(".*\\b" + entry.getKey() + "\\b.*")) {
                    int m = entry.getValue();
                    int year = (m > currentYm.getMonthValue()) ? currentYm.getYear() - 1 : currentYm.getYear();
                    YearMonth targetYm = YearMonth.of(year, m);
                    period = targetYm.toString();
                    periodLabel = MONTH_NAMES_ID.get(m) + " " + year;
                    break;
                }
            }
        }

        boolean isIncome = lower.matches(".*\\b(pemasukan|gaji|uang masuk|incoming)\\b.*")
                || (MONEY_THAT_CAME_IN.matcher(lower).find() && !lower.contains("keluar"));

        Matcher merchant = MERCHANT.matcher(lower);
        if (merchant.find()) {
            String name = merchant.group();
            return new ParsedMutationCriteria(period, periodLabel, null,
                    Character.toUpperCase(name.charAt(0)) + name.substring(1), name, isIncome);
        }

        if (lower.matches(".*\\b(tiket pesawat|pesawat|penerbangan)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, null, "Tiket Pesawat", "PESAWAT", false);
        }
        if (lower.matches(".*\\b(kopi|ngopi|makan|makanan|minuman|jajan|kuliner)\\b.*")) {
            String kw = lower.matches(".*\\b(kopi|ngopi)\\b.*") ? "KOPI" : null;
            return new ParsedMutationCriteria(period, periodLabel, "FOOD_BEVERAGE", "Makanan & minuman", kw, false);
        }
        if (lower.matches(".*\\b(transport|transportasi|ojek|kereta|commuter|bensin)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "TRANSPORT", "Transportasi", null, false);
        }
        if (lower.matches(".*\\b(topup|top-up|top up|gopay|ovo|linkaja|ewallet|e-wallet)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "TOPUP", "Top-up", null, false);
        }
        if (lower.matches(".*\\b(belanja|shopping|marketplace)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "SHOPPING", "Belanja", null, false);
        }
        if (lower.matches(".*\\b(kesehatan|apotek|obat|dokter)\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "HEALTH", "Kesehatan", null, false);
        }
        boolean mentionsSalary = lower.matches(".*\\b(gaji|salary)\\b.*");
        boolean mentionsOutgoing = lower.contains("keluar");
        if (!mentionsSalary && !mentionsOutgoing && INCOMING_TRANSFER.matcher(lower).find()) {
            return transferCriteria(period, periodLabel, true, lower);
        }
        if (OUTGOING_TRANSFER.matcher(lower).find() && (!isIncome || mentionsOutgoing)) {
            return transferCriteria(period, periodLabel, false, lower);
        }
        if (lower.matches(".*\\bgaji\\b.*")) {
            return new ParsedMutationCriteria(period, periodLabel, "SALARY", "Gaji", null, true);
        }
        return new ParsedMutationCriteria(period, periodLabel, null, isIncome ? "Pemasukan" : "Semua Pengeluaran", null, isIncome);
    }

    private static ParsedMutationCriteria transferCriteria(
            String period, String periodLabel, boolean incoming, String lower
    ) {
        String direction = incoming ? "dari" : "ke";
        String label = incoming ? "Uang masuk" : "Uang keluar";
        String keyword = null;
        Matcher m = COUNTERPARTY.matcher(lower);
        while (m.find()) {
            String name = m.group(2);
            if (m.group(1).equals(direction) && !NOT_A_COUNTERPARTY.contains(name) && !MONTH_KEYWORDS.containsKey(name)) {
                keyword = " " + name;
                label += " " + direction + " " + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                break;
            }
        }
        return new ParsedMutationCriteria(period, periodLabel, incoming ? "INCOMING_TRANSFER" : "OUTGOING_TRANSFER",
                label, keyword, incoming);
    }
}
