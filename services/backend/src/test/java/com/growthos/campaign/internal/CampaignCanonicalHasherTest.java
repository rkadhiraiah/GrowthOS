package com.growthos.campaign.internal;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CampaignCanonicalHasherTest {

    @Test
    void producesIdenticalHashRegardlessOfKeyOrderAndChangesOnMutation() {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("templateId", "t1");
        a.put("maxRecipients", 10);
        a.put("params", Map.of("b", "2", "a", "1"));

        Map<String, Object> b = new LinkedHashMap<>();
        b.put("maxRecipients", 10);
        b.put("params", Map.of("a", "1", "b", "2"));
        b.put("templateId", "t1");

        String hashA = CampaignCanonicalHasher.sha256OfSnapshot(a);
        String hashB = CampaignCanonicalHasher.sha256OfSnapshot(b);
        assertThat(hashA).isEqualTo(hashB).hasSize(64);

        b.put("maxRecipients", 11);
        assertThat(CampaignCanonicalHasher.sha256OfSnapshot(b)).isNotEqualTo(hashA);
    }

    @Test
    void rendersTemplatePlaceholdersSafely() {
        String rendered = CampaignCanonicalHasher.renderTemplate(
                "Hello {{name}}, enjoy {{discount}}% off!",
                Map.of("name", "Asha", "discount", "20")
        );
        assertThat(rendered).isEqualTo("Hello Asha, enjoy 20% off!");
    }
}
