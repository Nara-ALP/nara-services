package id.bni.nara.unit;

import id.bni.nara.module.assistant.parser.RecipientSlotResolver;
import id.bni.nara.module.assistant.parser.RecipientSlotResolver.RecipientCandidate;
import id.bni.nara.module.assistant.repository.RecipientCandidateRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecipientSlotResolverTest {

    private final RecipientCandidateRepository candidateRepository = mock(RecipientCandidateRepository.class);
    private final RecipientSlotResolver resolver = new RecipientSlotResolver(candidateRepository);

    private final List<RecipientCandidate> candidates = List.of(
            new RecipientCandidate("Siti BNI", "Siti Rahmawati"),
            new RecipientCandidate("Siti Mandiri", "Siti Aminah"),
            new RecipientCandidate("Budi Kos", "Budi Santoso"),
            new RecipientCandidate("Andi Kantor", "Andi Wijaya")
    );

    @Test
    void resolvesConversationalNameWithoutKeKeywordAndPreservesDisambiguation() {
        var sitiMatch = resolver.resolveAliasFromCandidates("eh tolong kirimin siti dua ratus dong", candidates);
        assertThat(sitiMatch).contains("siti");

        var andiMatch = resolver.resolveAliasFromCandidates("lunasi utang aku ke andi wijaya setengah juta", candidates);
        assertThat(andiMatch).contains("andi");
    }

    @Test
    void resolvesMildTypoViaFuzzyLevenshteinSimilarity() {
        var typoMatch = resolver.resolveAliasFromCandidates("oper dana buat budy 300k sekarang", candidates);
        assertThat(typoMatch).contains("Budi Kos");
    }

    @Test
    void returnsEmptyWhenNoCandidateMatches() {
        var none = resolver.resolveAliasFromCandidates("tolong kirim ke orang asing 100rb", candidates);
        assertThat(none).isEmpty();
    }

    @Test
    void resolvesTranspositionAndExtraLetterTyposOnShortNames() {
        assertThat(resolver.resolveAliasFromCandidates("transfer ke anid 200k", candidates)).contains("Andi Kantor");
        assertThat(resolver.resolveAliasFromCandidates("transfer ke andii 200k", candidates)).contains("Andi Kantor");
    }

    @Test
    void ambiguousFuzzyTypoKeepsDisambiguationInsteadOfPickingFirst() {
        var twoAndis = List.of(
                new RecipientCandidate("Andi Wijaya", "Andi Wijaya"),
                new RecipientCandidate("Andi Pratama", "Andi Pratama")
        );
        assertThat(resolver.resolveAliasFromCandidates("transfer ke anid 200k", twoAndis)).contains("andi");
    }

    @Test
    void resolveAliasForUserDelegatesQueryToRecipientCandidateRepository() {
        when(candidateRepository.findActiveCandidatesByUserId("usr_01")).thenReturn(candidates);
        assertThat(resolver.resolveAliasForUser("usr_01", "oper dana buat budy 300k")).contains("Budi Kos");
    }
}
