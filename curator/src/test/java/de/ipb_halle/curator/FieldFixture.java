/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator;

import de.ipb_halle.curator.metadata.MetadataRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads CSV fixtures, in which field definition ids are written as {@code ${ELEMENT_TYPE:field name}}
 * and resolved via the {@link MetadataRegistry}, so that tests do not depend on seed data ids.
 */
public final class FieldFixture {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    private FieldFixture() {
    }

    public static byte[] load(Class<?> owner, String resource, MetadataRegistry registry) throws IOException {
        try (InputStream input = owner.getResourceAsStream(resource)) {
            String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = PLACEHOLDER.matcher(text);
            return matcher.replaceAll(m -> Matcher.quoteReplacement(
                    String.valueOf(registry.getFieldDefinition(m.group(1)).getId())))
                    .getBytes(StandardCharsets.UTF_8);
        }
    }
}
