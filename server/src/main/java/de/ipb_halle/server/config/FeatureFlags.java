package de.ipb_halle.server.config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FeatureFlags {
    @Value("${feature.document-upload-enabled}")
    private boolean documentUploadEnabled;

    public boolean isDocumentUploadEnabled() {
        return documentUploadEnabled;
    }

    public void setDocumentUploadEnabled(boolean documentUploadEnabled) {
        this.documentUploadEnabled = documentUploadEnabled;
    }
}