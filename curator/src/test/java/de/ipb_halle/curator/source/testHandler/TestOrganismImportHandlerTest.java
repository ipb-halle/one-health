/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source.testHandler;

import de.ipb_halle.curator.DbTestHelper;
import de.ipb_halle.curator.TestcontainersConfiguration;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.ElementService;
import de.ipb_halle.curator.source.ImportHandler;
import de.ipb_halle.curator.source.ImportHandlerFactory;
import de.ipb_halle.curator.source.SourceRegistry;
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
public class TestOrganismImportHandlerTest {

    @Autowired
    private PostgreSQLContainer container;

    @Autowired
    private SourceRegistry sourceRegistry;

    @Autowired
    private ImportHandlerFactory factory;

    @Autowired
    private ElementService elementService;

    @Autowired
    private MetadataRegistry registry;

    @Test
    public void importIsIdempotentAndCreatesSynonymElements() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            helper.deleteElements();
        }
        for (int run = 0; run < 2; run++) {
            ImportHandler handler = factory.build(TestOrganismImportHandler.class);
            handler.importSource(sourceRegistry.getDataSourceById("CSV_ORGANISMS"));
        }

        assertThat(elementService.loadByType(registry.getElementType("ORGANISM"))).hasSize(3);
        assertThat(elementService.loadByType(registry.getElementType("SYNONYM"))).hasSize(3);
        assertThat(elementService.loadByType(registry.getElementType("HAS_SYNONYM"))).hasSize(3);
    }
}
