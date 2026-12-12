package com.pulseroute;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PulseRouteApplication {
    public static void main(String[] args) {
        SpringApplication.run(PulseRouteApplication.class, args);
    }
}
