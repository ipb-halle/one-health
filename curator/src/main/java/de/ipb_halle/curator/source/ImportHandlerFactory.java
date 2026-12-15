/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 *
 * @author fblocal
 */
@Component
public class ImportHandlerFactory {

    @Autowired
    private ImportServices services;

    public ImportHandler build(Class handlerClass) {
        try {
            ImportHandler handler = (ImportHandler) handlerClass
                    .getConstructor(new Class[0])
                    .newInstance();

            return handler.setServices(services);
        } catch (Exception ex) {
            throw new RuntimeException("Instantiation of ImportHandler failed.", ex);
        }
    }
}
