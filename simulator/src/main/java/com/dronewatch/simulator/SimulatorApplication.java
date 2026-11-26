package com.dronewatch.simulator;

import com.dronewatch.simulator.command.SimulatorCommands;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.Arrays;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class SimulatorApplication {
    private static final String[] COMMANDS = {"seed", "seed-demo", "restore", "list", "remove", "set"};

    public static void main(String[] args) {
        if (args.length > 0 && Arrays.asList(COMMANDS).contains(args[0])) {
            try {
                new SimulatorCommands(new ObjectMapper()).execute(args);
            } catch (Exception exception) {
                System.err.println("Simulator command failed: " + exception.getMessage());
                System.exit(1);
            }
            return;
        }
        SpringApplication.run(SimulatorApplication.class, args);
    }
}
