/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.fields.integer;

import de.ipb_halle.curator.DbTestHelper;
import de.ipb_halle.curator.FieldFixture;
import de.ipb_halle.curator.TestDataCreator;
import de.ipb_halle.curator.TestcontainersConfiguration;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.ElementIoTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 *
 * @author fblocal
 */
@SpringBootTest
@Testcontainers
@Import(TestcontainersConfiguration.class)
public class IntegerFieldIoTest {

    public final static String INTEGERFIELDS_CSV = "integer_fields.csv";
    public final static String BROKEN_CSV_1 = "dyn_enum_broken_1.csv";
    public final static String BROKEN_CSV_2 = "dyn_enum_broken_2.csv";

    public final static String INTEGERFIELD_NAME = "ORGANISM:NCBItaxonId";
    public final static String INTEGERFIELD_QUERY = "INSERT INTO integer_fields (element_id, field_id, field_order, value) VALUES (?,?,?,?)";

    @Autowired
    private PostgreSQLContainer container;

    @Autowired
    private MetadataRegistry registry;

    @Autowired
    private TestDataCreator creator;

    @Autowired
    private IntegerFieldWriter writer;

    @Autowired
    private IntegerFieldReader reader;

    /**
     * Method to generate the initial test data.
     */
    private void createTextFields(DbTestHelper helper) {
        int nameFieldId = registry.getFieldDefinition(INTEGERFIELD_NAME).getId();

        helper.dbUpdate(INTEGERFIELD_QUERY, UUID.fromString(ElementIoTest.ORGANISM_ID1),
                nameFieldId, 0, 38868);
    }

    @Test
    public void testReaderAndWriter() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            creator.setupElements(helper);

            byte[] fixture = FieldFixture.load(this.getClass(), INTEGERFIELDS_CSV, registry);
            InputStream input = new ByteArrayInputStream(fixture);

            /*
             * for generation of test data use this instead of the 'OutputStream output = ByteArrayOutputStream(...);': below
             *
             * createTextFields(helper);
             * OutputStream outputStream = new FileOutputStream("/tmp/integer_fields.csv");
             */

            OutputStream outputStream = new ByteArrayOutputStream();
            DigestOutputStream output = new DigestOutputStream(outputStream, MessageDigest.getInstance("MD5"));

            reader.read(input);
            writer.write(output);
            MessageDigest digest = output.getMessageDigest();
            HexFormat format = HexFormat.of().withLowerCase();
            assertThat(format.formatHex(digest.digest())).isEqualTo(format.formatHex(MessageDigest.getInstance("MD5").digest(fixture)));
        }
    }

    @Test
    public void testIllegalDynEnum() throws Exception {
        try (DbTestHelper helper = new DbTestHelper(container)) {
            creator.setupElements(helper);

            final InputStream input1 = new ByteArrayInputStream(FieldFixture.load(this.getClass(), BROKEN_CSV_1, registry));
            Assertions.assertThatThrownBy(() -> reader.read(input1))
                    .isExactlyInstanceOf(IllegalArgumentException.class);
            final InputStream input2 = new ByteArrayInputStream(FieldFixture.load(this.getClass(), BROKEN_CSV_2, registry));
            Assertions.assertThatThrownBy(() -> reader.read(input2))
                    .isExactlyInstanceOf(IllegalArgumentException.class);
        }
    }
}
