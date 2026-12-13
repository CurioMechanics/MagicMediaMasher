/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package com.tsc.mediamagicmasher;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class DependencyChecker {

    public static String resolveBinary(String configuredCommand) {
        if (configuredCommand == null || configuredCommand.isBlank()) {
            return null;
        }
        String cmd = configuredCommand.trim();

        // 1. Direct path check (e.g., /usr/bin/picard or ~/.local/bin/ffmpeg-normalize)
        File directFile = new File(cmd);
        if (directFile.isAbsolute() && directFile.isFile() && directFile.canExecute()) {
            return directFile.getAbsolutePath();
        }

        // 2. Search system PATH + common user bin folders (like pipx ~/.local/bin)
        List<String> searchDirs = new ArrayList<>();
        String sysPath = System.getenv("PATH");
        if (sysPath != null && !sysPath.isBlank()) {
            searchDirs.addAll(List.of(sysPath.split(File.pathSeparator)));
        }
        String home = System.getProperty("user.home");
        searchDirs.add(Path.of(home, ".local", "bin").toString());
        searchDirs.add("/usr/local/bin");

        for (String dir : searchDirs) {
            Path candidate = Path.of(dir, cmd);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        return null;
    }
}

