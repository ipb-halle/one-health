/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source.testHandler;

import de.ipb_halle.curator.fields.AbstractField;
import de.ipb_halle.curator.metadata.FieldDefinition;
import de.ipb_halle.curator.onehealth.Element;
import de.ipb_halle.curator.onehealth.SynonymMatcher;
import de.ipb_halle.curator.source.AbstractImportHandler;
import de.ipb_halle.curator.source.DataSource;
import de.ipb_halle.curator.source.ElementMapping;
import de.ipb_halle.curator.source.FieldMapping;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collection;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/**
 * Simple ImportHandler for testing purposes
 * @author fblocal
 */
public class TestOrganismImportHandler extends AbstractImportHandler {

    private static final String SYNONYM = "SYNONYM";

    private SynonymMatcher synonymMatcher;

    @Override
    public void importSource(DataSource dataSource) throws IOException {
        synonymMatcher = createSynonymMatcher(dataSource);
        String file = dataSource.getSourceUrl().getFile();
        InputStream input = this.getClass().getResourceAsStream(file);
        parseSource(dataSource, input);
    }

    private void parseSource(DataSource dataSource, InputStream input) throws IOException {
        try (var reader = new InputStreamReader(input)) {
            CSVParser parser = CSVParser.parse(reader, CSVFormat.DEFAULT.builder()
                    .setHeader()
                    .setSkipHeaderRecord(true)
                    .get());
            parser.forEach(record ->  parseRecord(dataSource, record));
        }
    }

    private void parseRecord(DataSource dataSource, CSVRecord record) {
        reset();
        Element elementDTO = parseElement(dataSource, record);
        parseFields(dataSource, record, elementDTO);
        save();
    }

    private Element parseElement(DataSource dataSource, CSVRecord record) {
        for (ElementMapping em : (Collection<ElementMapping>) dataSource.getElementMappings().values()) {
            String value = record.get(em.getSourceFieldName());
            FieldDefinition fieldDefinition = em.getIdentityMappingField();
            AbstractField queryField = createField(null, fieldDefinition, value);
            Element elementDTO = elementService.loadByFieldValue(queryField).orElse(null);
            if (elementDTO == null) {
                return createElement(em.getElementType(), fieldDefinition, value);
            }
            addElement(elementDTO);
            return elementDTO;
        }
        return null;
    }

    private void parseFields(DataSource dataSource, CSVRecord record, Element elementDTO) {
        for (FieldMapping fm : (Collection<FieldMapping>) dataSource.getFieldMappings().values()) {
            String value = record.get(fm.getSourceFieldName());
            FieldDefinition fieldDefinition = fm.getMappingField();
            if (SYNONYM.equals(fieldDefinition.getElementType().getId())) {
                addSynonym(elementDTO, value,
                        fm.getFixedValue().orElse(SynonymMatcher.NEUTRAL_KIND), synonymMatcher);
            } else if (elementDTO.getField(fieldDefinition.getName()) == null) {
                AbstractField field = createField(elementDTO.getId(), fieldDefinition, value);
                elementDTO.addField(field);
            }
        }
    }
}
