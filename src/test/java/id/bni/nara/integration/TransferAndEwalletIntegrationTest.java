package id.bni.nara.integration;

import id.bni.nara.common.constants.ErrorCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TransferAndEwalletIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String accessToken;

    @BeforeEach
    void setup() throws Exception {
        jdbcTemplate.update("UPDATE USER_CREDENTIALS SET pin_failed_count = 0, pin_locked_until = NULL WHERE user_id = 'usr_01'");
        jdbcTemplate.update("UPDATE ACCOUNTS SET effective_balance = 12500000 WHERE id = 'acc_01'");

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"nara.demo@example.com","pin":"123456","deviceId":"dev-tx-01"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        accessToken = objectMapper.readTree(login.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();
    }

    @AfterEach
    void restoreDemoBalance() {
        jdbcTemplate.update("UPDATE USER_CREDENTIALS SET pin_failed_count = 0, pin_locked_until = NULL WHERE user_id = 'usr_01'");
        jdbcTemplate.update("UPDATE ACCOUNTS SET effective_balance = 12500000 WHERE id = 'acc_01'");
    }

    @Test
    void recipientsCrudValidatesAliasAndSoftDeletes() throws Exception {
        // Validation rejects alias > 25 chars
        mockMvc.perform(post("/api/v1/transfers/recipients")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"aliasName":"NAMA PENERIMA YANG TERLALU PANJANG SEKALI","bankCode":"014","accountNumber":"9988776655"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.VALIDATION_ERROR.getCode()));

        // Create recipient -> 201 Created
        MvcResult createRes = mockMvc.perform(post("/api/v1/transfers/recipients")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"aliasName":"BUDI TEST","bankCode":"014","accountNumber":"9988776655"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.aliasName").value("BUDI TEST"))
                .andReturn();
        String rcpId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asString();

        // Read saved list with search
        mockMvc.perform(get("/api/v1/transfers/recipients")
                        .param("tab", "saved")
                        .param("q", "BUDI")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(rcpId));

        // Soft delete
        mockMvc.perform(delete("/api/v1/transfers/recipients/" + rcpId)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/transfers/recipients")
                        .param("tab", "saved")
                        .param("q", "BUDI")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void transferEnforcesPinLockoutRequiresNewIdempotencyAndSingleUseDraft() throws Exception {
        // 1. Inquiry creates single-use draft
        MvcResult inqRes = mockMvc.perform(post("/api/v1/transfers/inquiry")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"ACCOUNT","bankCode":"022","accountNumber":"880011223344","transferMethod":"BI_FAST"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipient.accountHolderName").value("ANDI WIJAYA"))
                .andReturn();
        String inquiryToken = objectMapper.readTree(inqRes.getResponse().getContentAsString())
                .path("data").path("inquiryToken").asString();

        String idemKey = "idem-" + UUID.randomUUID();

        // 2. Wrong PIN fails with 401 AND persists pin_failed_count=1 despite transfer rollback
        mockMvc.perform(post("/api/v1/transfers/execute")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":100000,"transferMethod":"BI_FAST","purposeCode":"OTHERS","note":"Uji","pin":"999999"}
                                """.formatted(inquiryToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.INVALID_PIN.getCode()))
                .andExpect(jsonPath("$.error.details.remainingAttempts").value(2));

        Integer failedCount = jdbcTemplate.queryForObject(
                "SELECT pin_failed_count FROM USER_CREDENTIALS WHERE user_id = 'usr_01'", Integer.class);
        assertThat(failedCount).isEqualTo(1);

        // 3. Valid PIN executes atomically: 12,500,000 - (100,000 + 2,500) = 12,397,500
        MvcResult execRes = mockMvc.perform(post("/api/v1/transfers/execute")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":100000,"transferMethod":"BI_FAST","purposeCode":"OTHERS","note":"Uji","pin":"123456"}
                                """.formatted(inquiryToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(102500))
                .andExpect(jsonPath("$.data.sourceAccount.remainingBalance").value(12397500))
                .andReturn();
        String refId = objectMapper.readTree(execRes.getResponse().getContentAsString())
                .path("data").path("refId").asString();

        // 4. Retry with SAME Idempotency-Key returns same refId without double debit
        mockMvc.perform(post("/api/v1/transfers/execute")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":100000,"transferMethod":"BI_FAST","purposeCode":"OTHERS","note":"Uji","pin":"123456"}
                                """.formatted(inquiryToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refId").value(refId));

        Long dbBalance = jdbcTemplate.queryForObject(
                "SELECT effective_balance FROM ACCOUNTS WHERE id = 'acc_01'", Long.class);
        assertThat(dbBalance).isEqualTo(12_397_500L);

        // 5. Reusing SAME inquiryToken with a DIFFERENT Idempotency-Key is rejected (single-use draft)
        mockMvc.perform(post("/api/v1/transfers/execute")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "idem-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":100000,"transferMethod":"BI_FAST","purposeCode":"OTHERS","note":"Uji","pin":"123456"}
                                """.formatted(inquiryToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.DUPLICATE_TRANSACTION.getCode()));
    }

    @Test
    void concurrentTransfersWithDifferentDraftsNeverCauseRaceCondition() throws Exception {
        // Two independent drafts both trying to spend 8,000,000 from 12,500,000 balance concurrently -> only 1 can succeed!
        String tok1 = createDraft("2000000001");
        String tok2 = createDraft("2000000001");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> task1 = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/v1/transfers/execute")
                            .header("Authorization", "Bearer " + accessToken)
                            .header("Idempotency-Key", "conc-1-" + UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":8000000,"transferMethod":"INTERNAL","purposeCode":"OTHERS","note":"","pin":"123456"}
                                    """.formatted(tok1)))
                    .andReturn().getResponse().getStatus();
        };

        Callable<Integer> task2 = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/v1/transfers/execute")
                            .header("Authorization", "Bearer " + accessToken)
                            .header("Idempotency-Key", "conc-2-" + UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":8000000,"transferMethod":"INTERNAL","purposeCode":"OTHERS","note":"","pin":"123456"}
                                    """.formatted(tok2)))
                    .andReturn().getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(task1);
        Future<Integer> f2 = pool.submit(task2);
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        int s1 = f1.get(15, TimeUnit.SECONDS);
        int s2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(java.util.List.of(s1, s2)).containsExactlyInAnyOrder(200, 422);
        Long dbBalance = jdbcTemplate.queryForObject(
                "SELECT effective_balance FROM ACCOUNTS WHERE id = 'acc_01'", Long.class);
        assertThat(dbBalance).isEqualTo(4_500_000L);
    }

    @Test
    void newRecipientTransferAppearsInRecentTabAndCurrentMonthHistory() throws Exception {
        String unknownProxy = "proxy-tidak-terdaftar-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/v1/transfers/inquiry")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"PROXY","proxyValue":"%s","transferMethod":"BI_FAST"}
                                """.formatted(unknownProxy)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.errorCode").value(ErrorCodeEnum.RECIPIENT_NOT_FOUND.getCode()));

        String freshAcc = "77" + String.format("%08d", System.nanoTime() % 100_000_000L);
        MvcResult inqRes = mockMvc.perform(post("/api/v1/transfers/inquiry")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"ACCOUNT","bankCode":"014","accountNumber":"%s","transferMethod":"BI_FAST"}
                                """.formatted(freshAcc)))
                .andExpect(status().isOk())
                .andReturn();
        String inquiryToken = objectMapper.readTree(inqRes.getResponse().getContentAsString())
                .path("data").path("inquiryToken").asString();

        mockMvc.perform(post("/api/v1/transfers/execute")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "idem-recent-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inquiryToken":"%s","sourceAccountId":"acc_01","amount":75000,"transferMethod":"BI_FAST","purposeCode":"OTHERS","note":"Test history","pin":"123456"}
                                """.formatted(inquiryToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recipient.isSaved").value(false));

        MvcResult recentRes = mockMvc.perform(get("/api/v1/transfers/recipients")
                        .param("tab", "recent")
                        .param("q", freshAcc)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].accountNumber").value(freshAcc))
                .andReturn();
        String insertedRcpId = objectMapper.readTree(recentRes.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asString();

        String currentYm = java.time.YearMonth.now(java.time.ZoneId.of("Asia/Jakarta")).toString();
        mockMvc.perform(get("/api/v1/transactions/history")
                        .param("month", currentYm)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].amount").value(75000));

        // Cleanup synthetic recent recipient row
        jdbcTemplate.update("DELETE FROM RECIPIENTS WHERE id = ?", insertedRcpId);
    }

    private String createDraft(String accNum) throws Exception {
        MvcResult inqRes = mockMvc.perform(post("/api/v1/transfers/inquiry")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"ACCOUNT","bankCode":"009","accountNumber":"%s","transferMethod":"INTERNAL"}
                                """.formatted(accNum)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(inqRes.getResponse().getContentAsString())
                .path("data").path("inquiryToken").asString();
    }
}
