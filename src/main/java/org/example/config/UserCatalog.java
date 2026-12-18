package org.example.config;

import org.example.model.User;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Loads users from a CSV file with columns: username,mobile,imsId (header line optional). */
public final class UserCatalog {

    private UserCatalog() {
    }

    public static List<User> load() {
        Path file = Path.of(Config.USERS_FILE);
        if (!Files.exists(file)) {
            throw new IllegalStateException("Users file not found: " + file.toAbsolutePath()
                    + " (set -Dusers.file=... or create users.csv with columns username,mobile,imsId)");
        }
        List<User> users = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.toLowerCase().startsWith("username,")) {
                    continue;
                }
                String[] p = line.split(",", -1);
                if (p.length < 3 || p[0].isBlank()) {
                    throw new IllegalStateException("Bad line in " + file + ": " + line);
                }
                users.add(new User(p[0].trim(), p[1].trim(), p[2].trim()));
                if (users.size() == Config.USERS_LIMIT) {
                    break;
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + file, e);
        }
        if (users.isEmpty()) {
            throw new IllegalStateException("No users found in " + file);
        }
        return users;
    }
}
