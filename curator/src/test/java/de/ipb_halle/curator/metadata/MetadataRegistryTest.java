/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.metadata;

import de.ipb_halle.curator.TestcontainersConfiguration;
import de.ipb_halle.curator.metadata.ElementType.ElementClass;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;


import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
@Import(TestcontainersConfiguration.class)
class MetadataRegistryTest {

    @Autowired
    private MetadataRegistry registry;

    @Test
    void isInitialized_afterStartup() {
        assertThat(registry.isInitialized()).isTrue();
    }

    @Test
    void getElementTypeById_returnsOrganismRecord() {
        ElementType organism = registry.getElementType("ORGANISM");

        assertThat(organism).isNotNull();
        assertThat(organism.getElementClass()).isEqualTo(ElementClass.NODE);
        assertThat(organism.getUiColor().longValue()).isEqualTo(0x297e00);
        assertThat(organism.getFieldDefinitions().size()).isEqualTo(4);
    }

    @Test
    void getElementTypeById_returnsSynonymAndSourceRecords() {
        ElementType synonym = registry.getElementType("SYNONYM");
        assertThat(synonym).isNotNull();
        assertThat(synonym.getElementClass()).isEqualTo(ElementClass.NODE);
        assertThat(synonym.getFieldDefinitions().size()).isEqualTo(3);

        FieldDefinition synonymKind = registry.getFieldDefinition("SYNONYM:kind");
        assertThat(synonymKind.getFieldType()).isEqualTo(FieldType.ENUM);
        Map<String, DynEnum> synonymKinds = registry.getDynEnumsByFieldId(synonymKind.getId());
        assertThat(synonymKinds).containsKeys(
                "SYNONYM", "SCIENTIFIC_NAME", "EQUIVALENT_NAME", "BLAST_NAME",
                "GENBANK_COMMON_NAME", "IN_PART", "LAYPERSON", "MISSPELLING",
                "MISNOMER", "ACRONYM");
        assertThat(synonymKinds.get("MISNOMER").getDescription())
                .contains("http://purl.obolibrary.org/obo/OMO_0003007");

        ElementType source = registry.getElementType("SOURCE");
        assertThat(source).isNotNull();
        assertThat(source.getElementClass()).isEqualTo(ElementClass.NODE);
        assertThat(source.getFieldDefinitions().size()).isEqualTo(5);

        FieldDefinition sourceKind = registry.getFieldDefinition("SOURCE:kind");
        assertThat(sourceKind.getFieldType()).isEqualTo(FieldType.ENUM);
        Map<String, DynEnum> sourceKinds = registry.getDynEnumsByFieldId(sourceKind.getId());
        assertThat(sourceKinds).containsKeys("PAPER", "BOOK", "DATABASE");

        assertThat(registry.getElementType("HAS_SYNONYM").getElementClass()).isEqualTo(ElementClass.EDGE);
        assertThat(registry.getElementType("SOURCED_FROM").getElementClass()).isEqualTo(ElementClass.EDGE);
    }

    @Test
    void getElementType_unknownIdThrows_findReturnsEmpty() {
        Assertions.assertThatThrownBy(() -> registry.getElementType("NO_SUCH_TYPE"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(registry.findElementType("NO_SUCH_TYPE")).isEmpty();
        assertThat(registry.findElementType("ORGANISM")).isPresent();
    }

    @Test
    void testFieldDefinition() {
        FieldDefinition fieldDef = registry.getFieldDefinition("ORGANISM:primary name");
        assertThat(fieldDef.getName()).isEqualTo("primary name");
        assertThat(fieldDef.getDescription()).isEqualTo("primary node name");
        assertThat(fieldDef.getKey()).isEqualTo("ORGANISM:primary name");
        assertThat(fieldDef.isMandatory()).isFalse();
        assertThat(fieldDef.isMultivalued()).isFalse();
        ElementType et = fieldDef.getElementType();
        assertThat(et.getId()).isEqualTo("ORGANISM");
        assertThat(et.getElementClass()).isEqualTo(ElementClass.NODE);
        assertThat(et.getName()).isEqualTo("Organism");
        assertThat(et.getDescription()).isEqualTo("Living cellular organism");
        FieldType ft =fieldDef.getFieldType();
        assertThat(ft).isEqualTo(FieldType.TEXT);
        assertThat(ft.getTableName()).isEqualTo("text_fields");
    }

    @Test
    void isRelationAllowed_checksRelationTypes() {
        ElementType organism = registry.getElementType("ORGANISM");
        ElementType hasSynonym = registry.getElementType("HAS_SYNONYM");
        ElementType synonym = registry.getElementType("SYNONYM");
        ElementType source = registry.getElementType("SOURCE");

        assertThat(registry.isRelationAllowed(organism, hasSynonym, synonym)).isTrue();
        assertThat(registry.isRelationAllowed(organism, hasSynonym, source)).isFalse();
    }

    @Test
    void testMultiInitializationFails() {
        Assertions.assertThatThrownBy(() -> registry.initializeRelationTypes(null))
                .isInstanceOf(RuntimeException.class);
        Assertions.assertThatThrownBy(() -> registry.initializeDynEnums(null))
                .isInstanceOf(RuntimeException.class);
        Assertions.assertThatThrownBy(() -> registry.initializeElementTypes(null))
                .isInstanceOf(RuntimeException.class);
        Assertions.assertThatThrownBy(() -> registry.initializeFieldDefinitions(null))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void testDynEnum() {
        final int enumFieldId = registry.getFieldDefinition("ORGANISM:Growth form").getId();
        final int textFieldId = registry.getFieldDefinition("ORGANISM:primary name").getId();
        final int intFieldId = registry.getFieldDefinition("ORGANISM:NCBItaxonId").getId();
        DynEnum dynEnum = registry.getDynEnum(enumFieldId, "SHRUB");
        assertThat(dynEnum.getId()).isGreaterThan(0);
        assertThat(dynEnum.getFieldDefinitionId()).isEqualTo(enumFieldId);
        assertThat(dynEnum.getLabel()).isEqualTo("SHRUB");
        assertThat(dynEnum.getDescription()).isEqualTo("plant growing as a shrub");
        Map<String, DynEnum> map = registry.getDynEnumsByFieldId(enumFieldId);
        assertThat(map.size()).isEqualTo(3);
        assertThat(registry.getDynEnum(enumFieldId, "PLANET")).isNull();
        assertThat(registry.getDynEnum(enumFieldId, " shrub ")).isSameAs(dynEnum);
        assertThat(registry.getDynEnum(enumFieldId, 999999)).isNull();
        dynEnum = new DynEnum(null, enumFieldId, "MOSS", "growth form of Bryophytes");
        registry.registerDynEnum(dynEnum);
        assertThat(registry.getDynEnum(enumFieldId, "MOSS").getId()).isGreaterThan(0);

        registry.registerDynEnum(new DynEnum(null, enumFieldId, "TREE_LIKE", "test"));
        assertThat(registry.getDynEnum(enumFieldId, "tree-like")).isNotNull();
        assertThat(registry.getDynEnum(enumFieldId, "Tree like")).isNotNull();

        // attempts to lookup or register illegal values result in IllegalArgumentExceptions
        Assertions.assertThatThrownBy(() -> registry.getDynEnumsByFieldId(intFieldId))
                .isInstanceOf(IllegalArgumentException.class);

        Assertions.assertThatThrownBy(() -> registry.getDynEnum(textFieldId, 1))
                .isInstanceOf(IllegalArgumentException.class);

        Assertions.assertThatThrownBy(() -> registry.getDynEnum(textFieldId, "PLANET"))
                .isInstanceOf(IllegalArgumentException.class);

        final DynEnum temp1 = new DynEnum(null, intFieldId, "CAR", "Motorized vehicle");
        Assertions.assertThatThrownBy(() -> registry.registerDynEnum(temp1))
                .isInstanceOf(IllegalArgumentException.class);

        final DynEnum temp2 = new DynEnum(null, enumFieldId, "MOSS", "growth form of Bryophytes");
        Assertions.assertThatThrownBy(() -> registry.registerDynEnum(temp2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
