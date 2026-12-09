package id.bni.nara.module.transfers.repository;

import id.bni.nara.module.transfers.model.entity.TransferDraft;
import id.bni.nara.module.transfers.repository.projection.TransferDraftStateProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TransferDraftRepository extends JpaRepository<TransferDraft, String> {

    @Query(value = """
            SELECT d.id AS id,
                   d.user_id AS userId,
                   d.recipient_id AS recipientId,
                   d.source_account_id AS sourceAccountId,
                   d.dest_bank_code AS destBankCode,
                   d.dest_account_number AS destAccountNumber,
                   d.dest_account_holder_name AS destAccountHolderName,
                   d.amount AS amount,
                   d.draft_state AS draftState,
                   b.short_name AS bankName,
                   b.is_home_bank AS isHomeBank
            FROM v_transfer_draft_state d
            JOIN BANKS b ON b.bank_code = d.dest_bank_code
            WHERE d.token_hash = :tokenHash
            """, nativeQuery = true)
    Optional<TransferDraftStateProjection> findDraftStateByTokenHash(@Param("tokenHash") String tokenHash);
}
