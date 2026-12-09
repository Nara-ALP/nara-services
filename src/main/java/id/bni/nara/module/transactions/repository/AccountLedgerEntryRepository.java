package id.bni.nara.module.transactions.repository;

import id.bni.nara.module.transactions.model.entity.AccountLedgerEntry;
import id.bni.nara.module.transactions.repository.projection.TransactionHistoryProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface AccountLedgerEntryRepository extends JpaRepository<AccountLedgerEntry, Long> {

    @Query(
            value = """
                    SELECT e.id AS ledgerEntryId,
                           e.accountId AS accountId,
                           e.entryType AS entryType,
                           e.merchantName AS merchantName,
                           e.description AS description,
                           e.amount AS amount,
                           e.status AS status,
                           e.createdAt AS createdAt,
                           COALESCE(
                               t.methodCode,
                               CASE WHEN e.ewalletTopupId IS NOT NULL THEN 'EWALLET_TOPUP' ELSE e.entryCode END
                           ) AS methodCode
                    FROM AccountLedgerEntry e
                    JOIN Account a ON a.id = e.accountId
                    LEFT JOIN Transfer t ON t.id = e.transferId
                    WHERE a.userId = :userId
                      AND (:filterBySources = false OR e.accountId IN :sourceIds)
                      AND (:filterByStatuses = false OR e.status IN :statuses)
                      AND (:filterByMethods = false OR UPPER(COALESCE(
                          t.methodCode,
                          CASE WHEN e.ewalletTopupId IS NOT NULL THEN 'EWALLET_TOPUP' ELSE e.entryCode END
                      )) IN :methodCodes)
                      AND (:filterByStart = false OR e.createdAt >= :startInclusive)
                      AND (:filterByEnd = false OR e.createdAt < :endExclusive)
                    ORDER BY e.createdAt DESC
                    """,
            countQuery = """
                    SELECT COUNT(e.id)
                    FROM AccountLedgerEntry e
                    JOIN Account a ON a.id = e.accountId
                    LEFT JOIN Transfer t ON t.id = e.transferId
                    WHERE a.userId = :userId
                      AND (:filterBySources = false OR e.accountId IN :sourceIds)
                      AND (:filterByStatuses = false OR e.status IN :statuses)
                      AND (:filterByMethods = false OR UPPER(COALESCE(
                          t.methodCode,
                          CASE WHEN e.ewalletTopupId IS NOT NULL THEN 'EWALLET_TOPUP' ELSE e.entryCode END
                      )) IN :methodCodes)
                      AND (:filterByStart = false OR e.createdAt >= :startInclusive)
                      AND (:filterByEnd = false OR e.createdAt < :endExclusive)
                    """
    )
    Page<TransactionHistoryProjection> findTransactionHistory(
            @Param("userId") String userId,
            @Param("filterBySources") boolean filterBySources,
            @Param("sourceIds") List<String> sourceIds,
            @Param("filterByStatuses") boolean filterByStatuses,
            @Param("statuses") List<String> statuses,
            @Param("filterByMethods") boolean filterByMethods,
            @Param("methodCodes") List<String> methodCodes,
            @Param("filterByStart") boolean filterByStart,
            @Param("startInclusive") OffsetDateTime startInclusive,
            @Param("filterByEnd") boolean filterByEnd,
            @Param("endExclusive") OffsetDateTime endExclusive,
            Pageable pageable
    );
}
