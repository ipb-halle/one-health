/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import java.io.IOException;

/**
 *
 * @author fblocal
 */
public interface ImportHandler {

    public ImportHandler setServices(ImportServices services);

    public void importSource(DataSource source) throws IOException;

}
