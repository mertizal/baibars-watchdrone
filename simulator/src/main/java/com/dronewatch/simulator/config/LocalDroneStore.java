package com.dronewatch.simulator.config;

import com.dronewatch.simulator.domain.SimulatedDroneConfig;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

@Component
public class LocalDroneStore {
    private static final TypeReference<List<SimulatedDroneConfig>> CONFIG_LIST = new TypeReference<>() {};
    private final ObjectMapper objectMapper;
    private final Path stateFile;

    @Autowired
    public LocalDroneStore(ObjectMapper objectMapper, org.springframework.core.env.Environment environment) {
        this(objectMapper, Path.of(environment.getProperty("dronewatch.simulator.state-file",
                "simulator/local-drones.json")));
    }

    public LocalDroneStore(ObjectMapper objectMapper, Path stateFile) {
        this.objectMapper = objectMapper;
        this.stateFile = stateFile.toAbsolutePath();
    }

    public synchronized List<SimulatedDroneConfig> load() throws IOException {
        if (!Files.exists(stateFile)) return List.of();
        return objectMapper.readValue(stateFile.toFile(), CONFIG_LIST);
    }

    public synchronized void save(List<SimulatedDroneConfig> configs) throws IOException {
        Path parent = stateFile.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tempFile = Files.createTempFile(parent, "local-drones-", ".tmp");
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(tempFile.toFile(), configs);
            setOwnerOnlyPermissions(tempFile);
            try {
                Files.move(tempFile, stateFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException atomicMoveUnsupported) {
                Files.move(tempFile, stateFile, StandardCopyOption.REPLACE_EXISTING);
            }
            setOwnerOnlyPermissions(stateFile);
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    private static void setOwnerOnlyPermissions(Path path) {
        try {
            Files.setPosixFilePermissions(path, EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows and some mounted Docker volumes do not expose POSIX permission bits.
        }
    }
}
