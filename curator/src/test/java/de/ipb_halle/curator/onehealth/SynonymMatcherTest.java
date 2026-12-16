/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class SynonymMatcherTest {

    @Test
    void strict_requiresEqualKind() {
        SynonymMatcher matcher = new SynonymMatcher(SynonymMatch.STRICT, Set.of());
        assertThat(matcher.matches("MISNOMER", "MISNOMER")).isTrue();
        assertThat(matcher.matches("SYNONYM", "MISNOMER")).isFalse();
    }

    @Test
    void nameOnly_ignoresKind() {
        assertThat(SynonymMatcher.nameOnly().matches("MISNOMER", "BLAST_NAME")).isTrue();
    }

    @Test
    void excluding_rejectsExcludedExistingKinds() {
        SynonymMatcher matcher = new SynonymMatcher(SynonymMatch.EXCLUDING, Set.of("MISNOMER", "MISSPELLING"));
        assertThat(matcher.matches("MISNOMER", "SYNONYM")).isFalse();
        assertThat(matcher.matches("SYNONYM", "SYNONYM")).isTrue();
        assertThat(matcher.matches("BLAST_NAME", "SYNONYM")).isTrue();
    }

    @Test
    void fromParameters_parsesModeAndKinds() {
        SynonymMatcher matcher = SynonymMatcher.fromParameters("EXCLUDING", "MISNOMER, MISSPELLING");
        assertThat(matcher.matches("MISSPELLING", "SYNONYM")).isFalse();
        assertThat(SynonymMatcher.fromParameters(null, null).matches("MISNOMER", "SYNONYM")).isTrue();
        assertThatThrownBy(() -> SynonymMatcher.fromParameters("FUZZY", null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
