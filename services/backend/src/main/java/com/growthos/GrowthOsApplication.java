package com.growthos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.util.TimeZone;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GrowthOsApplication {

    public static void main(String[] args) {
        // Enforce UTC across JVM and JDBC startup (avoids legacy OS alias issues like Asia/Calcutta on PG17+).
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(GrowthOsApplication.class, args);
    }
}
