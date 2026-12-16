/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import de.ipb_halle.curator.DbTestHelper;
import de.ipb_halle.curator.TestcontainersConfiguration;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
@Import(TestcontainersConfiguration.class)
public class RelationServiceTest {

    @Autowired
    private PostgreSQLContainer container;

    @Autowired
    private MetadataRegistry registry;

    @Autowired
    private RelationService service;

    private Element element(DbTestHelper helper, String typeId) {
        UUID id = helper.createElement(typeId);
        return new Element(id, registry.getElementType(typeId));
    }

    @Test
    public void testSaveAndLoadAllowedRelation() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            helper.deleteElements();
            Element organism = element(helper, "ORGANISM");
            Element edge = element(helper, "HAS_SYNONYM");
            Element synonym = element(helper, "SYNONYM");

            assertThat(service.save(new RelationDTO(organism, edge, synonym))).isPresent();

            List<RelationDTO> loaded = service.loadByLeftId(organism.getId());
            assertThat(loaded).hasSize(1);
            assertThat(loaded.get(0).getEdge().getId()).isEqualTo(edge.getId());
            assertThat(loaded.get(0).getRight().getId()).isEqualTo(synonym.getId());
            assertThat(loaded.get(0).getRight().getType().getId()).isEqualTo("SYNONYM");
        }
    }

    @Test
    public void testSaveDisallowedRelationIsRejected() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            helper.deleteElements();
            Element organism = element(helper, "ORGANISM");
            Element edge = element(helper, "HAS_SYNONYM");
            Element source = element(helper, "SOURCE");

            assertThat(service.save(new RelationDTO(organism, edge, source))).isEmpty();
            assertThat(service.loadByLeftId(organism.getId())).isEmpty();
        }
    }

    @Test
    public void testFindEdgeByNaturalKey() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            helper.deleteElements();
            Element organism = element(helper, "ORGANISM");
            Element edge = element(helper, "HAS_SYNONYM");
            Element synonym = element(helper, "SYNONYM");
            Element other = element(helper, "SYNONYM");
            service.save(new RelationDTO(organism, edge, synonym));

            var type = registry.getElementType("HAS_SYNONYM");
            assertThat(service.findEdge(organism.getId(), type, synonym.getId()))
                    .map(Element::getId).contains(edge.getId());
            assertThat(service.findEdge(organism.getId(), type, other.getId())).isEmpty();
        }
    }
}
