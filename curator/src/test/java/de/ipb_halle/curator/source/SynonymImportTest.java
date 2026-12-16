/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import de.ipb_halle.curator.DbTestHelper;
import de.ipb_halle.curator.TestcontainersConfiguration;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.Element;
import de.ipb_halle.curator.onehealth.ElementService;
import de.ipb_halle.curator.onehealth.RelationDTO;
import de.ipb_halle.curator.onehealth.RelationService;
import de.ipb_halle.curator.onehealth.SynonymMatch;
import de.ipb_halle.curator.onehealth.SynonymMatcher;
import de.ipb_halle.curator.onehealth.SynonymService;
import java.util.List;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
@Import(TestcontainersConfiguration.class)
public class SynonymImportTest {

    public static class Handler extends AbstractImportHandler {
        @Override
        public void importSource(DataSource source) {
        }

        Element synonym(Element parent, String name, String kind, SynonymMatcher matcher) {
            return addSynonym(parent, name, kind, matcher);
        }

        void persist() {
            save();
            reset();
        }
    }

    private static final SynonymMatcher STRICT = new SynonymMatcher(SynonymMatch.STRICT, Set.of());

    @Autowired
    private PostgreSQLContainer container;

    @Autowired
    private ImportHandlerFactory factory;

    @Autowired
    private MetadataRegistry registry;

    @Autowired
    private RelationService relationService;

    @Autowired
    private ElementService elementService;

    private Handler handler;
    private Element parent;

    @BeforeEach
    void setUp() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            helper.deleteElements();
            parent = new Element(helper.createElement("ORGANISM"), registry.getElementType("ORGANISM"));
        }
        handler = (Handler) factory.build(Handler.class);
    }

    private List<Element> storedSynonyms() {
        return relationService.loadByLeftId(parent.getId()).stream()
                .map(RelationDTO::getRight)
                .map(r -> elementService.loadById(r.getId()).orElseThrow())
                .toList();
    }

    @Test
    public void reimportWithSameNameAndKind_createsNoDuplicates() {
        handler.synonym(parent, "apple tree", "LAYPERSON", STRICT);
        handler.synonym(parent, "apple tree", "LAYPERSON", STRICT);
        handler.persist();
        handler.synonym(parent, "apple tree", "LAYPERSON", STRICT);
        handler.persist();

        assertThat(storedSynonyms()).hasSize(1);
        assertThat(relationService.loadByLeftId(parent.getId())).hasSize(1);
    }

    @Test
    public void strictMatching_keepsSameNameWithOtherKind() {
        handler.synonym(parent, "malus", "MISNOMER", STRICT);
        handler.synonym(parent, "malus", "BLAST_NAME", STRICT);
        handler.persist();

        assertThat(storedSynonyms()).hasSize(2);
    }

    @Test
    public void laterSourceWithKind_updatesNeutralKind() {
        handler.synonym(parent, "malus", SynonymMatcher.NEUTRAL_KIND, SynonymMatcher.nameOnly());
        handler.persist();
        handler.synonym(parent, "malus", "MISNOMER", SynonymMatcher.nameOnly());
        handler.persist();

        List<Element> synonyms = storedSynonyms();
        assertThat(synonyms).hasSize(1);
        assertThat(SynonymService.getKind(synonyms.get(0))).isEqualTo("MISNOMER");
    }

    @Test
    public void nameOnlyMatching_keepsSpecificKind() {
        handler.synonym(parent, "malus", "MISNOMER", STRICT);
        handler.persist();
        handler.synonym(parent, "malus", SynonymMatcher.NEUTRAL_KIND, SynonymMatcher.nameOnly());
        handler.persist();

        List<Element> synonyms = storedSynonyms();
        assertThat(synonyms).hasSize(1);
        assertThat(SynonymService.getKind(synonyms.get(0))).isEqualTo("MISNOMER");
    }

    @Test
    public void excludingMatcher_ignoresExistingMisnomer() {
        SynonymMatcher excluding = new SynonymMatcher(SynonymMatch.EXCLUDING, Set.of("MISNOMER"));
        handler.synonym(parent, "malus", "MISNOMER", STRICT);
        handler.persist();
        handler.synonym(parent, "malus", SynonymMatcher.NEUTRAL_KIND, excluding);
        handler.persist();

        assertThat(storedSynonyms()).hasSize(2);
    }
}
