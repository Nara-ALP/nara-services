package id.bni.nara.unit;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Automated architecture guard tests (ArchUnit-style, zero external dependencies) locking the
 * Phase 1 & Phase 2 S-O-L-I-D boundaries permanently in CI so regressions fail fast during unit tests.
 */
class SolidArchitectureBoundaryUnitTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java/id/bni/nara");

    @Test
    void commonKernelNeverImportsAnyFeatureModule() throws IOException {
        List<String> violations = findImportViolations(
                MAIN_JAVA.resolve("common"),
                "import id.bni.nara.module."
        );
        assertThat(violations)
                .as("Shared kernel (common/) must never depend on feature modules (DIP)")
                .isEmpty();
    }

    @Test
    void controllersNeverImportRepositoriesOrJpaEntities() throws IOException {
        List<Path> controllers = findJavaFiles(MAIN_JAVA.resolve("module")).stream()
                .filter(p -> p.toString().contains("/controller/"))
                .toList();

        List<String> violations = controllers.stream()
                .flatMap(path -> readLinesMatching(path, line ->
                        line.startsWith("import ") && (line.contains(".repository.") || line.contains(".model.entity."))))
                .toList();

        assertThat(violations)
                .as("Controllers must delegate to services and never touch repositories or JPA entities (SRP)")
                .isEmpty();
    }

    @Test
    void parsersAndAllServicesNeverUseJdbcTemplateDirectly() throws IOException {
        List<String> parserViolations = findContentViolations(
                MAIN_JAVA.resolve("module/assistant/parser"),
                "JdbcTemplate"
        );
        List<String> serviceViolations = findJavaFiles(MAIN_JAVA.resolve("module")).stream()
                .filter(p -> p.toString().contains("/service/"))
                .flatMap(path -> readLinesMatching(path, line -> line.contains("JdbcTemplate")))
                .toList();

        assertThat(parserViolations)
                .as("Parser layer must remain pure logic without JdbcTemplate (SRP)")
                .isEmpty();
        assertThat(serviceViolations)
                .as("Service layer must delegate SQL to repository classes (SRP)")
                .isEmpty();
    }

    @Test
    void accountEffectiveBalanceSetterIsNeverCalledInProductionCode() throws IOException {
        List<String> violations = findContentViolations(MAIN_JAVA, "setEffectiveBalance(");
        assertThat(violations)
                .as("Balance mutations must go through Account.debit()/credit() and AccountBalanceService (DIP/Invariant)")
                .isEmpty();
    }

    @Test
    void settlementServicesDoNotDirectlyImportCrossModuleAccountOrLedgerRepositories() throws IOException {
        Path transfersService = MAIN_JAVA.resolve("module/transfers/service/TransfersService.java");
        Path topupService = MAIN_JAVA.resolve("module/assistant/service/AssistantEwalletTopupService.java");

        assertThat(Files.readString(transfersService))
                .doesNotContain("import id.bni.nara.module.accounts.repository.AccountRepository;");
        assertThat(Files.readString(topupService))
                .doesNotContain("import id.bni.nara.module.accounts.repository.AccountRepository;")
                .doesNotContain("import id.bni.nara.module.transactions.repository.AccountLedgerEntryRepository;");
    }

    @Test
    void aiLayerRespectsSegregatedContractsAndStrategyRouter() throws IOException {
        List<String> sttWorkaround = findContentViolations(MAIN_JAVA, "isSttEnabled(");
        assertThat(sttWorkaround)
                .as("Segregated VoiceSttProvider.isEnabled() replaces isSttEnabled() (ISP/LSP)")
                .isEmpty();

        String routerSrc = Files.readString(MAIN_JAVA.resolve("module/assistant/ai/AiProviderRouter.java"));
        assertThat(routerSrc)
                .doesNotContain("OpenAiCompatibleAiProvider")
                .doesNotContain("GeminiNativeAiProvider")
                .doesNotContain("switch (");
    }

    @Test
    void assistantServiceDispatchesViaStrategyHandlersWithoutActionSwitch() throws IOException {
        String assistantSvcSrc = Files.readString(
                MAIN_JAVA.resolve("module/assistant/service/AssistantService.java")
        );
        assertThat(assistantSvcSrc)
                .doesNotContain("switch (resolved.resolvedAction())")
                .contains("AssistantIntentHandler");
    }

    @Test
    void tier0ParserDelegatesNormalizationAndMutationCriteriaToFocusedComponents() throws IOException {
        Path tier0Path = MAIN_JAVA.resolve("module/assistant/parser/Tier0IndonesianParser.java");
        List<String> lines = Files.readAllLines(tier0Path);
        String src = String.join("\n", lines);

        assertThat(lines.size())
                .as("Tier0IndonesianParser must stay focused (< 450 LOC) after SRP split")
                .isLessThan(450);
        assertThat(src)
                .contains("IndonesianTextNormalizer")
                .contains("MutationCriteriaParser");
    }

    @Test
    void assistantIntentResolverDelegatesFollowUpsAndSelfServiceWithoutInlineRegexes() throws IOException {
        Path resolverPath = MAIN_JAVA.resolve("module/assistant/service/AssistantIntentResolver.java");
        List<String> lines = Files.readAllLines(resolverPath);
        String src = String.join("\n", lines);

        assertThat(lines.size())
                .as("AssistantIntentResolver must stay focused (< 400 LOC) after SRP split")
                .isLessThan(400);
        assertThat(src)
                .doesNotContain("Pattern.compile(")
                .contains("AssistantFollowUpResolver")
                .contains("AssistantSelfServiceResolver");
    }

    @Test
    void gamificationServiceUsesEnumsAndMapperWithoutRawStatusLiterals() throws IOException {
        String src = Files.readString(MAIN_JAVA.resolve("module/gamification/service/GamificationService.java"));
        assertThat(src)
                .contains("GamificationMapper")
                .contains("QuestStatusEnum")
                .contains("VoucherStatusEnum")
                .contains("GamificationPolicyEnum")
                .doesNotContain("\"OFFERED\"")
                .doesNotContain("\"AVAILABLE\"")
                .doesNotContain("\"SPEND_CAP\"");
    }

    private static List<Path> findJavaFiles(Path root) throws IOException {
        try (Stream<Path> stream = Files.walk(root)) {
            return stream.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }

    private static List<String> findImportViolations(Path root, String forbiddenPrefix) throws IOException {
        return findJavaFiles(root).stream()
                .flatMap(path -> readLinesMatching(path, line -> line.startsWith(forbiddenPrefix)))
                .toList();
    }

    private static List<String> findContentViolations(Path root, String forbiddenToken) throws IOException {
        return findJavaFiles(root).stream()
                .flatMap(path -> readLinesMatching(path, line -> line.contains(forbiddenToken)))
                .toList();
    }

    private static Stream<String> readLinesMatching(Path path, java.util.function.Predicate<String> predicate) {
        try {
            List<String> lines = Files.readAllLines(path);
            java.util.ArrayList<String> matches = new java.util.ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                String trimmed = lines.get(i).trim();
                if (predicate.test(trimmed)) {
                    matches.add(path + ":" + (i + 1) + " -> " + trimmed);
                }
            }
            return matches.stream();
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }
}
