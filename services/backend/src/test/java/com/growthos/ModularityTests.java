package com.growthos;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

    @Test
    void verifiesModuleBoundariesAndNoCycles() {
        ApplicationModules.of(GrowthOsApplication.class).verify();
    }
}
