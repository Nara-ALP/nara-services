package id.bni.nara.unit;

import id.bni.nara.module.wrapped.mapper.WrappedMapper;
import org.junit.jupiter.api.Test;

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
}
