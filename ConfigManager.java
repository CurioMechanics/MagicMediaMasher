/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

/**
 *
 * @author larry
 */
package com.tsc.mediamagicmasher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

public class ConfigManager {

    public final Path configDir = Path.of(System.getProperty("user.home"), ".config", "MediaStagingManager");
    public final Path configFile = configDir.resolve("config.properties");
    public final Path scriptsDir = configDir.resolve("scripts");
        public final Path picardBatchFile = configDir.resolve("picard_batch.txt");
        public static final String DEFAULT_PICARD_BATCH = String.join("\n",
            "CLUSTER",
            "LOOKUP",
            "SCAN",
            "SAVE_MODIFIED",
            "REMOVE_ALL",
            "QUIT",
            ""
    );


    public final Properties props = new Properties();
    public final List<PipelineStep> steps = new ArrayList<>();

    public void init() throws IOException {
        Files.createDirectories(scriptsDir);
        
                if (!Files.exists(picardBatchFile)) {
            Files.writeString(picardBatchFile, DEFAULT_PICARD_BATCH);
        }

        
        String home = System.getProperty("user.home");

        if (Files.exists(configFile)) {
            try (InputStream in = Files.newInputStream(configFile)) {
                props.load(in);
            }
        }

               props.putIfAbsent("inputDir", home + "/Music");
        props.putIfAbsent("outputDir", home + "/Music/Processed");
        props.putIfAbsent("picardBin", "picard");
        props.putIfAbsent("picardBatchMode", "false");
        props.putIfAbsent("ffmpegNormBin", "ffmpeg-normalize");
        props.putIfAbsent("targetLufs", "-14.0");
        props.putIfAbsent("skipRates", "48000,192000");

        String step1Script = String.join("\n",
                "#!/usr/bin/env bash",
                "if [ \"{{PICARD_BATCH_MODE}}\" = \"true\" ]; then",
                "    echo \"Running Picard in Unattended Batch Mode on: {{INPUT_DIR}}\"",
                "    \"{{PICARD_BIN}}\" -e EXEC \"{{PICARD_BATCH_FILE}}\" \"{{INPUT_DIR}}\"",
                "else",
                "    echo \"Launching Picard Interactive GUI on: {{INPUT_DIR}}\"",
                "    \"{{PICARD_BIN}}\" \"{{INPUT_DIR}}\"",
                "fi",
                ""
        );

              String step2Script = String.join("\n",
                "#!/usr/bin/env bash",
                "IN_DIR=\"{{INPUT_DIR}}\"",
                "OUT_DIR=\"{{OUTPUT_DIR}}\"",
                "mkdir -p \"$OUT_DIR\"",
                "mapfile -d '' files < <(find \"$IN_DIR\" -type f \\( -iname \"*.flac\" -o -iname \"*.mp3\" -o -iname \"*.m4a\" \\) -print0)",
                "total=${#files[@]}",
                "echo \"Found $total audio files in $IN_DIR (Target: {{TARGET_LUFS}} LUFS, Skipping: {{SKIP_RATES}} Hz)\"",
                "count=0",
                "for file in \"${files[@]}\"; do",
                "    count=$((count + 1))",
                "    echo \"[PROGRESS $count/$total]\"",
                "    rate=$(ffprobe -v error -select_streams a:0 -show_entries stream=sample_rate -of default=noprint_wrappers=1:nokey=1 \"$file\")",
                "    if [[ \",{{SKIP_RATES}},\" == *\",$rate,\"* ]]; then",
                "        echo \"[SKIP ${rate}Hz] $file\"",
                "        continue",
                "    fi",
                "    rel_path=\"${file#\"$IN_DIR\"/}\"",
                "    rel_dir=$(dirname \"$rel_path\")",
                "    target_folder=\"$OUT_DIR/$rel_dir\"",
                "    mkdir -p \"$target_folder\"",
                "    echo \"[NORMALIZE ${rate}Hz] $rel_path\"",
                "    \"{{FFMPEG_NORM_BIN}}\" \"$file\" -t {{TARGET_LUFS}} -of \"$target_folder\" -ext flac",
                "done",
                ""
        );


        steps.clear();
        steps.add(new PipelineStep(
                "step1_picard",
                "1. Tag & Metadata (Picard)",
                "Tags files via Picard (supports Interactive or Unattended Batch Mode)",
                Boolean.parseBoolean(props.getProperty("step1_picard.enabled", "true")),
                "step1_picard.sh",
                step1Script
        ));

        steps.add(new PipelineStep(
                "step2_normalize",
                "2. Audio Normalization",
                "Normalizes audio to {{TARGET_LUFS}} LUFS, preserving Artist/Album subfolders",
                Boolean.parseBoolean(props.getProperty("step2_normalize.enabled", "true")),
                "step2_normalize.sh",
                step2Script
        ));


        // Load user-created custom steps
        String customIds = props.getProperty("customSteps", "");
        if (!customIds.isBlank()) {
            for (String id : customIds.split(",")) {
                String cleanId = id.trim();
                if (cleanId.isEmpty()) continue;
                String name = props.getProperty(cleanId + ".name", "Custom Step");
                String desc = props.getProperty(cleanId + ".desc", "User-defined script step");
                boolean enabled = Boolean.parseBoolean(props.getProperty(cleanId + ".enabled", "true"));
                String scriptFile = cleanId + ".sh";
                steps.add(new PipelineStep(cleanId, name, desc, enabled, scriptFile, "#!/usr/bin/env bash\necho \"Running " + name + "\"\n"));
            }
        }

        for (PipelineStep step : steps) {
            Path scriptPath = scriptsDir.resolve(step.scriptFileName);
            if (!Files.exists(scriptPath)) {
                Files.writeString(scriptPath, step.defaultTemplate);
            }
        }
    }

    public PipelineStep addCustomStep(String name, String description) throws IOException {
        String id = "custom_" + System.currentTimeMillis();
        String scriptFile = id + ".sh";
        String template = "#!/usr/bin/env bash\necho \"Running custom step: " + name + "\"\necho \"Input: {{INPUT_DIR}} | Output: {{OUTPUT_DIR}}\"\n";
        Files.writeString(scriptsDir.resolve(scriptFile), template);

        PipelineStep step = new PipelineStep(id, name, description, true, scriptFile, template);
        steps.add(step);
        save();
        return step;
    }

    public void deleteCustomStep(PipelineStep step) throws IOException {
        if (!step.id.startsWith("custom_")) return;
        steps.remove(step);
        props.remove(step.id + ".name");
        props.remove(step.id + ".desc");
        props.remove(step.id + ".enabled");
        Files.deleteIfExists(scriptsDir.resolve(step.scriptFileName));
        save();
    }

    public void save() {
        List<String> customIds = new ArrayList<>();
        for (PipelineStep step : steps) {
            props.setProperty(step.id + ".enabled", String.valueOf(step.enabled));
            if (step.id.startsWith("custom_")) {
                customIds.add(step.id);
                props.setProperty(step.id + ".name", step.name);
                props.setProperty(step.id + ".desc", step.description);
            }
        }
        props.setProperty("customSteps", customIds.stream().collect(Collectors.joining(",")));

        try (OutputStream out = Files.newOutputStream(configFile)) {
            props.store(out, "Media Staging Manager Configuration");
        } catch (IOException ignored) {
        }
    }
}

