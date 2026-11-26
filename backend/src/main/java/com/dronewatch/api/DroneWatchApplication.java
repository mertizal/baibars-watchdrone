package com.dronewatch.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DroneWatchApplication {
    public static void main(String[] args) {
        SpringApplication.run(DroneWatchApplication.class, args);
    }
}
