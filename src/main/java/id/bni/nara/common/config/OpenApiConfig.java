package id.bni.nara.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI naraOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("NARA (Sahabat Wondr) REST API")
                        .version("1.0.0")
                        .description("""
                                Backend REST API resmi untuk ekosistem NARA (Sahabat Wondr) berbasis Java 25, Spring Boot 4.2.0, dan Oracle 23ai.
                                
                                Fitur & standar keamanan utama:
                                - **Autentikasi & Sesi:** JWT Access Token (default 15 menit) dengan validasi aktif `AUTH_SESSIONS` + `USERS.status` per request, serta single-use rotating Refresh Token (default 7 hari) dengan replay detection.
                                - **HITL & Atomicity:** Draft single-use 5 menit, verifikasi PIN 6-digit (lockout 3x/15 menit), `Idempotency-Key`, dan `SELECT FOR UPDATE`.
                                - **RBAC & Audit:** Pemisahan peran `CUSTOMER` dan `ADMIN`, serta tabel audit append-only `SECURITY_EVENTS`.
                                - **Rate Limiting & Privasi:** Pembatasan per endpoint pada `POST` sensitif dan redaksi PII pada log.
                                """)
                        .contact(new Contact().name("Tim NARA ALP"))
                        .license(new License().name("Internal BNI NARA ALP")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local Development")
                ))
                .tags(List.of(
                        new Tag().name("Authentication").description("Login PIN/Biometrik, Refresh Token Rotation, & Logout"),
                        new Tag().name("Accounts, Promos & Growth").description("Rekening nasabah, ringkasan E-Wallet, promo, & katalog produk Growth"),
                        new Tag().name("Transfers & Recipients").description("CRUD Penerima, Daftar Bank, Inquiry Draft 5m, & Eksekusi Atomik HITL"),
                        new Tag().name("Transaction History (Bukti Transaksi)").description("Riwayat mutasi terfilter multi-dimensi"),
                        new Tag().name("Insight & Financial Recap").description("Highlight produk, Rekap Keuanganmu deterministik, & drill-down kategori"),
                        new Tag().name("Sahabat Wondr Assistant (MVP-01..04)").description("Chat NLU, 4 Pengaman HITL, Voice Stateless, & Top-Up E-Wallet"),
                        new Tag().name("wondr Wrapped (MVP-05)").description("Kilas finansial 6-slide deterministik bulanan"),
                        new Tag().name("Gamification & Rewards (MVP-06)").description("RPG Profile, Dual-Track Quest, 3 Pinned Badges, & Reward Voucher"),
                        new Tag().name("AI Privacy Vault (UU PDP)").description("Kontrol izin pemrosesan data AI & jejak audit UU PDP No. 27/2022"),
                        new Tag().name("Admin Analytics & RBAC").description("Dashboard analitik, AI routing metrics, & audit keamanan (Khusus ADMIN)"),
                        new Tag().name("Prototype Compatibility").description("Fallback aman untuk fitur prototype di luar MVP inti (Split Bill, Jadwal Rutin, QRIS)")
                ))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT Bearer Access Token dari /api/v1/auth/login, /biometric, atau /refresh.")));
    }

    @Bean
    public OpenApiCustomizer globalErrorResponsesCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            Content errorJsonContent = new Content().addMediaType(
                    org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiResponseVoid"))
            );
            openApi.getPaths().values().forEach(pathItem ->
                    pathItem.readOperations().forEach(operation -> {
                        ApiResponses responses = operation.getResponses();
                        if (responses == null) {
                            responses = new ApiResponses();
                            operation.setResponses(responses);
                        }
                        responses.putIfAbsent("400", new ApiResponse()
                                .description("Validation error or malformed request payload (NARA-4000)")
                                .content(errorJsonContent));
                        responses.putIfAbsent("401", new ApiResponse()
                                .description("Unauthorized, expired, or revoked session/token (NARA-4001/4002/4017)")
                                .content(errorJsonContent));
                        responses.putIfAbsent("403", new ApiResponse()
                                .description("Forbidden or inactive/locked account (NARA-4004/4011)")
                                .content(errorJsonContent));
                        responses.putIfAbsent("429", new ApiResponse()
                                .description("Rate limit exceeded (NARA-4009)")
                                .content(errorJsonContent));
                        responses.putIfAbsent("500", new ApiResponse()
                                .description("Internal server error (NARA-5000)")
                                .content(errorJsonContent));
                    })
            );
        };
    }
}
