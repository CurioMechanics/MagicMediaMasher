

/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

/**
 *
 * @author larry
 */
package com.tsc.mediamagicmasher;

import javafx.application.Platform;
import javafx.scene.control.TextArea;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

public class ScriptRunner {

    public static int executeScript(
            String rawScript,
            Map<String, String> variables,
            TextArea console,
            BooleanSupplier isCancelled,
            BiConsumer<Integer, Integer> onProgress) throws Exception {

        String resolvedScript = rawScript;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            resolvedScript = resolvedScript.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }

        Path tempScript = Files.createTempFile("media_step_", ".sh");
        Files.writeString(tempScript, resolvedScript);
        tempScript.toFile().setExecutable(true);

        ProcessBuilder pb = new ProcessBuilder("/bin/bash", tempScript.toAbsolutePath().toString());
        pb.redirectErrorStream(true);
        pb.environment().putAll(variables);
        pb.environment().put("PYTHONUNBUFFERED", "1");

        Process process = pb.start();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (isCancelled.getAsBoolean()) {
                    process.destroy();
                    break;
                }
                if (line.startsWith("[PROGRESS ") && line.endsWith("]")) {
                    parseProgress(line, onProgress);
                    continue;
                }
                final String out = line + "\n";
                Platform.runLater(() -> console.appendText(out));
            }
        }

        int exitCode = process.waitFor();
        Files.deleteIfExists(tempScript);
        return exitCode;
    }

    private static void parseProgress(String line, BiConsumer<Integer, Integer> onProgress) {
        if (onProgress == null) return;
        try {
            String nums = line.substring(10, line.length() - 1).trim();
            String[] parts = nums.split("/");
            int current = Integer.parseInt(parts[0].trim());
            int total = Integer.parseInt(parts[1].trim());
            Platform.runLater(() -> onProgress.accept(current, total));
        } catch (Exception ignored) {
        }
    }
}

