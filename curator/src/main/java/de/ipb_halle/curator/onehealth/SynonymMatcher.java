/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Decides whether an existing synonym matches an incoming one with the same name.
 * Immutable helper, not a bean.
 */
public final class SynonymMatcher {

    /** Kind of synonyms for which the source did not state a kind. */
    public static final String NEUTRAL_KIND = "SYNONYM";

    private final SynonymMatch mode;
    private final Set<String> excludedKinds;

    public SynonymMatcher(SynonymMatch mode, Set<String> excludedKinds) {
        this.mode = mode;
        this.excludedKinds = Set.copyOf(excludedKinds);
    }

    public static SynonymMatcher nameOnly() {
        return new SynonymMatcher(SynonymMatch.NAME_ONLY, Set.of());
    }

    /**
     * Creates a matcher from data source parameters.
     *
     * @param mode name of a {@link SynonymMatch}; {@code null} selects {@code NAME_ONLY}
     * @param excludedKinds comma separated kind labels; may be {@code null}
     */
    public static SynonymMatcher fromParameters(String mode, String excludedKinds) {
        SynonymMatch match = (mode == null) ? SynonymMatch.NAME_ONLY : SynonymMatch.valueOf(mode.trim());
        Set<String> excluded = (excludedKinds == null) ? Set.of()
                : Arrays.stream(excludedKinds.split(","))
                        .map(String::trim)
                        .filter(k -> ! k.isEmpty())
                        .collect(Collectors.toSet());
        return new SynonymMatcher(match, excluded);
    }

    /**
     * @param existingKind kind label of the stored synonym
     * @param incomingKind kind label of the synonym to be imported
     */
    public boolean matches(String existingKind, String incomingKind) {
        return switch (mode) {
            case STRICT -> existingKind.equals(incomingKind);
            case NAME_ONLY -> true;
            case EXCLUDING -> ! excludedKinds.contains(existingKind);
        };
    }
}
