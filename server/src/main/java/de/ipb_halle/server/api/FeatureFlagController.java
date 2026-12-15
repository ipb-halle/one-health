package de.ipb_halle.server.api;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ipb_halle.server.config.FeatureFlags;

import java.util.Map;


@RestController
public class FeatureFlagController {
    
    private FeatureFlags featureFlags;

    public FeatureFlagController(FeatureFlags featureFlags) {
        this.featureFlags = featureFlags;
    }
    
    @GetMapping("/api/features/document-upload")
    public Map<String, Boolean> getDocumentUploadFlag() {
        return Map.of("enabled", featureFlags.isDocumentUploadEnabled());
    }
}
