package id.bni.nara.unit;

import id.bni.nara.module.gamification.model.dto.response.AssistantRpgProfileDto;
import id.bni.nara.module.gamification.model.dto.response.FinancialClassDto;
import id.bni.nara.module.gamification.model.dto.response.RewardsWalletDataDto;
import id.bni.nara.module.gamification.model.dto.response.VoucherItemDto;
import id.bni.nara.module.wrapped.mapper.WrappedMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WrappedMapperUnitTest {

    @Test
    void toPartner_splitsSeededLedgerLabelIntoNameAndBank() {
        // v_all_transactions falls back to merchant_name for both name and (missing) bank on seeded rows.
        assertThat(WrappedMapper.toPartner("CIMB NIAGA · ANDI WIJAYA", null, "CIMB NIAGA · ANDI WIJAYA"))
                .isEqualTo(new WrappedMapper.Partner("ANDI WIJAYA", "CIMB NIAGA"));
    }

    @Test
    void toPartner_keepsCounterpartyFromTransferWhenPresent() {
        assertThat(WrappedMapper.toPartner("SITI RAHMAWATI", "BNI", "BNI · SITI RAHMAWATI"))
                .isEqualTo(new WrappedMapper.Partner("SITI RAHMAWATI", "BNI"));
    }

    @Test
    void toPartner_defaultsToBniWithoutBankInLabel() {
        assertThat(WrappedMapper.toPartner(null, null, "ANDI PRATAMA"))
                .isEqualTo(new WrappedMapper.Partner("ANDI PRATAMA", WrappedMapper.DEFAULT_PARTNER_BANK));
    }

    @Test
    void toRpgSummaryDto_countsOnlyRedeemedVouchersAsSaved() {
        RewardsWalletDataDto rewards = new RewardsWalletDataDto(
                new AssistantRpgProfileDto(3, 320, 500, 1, List.of(), new FinancialClassDto("X", "The Strategist", "")),
                List.of(), List.of(),
                List.of(new VoucherItemDto("v1", "A", "", 10_000, "", "AVAILABLE"),
                        new VoucherItemDto("v2", "B", "", 15_000, "", "USED")));
        assertThat(new WrappedMapper().toRpgSummaryDto(rewards).totalVoucherSaved()).isEqualTo(15_000);
    }
}
