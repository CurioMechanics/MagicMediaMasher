package com.tsc.mediamagicmasher;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * JavaFX App
 */

import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;


public class App extends Application {

    private final ConfigManager cfg = new ConfigManager();
    private TextField inputDirField, outputDirField, picardBinField, ffmpegNormBinField, targetLufsField, skipRatesField;
    private TextArea consoleArea, scriptEditorArea;
    private ComboBox<PipelineStep> editorStepSelector;
    private VBox stepsBox;
    private Button stopBtn;
    private Task<Void> activePipelineTask;
    private CheckBox picardBatchCheck;
    private ProgressBar progressBar;
private Label statusLabel, elapsedLabel, etaLabel;
private Timeline timerTimeline;
private long runStartTimeMs;
private double currentProgressRatio = -1.0;
private Label picardBadge, ffmpegNormBadge, ffprobeBadge;




    @Override
    public void start(Stage stage) throws Exception {
        cfg.init();

        TabPane mainTabs = new TabPane();
        mainTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        
             mainTabs.getTabs().addAll(
             new Tab("Pipeline Runner", buildPipelineView(stage)),
             new Tab("Script Engine & Editor", buildEditorView()),
             new Tab("Picard Batch Commands", buildPicardBatchView()),
             new Tab("Global Settings", buildSettingsView(stage))
                     
                     
     );
             
                  refreshDependencyBadges();



        stage.setTitle("Media Magic Masher");
        stage.setScene(new Scene(mainTabs, 960, 640));
         stage.setOnCloseRequest(e -> {
            syncAndSaveConfig();
            if (timerTimeline != null) timerTimeline.stop();
            if (activePipelineTask != null && activePipelineTask.isRunning()) {
                activePipelineTask.cancel();
            }
            Platform.exit();
            System.exit(0);
        });

        stage.show();
        
    }

    private VBox buildPipelineView(Stage stage) {
        inputDirField = new TextField(cfg.props.getProperty("inputDir"));
        outputDirField = new TextField(cfg.props.getProperty("outputDir"));

             picardBatchCheck = new CheckBox("Run Picard in Unattended Batch Mode (executes Picard Batch Commands without GUI prompts)");
     picardBatchCheck.setSelected(Boolean.parseBoolean(cfg.props.getProperty("picardBatchMode", "false")));
     picardBatchCheck.selectedProperty().addListener((o, oldV, newV) -> syncAndSaveConfig());

        stepsBox = new VBox(8);
        stepsBox.setPadding(new Insets(10));
        stepsBox.setStyle("-fx-border-color: #cccccc; -fx-border-radius: 4; -fx-background-color: #f9f9f9;");
        refreshStepsUI();

        Button runAllBtn = new Button("Run Enabled Pipeline");
        runAllBtn.setStyle("-fx-font-weight: bold;");
        runAllBtn.setOnAction(e -> {
            syncAndSaveConfig();
            executePipeline(cfg.steps.stream().filter(s -> s.enabled).collect(Collectors.toList()));
        });

        stopBtn = new Button("Stop");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> {
            if (activePipelineTask != null && activePipelineTask.isRunning()) {
                activePipelineTask.cancel();
                consoleArea.appendText("\n[Execution stopped by user]\n");
            }
        });

        Button clearBtn = new Button("Clear Console");
        clearBtn.setOnAction(e -> consoleArea.clear());

        consoleArea = new TextArea();
        consoleArea.setEditable(false);
        consoleArea.setWrapText(true);
        consoleArea.setStyle("-fx-font-family: 'monospace'; -fx-font-size: 12px;");
        VBox.setVgrow(consoleArea, Priority.ALWAYS);
        
        

        HBox controls = new HBox(10, runAllBtn, stopBtn, new Separator(), clearBtn);
        controls.setAlignment(Pos.CENTER_LEFT);

            progressBar = new ProgressBar(0);
     progressBar.setPrefWidth(260);
     statusLabel = new Label("Idle");
     elapsedLabel = new Label("Elapsed: 00:00:00");
     etaLabel = new Label("ETA: --:--:--");

     Region spacer = new Region();
     HBox.setHgrow(spacer, Priority.ALWAYS);

     HBox statusBar = new HBox(12, progressBar, statusLabel, spacer, elapsedLabel, new Separator(), etaLabel);
     statusBar.setAlignment(Pos.CENTER_LEFT);
     statusBar.setPadding(new Insets(4, 2, 0, 2));
     
          picardBadge = new Label();
     ffmpegNormBadge = new Label();
     ffprobeBadge = new Label();

     HBox depBar = new HBox(10, new Label("System Tools:"), picardBadge, ffmpegNormBadge, ffprobeBadge);
     depBar.setAlignment(Pos.CENTER_LEFT);


          VBox layout = new VBox(12,
             depBar,
             createPathRow("Input Folder:", inputDirField, true, stage),
             createPathRow("Output Folder:", outputDirField, true, stage),
             picardBatchCheck,
             stepsBox, controls, consoleArea, statusBar);


        layout.setPadding(new Insets(15));
        return layout;
    }

    private void refreshStepsUI() {
        stepsBox.getChildren().clear();
        stepsBox.getChildren().add(new Label("Workflow Steps (Toggle steps to include in batch run):"));

        for (PipelineStep step : cfg.steps) {
            CheckBox check = new CheckBox(step.name);
            check.setSelected(step.enabled);
            check.setMinWidth(240);
            check.selectedProperty().addListener((o, oldV, newV) -> {
                step.enabled = newV;
                syncAndSaveConfig();
            });

            Label desc = new Label(step.description);
            desc.setStyle("-fx-text-fill: #555555;");
            HBox.setHgrow(desc, Priority.ALWAYS);

            Button runOne = new Button("Run Only This");
            runOne.setOnAction(e -> executePipeline(List.of(step)));

            HBox row = new HBox(10, check, desc, runOne);
            row.setAlignment(Pos.CENTER_LEFT);
            stepsBox.getChildren().add(row);
        }
    }

    private VBox buildEditorView() {
        editorStepSelector = new ComboBox<>();
        editorStepSelector.getItems().addAll(cfg.steps);
        editorStepSelector.getSelectionModel().selectFirst();

        scriptEditorArea = new TextArea();
        scriptEditorArea.setStyle("-fx-font-family: 'monospace'; -fx-font-size: 13px;");
        VBox.setVgrow(scriptEditorArea, Priority.ALWAYS);

        Button saveBtn = new Button("Save Script");
        saveBtn.setOnAction(e -> {
            PipelineStep sel = editorStepSelector.getValue();
            if (sel != null) {
                try {
                    Files.writeString(cfg.scriptsDir.resolve(sel.scriptFileName), scriptEditorArea.getText());
                    consoleArea.appendText("[Saved script: " + sel.scriptFileName + "]\n");
                } catch (IOException ex) {
                    new Alert(Alert.AlertType.ERROR, "Save failed: " + ex.getMessage()).showAndWait();
                }
            }
        });

        Button resetBtn = new Button("Reset to Default");
        resetBtn.setOnAction(e -> {
            PipelineStep sel = editorStepSelector.getValue();
            if (sel != null) scriptEditorArea.setText(sel.defaultTemplate);
        });

        Button deleteStepBtn = new Button("Delete Step");
        deleteStepBtn.setDisable(true);
        deleteStepBtn.setOnAction(e -> {
            PipelineStep sel = editorStepSelector.getValue();
            if (sel != null && sel.id.startsWith("custom_")) {
                try {
                    cfg.deleteCustomStep(sel);
                    editorStepSelector.getItems().setAll(cfg.steps);
                    editorStepSelector.getSelectionModel().selectFirst();
                    refreshStepsUI();
                } catch (IOException ex) {
                    new Alert(Alert.AlertType.ERROR, "Delete failed: " + ex.getMessage()).showAndWait();
                }
            }
        });

        Button addStepBtn = new Button("+ Add Custom Step");
        addStepBtn.setOnAction(e -> {
            TextInputDialog nameDialog = new TextInputDialog("4. Custom Script");
            nameDialog.setTitle("New Pipeline Step");
            nameDialog.setHeaderText("Create a Custom Pipeline Step");
            nameDialog.setContentText("Step Name:");
            nameDialog.showAndWait().ifPresent(name -> {
                if (!name.isBlank()) {
                    try {
                        PipelineStep created = cfg.addCustomStep(name.trim(), "Custom user script step");
                        editorStepSelector.getItems().setAll(cfg.steps);
                        editorStepSelector.getSelectionModel().select(created);
                        refreshStepsUI();
                    } catch (IOException ex) {
                        new Alert(Alert.AlertType.ERROR, "Create failed: " + ex.getMessage()).showAndWait();
                    }
                }
            });
        });

        loadSelectedScript();
        editorStepSelector.setOnAction(e -> {
            loadSelectedScript();
            PipelineStep sel = editorStepSelector.getValue();
            deleteStepBtn.setDisable(sel == null || !sel.id.startsWith("custom_"));
        });

        HBox topBar = new HBox(10, new Label("Step:"), editorStepSelector, saveBtn, resetBtn, new Separator(), addStepBtn, deleteStepBtn);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Label varsHelp = new Label("Variables: {{INPUT_DIR}}, {{OUTPUT_DIR}}, {{PICARD_BIN}}, {{FFMPEG_NORM_BIN}}, {{TARGET_LUFS}}, {{SKIP_RATES}}");
        varsHelp.setStyle("-fx-font-size: 11px; -fx-text-fill: #444444;");

        VBox layout = new VBox(10, topBar, varsHelp, scriptEditorArea);
        layout.setPadding(new Insets(15));
        return layout;
    }

    private void loadSelectedScript() {
        PipelineStep sel = editorStepSelector.getValue();
        if (sel != null) {
            try {
                scriptEditorArea.setText(Files.readString(cfg.scriptsDir.resolve(sel.scriptFileName)));
            } catch (IOException e) {
                scriptEditorArea.setText(sel.defaultTemplate);
            }
        }
    }

    private VBox buildSettingsView(Stage stage) {
        picardBinField = new TextField(cfg.props.getProperty("picardBin"));
        ffmpegNormBinField = new TextField(cfg.props.getProperty("ffmpegNormBin"));
        targetLufsField = new TextField(cfg.props.getProperty("targetLufs"));
        skipRatesField = new TextField(cfg.props.getProperty("skipRates"));

            Button saveSettingsBtn = new Button("Save All Settings");
     saveSettingsBtn.setOnAction(e -> {
         syncAndSaveConfig();
         refreshDependencyBadges();
         new Alert(Alert.AlertType.INFORMATION, "Settings saved to " + cfg.configFile).showAndWait();
     });


        VBox layout = new VBox(15,
                new Label("External Tool Binaries"),
                createPathRow("Picard Executable:", picardBinField, false, stage),
                createPathRow("ffmpeg-normalize:", ffmpegNormBinField, false, stage),
                new Separator(),
                new Label("Audio Processing Parameters"),
                new HBox(10, new Label("Target LUFS:"), targetLufsField),
                new HBox(10, new Label("Skip Sample Rates (comma-separated):"), skipRatesField),
                new Separator(),
                saveSettingsBtn);
        layout.setPadding(new Insets(15));
        return layout;
    }

    private void executePipeline(List<PipelineStep> stepsToRun) {
     if (stepsToRun.isEmpty()) {
         consoleArea.appendText("[No steps enabled to run.]\n");
         return;
     }

     Map<String, String> vars = Map.of(
             "INPUT_DIR", inputDirField.getText().trim(),
             "OUTPUT_DIR", outputDirField.getText().trim(),
             "PICARD_BIN", picardBinField.getText().trim(),
             "PICARD_BATCH_FILE", cfg.picardBatchFile.toAbsolutePath().toString(),
             "PICARD_BATCH_MODE", String.valueOf(picardBatchCheck.isSelected()),
             "FFMPEG_NORM_BIN", ffmpegNormBinField.getText().trim(),
             "TARGET_LUFS", targetLufsField.getText().trim(),
             "SKIP_RATES", skipRatesField.getText().trim()
     );

     activePipelineTask = new Task<>() {
         @Override
         protected Void call() throws Exception {
             for (PipelineStep step : stepsToRun) {
                 if (isCancelled()) break;
                 Platform.runLater(() -> {
                     consoleArea.appendText("\n>>> STARTING: " + step.name + "\n");
                     statusLabel.setText("Running: " + step.name);
                     currentProgressRatio = -1.0;
                     progressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
                     etaLabel.setText("ETA: calculating...");
                 });

                 String rawScript = Files.readString(cfg.scriptsDir.resolve(step.scriptFileName));
                 int exitCode = ScriptRunner.executeScript(rawScript, vars, consoleArea, this::isCancelled, (curr, total) -> {
                     if (total > 0) {
                         currentProgressRatio = (double) curr / total;
                         progressBar.setProgress(currentProgressRatio);
                         statusLabel.setText(step.name + " (" + curr + "/" + total + ")");
                     }
                 });

                 Platform.runLater(() -> consoleArea.appendText(">>> FINISHED: " + step.name + " (Exit: " + exitCode + ")\n"));
                 if (exitCode != 0) break;
             }
             return null;
         }
     };

     activePipelineTask.setOnRunning(e -> {
         stopBtn.setDisable(false);
         startRunTimer();
     });
     activePipelineTask.setOnSucceeded(e -> finishRunTimer("Completed", 1.0));
     activePipelineTask.setOnCancelled(e -> finishRunTimer("Cancelled", 0.0));
     activePipelineTask.setOnFailed(e -> {
         finishRunTimer("Failed", 0.0);
         consoleArea.appendText("[Error: " + activePipelineTask.getException().getMessage() + "]\n");
     });

     Thread t = new Thread(activePipelineTask);
     t.setDaemon(true);
     t.start();
 }

 private void startRunTimer() {
     runStartTimeMs = System.currentTimeMillis();
     currentProgressRatio = -1.0;
     elapsedLabel.setText("Elapsed: 00:00:00");
     etaLabel.setText("ETA: --:--:--");

     if (timerTimeline != null) timerTimeline.stop();
     timerTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
         long elapsedSec = (System.currentTimeMillis() - runStartTimeMs) / 1000;
         elapsedLabel.setText("Elapsed: " + formatDuration(elapsedSec));

         if (currentProgressRatio > 0.02 && currentProgressRatio < 1.0) {
             long totalEstSec = (long) (elapsedSec / currentProgressRatio);
             long remainingSec = Math.max(0, totalEstSec - elapsedSec);
             etaLabel.setText("ETA: " + formatDuration(remainingSec));
         }
     }));
     timerTimeline.setCycleCount(Timeline.INDEFINITE);
     timerTimeline.play();
 }

 private void finishRunTimer(String finalState, double finalBarValue) {
     stopBtn.setDisable(true);
     if (timerTimeline != null) timerTimeline.stop();
     statusLabel.setText(finalState);
     progressBar.setProgress(finalBarValue);
     etaLabel.setText("ETA: 00:00:00");
 }

 private String formatDuration(long totalSeconds) {
     long hrs = totalSeconds / 3600;
     long mins = (totalSeconds % 3600) / 60;
     long secs = totalSeconds % 60;
     return String.format("%02d:%02d:%02d", hrs, mins, secs);
 }


    private void syncAndSaveConfig() {
        if (inputDirField != null) cfg.props.setProperty("inputDir", inputDirField.getText().trim());
        if (outputDirField != null) cfg.props.setProperty("outputDir", outputDirField.getText().trim());
        if (picardBinField != null) cfg.props.setProperty("picardBin", picardBinField.getText().trim());
        if (ffmpegNormBinField != null) cfg.props.setProperty("ffmpegNormBin", ffmpegNormBinField.getText().trim());
        if (targetLufsField != null) cfg.props.setProperty("targetLufs", targetLufsField.getText().trim());
        if (skipRatesField != null) cfg.props.setProperty("skipRates", skipRatesField.getText().trim());
             if (picardBatchCheck != null) cfg.props.setProperty("picardBatchMode", String.valueOf(picardBatchCheck.isSelected()));

        cfg.save();
    }

    private HBox createPathRow(String labelText, TextField field, boolean isDirectory, Stage stage) {
        Label label = new Label(labelText);
        label.setMinWidth(135);
        HBox.setHgrow(field, Priority.ALWAYS);

        field.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        field.setOnDragDropped(e -> {
            if (e.getDragboard().hasFiles() && !e.getDragboard().getFiles().isEmpty()) {
                field.setText(e.getDragboard().getFiles().get(0).getAbsolutePath());
            }
            e.setDropCompleted(true);
            e.consume();
        });

        Button browseBtn = new Button("Browse...");
        browseBtn.setOnAction(e -> {
            File selected;
            if (isDirectory) {
                DirectoryChooser dc = new DirectoryChooser();
                File curr = new File(field.getText());
                if (curr.isDirectory()) dc.setInitialDirectory(curr);
                selected = dc.showDialog(stage);
            } else {
                selected = new FileChooser().showOpenDialog(stage);
            }
            if (selected != null) field.setText(selected.getAbsolutePath());
        });

        HBox row = new HBox(10, label, field, browseBtn);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    public static void main(String[] args) {
        launch(args);
    }
    
     private VBox buildPicardBatchView() {
     TextArea batchArea = new TextArea();
     batchArea.setStyle("-fx-font-family: 'monospace'; -fx-font-size: 13px;");
     VBox.setVgrow(batchArea, Priority.ALWAYS);

     try {
         batchArea.setText(Files.readString(cfg.picardBatchFile));
     } catch (IOException e) {
         batchArea.setText(ConfigManager.DEFAULT_PICARD_BATCH);
     }

     Button saveBatchBtn = new Button("Save Picard Commands");
     saveBatchBtn.setOnAction(e -> {
         try {
             Files.writeString(cfg.picardBatchFile, batchArea.getText());
             consoleArea.appendText("[Saved Picard batch commands to " + cfg.picardBatchFile + "]\n");
         } catch (IOException ex) {
             new Alert(Alert.AlertType.ERROR, "Save failed: " + ex.getMessage()).showAndWait();
         }
     });
     
     

     Button resetBatchBtn = new Button("Reset to Default");
     resetBatchBtn.setOnAction(e -> batchArea.setText(ConfigManager.DEFAULT_PICARD_BATCH));

     Label helpLabel = new Label("Common Picard Commands: CLUSTER, LOOKUP, SCAN, SAVE_MATCHED, SAVE_MODIFIED, REMOVE_ALL, QUIT");
     helpLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #444444;");

     Label usageTip = new Label("To run headless/batch in Step 1, use: \"{{PICARD_BIN}}\" -e EXEC \"{{PICARD_BATCH_FILE}}\" \"{{INPUT_DIR}}\"");
     usageTip.setStyle("-fx-font-size: 11px; -fx-text-fill: #225588;");

     HBox topBar = new HBox(10, saveBatchBtn, resetBatchBtn);
     topBar.setAlignment(Pos.CENTER_LEFT);

     VBox layout = new VBox(10, topBar, helpLabel, usageTip, batchArea);
     layout.setPadding(new Insets(15));
     return layout;
 }
     
      private void refreshDependencyBadges() {
     String picardCmd = (picardBinField != null) ? picardBinField.getText() : cfg.props.getProperty("picardBin", "picard");
     String normCmd = (ffmpegNormBinField != null) ? ffmpegNormBinField.getText() : cfg.props.getProperty("ffmpegNormBin", "ffmpeg-normalize");

     updateBadge(picardBadge, "Picard", DependencyChecker.resolveBinary(picardCmd));
     updateBadge(ffmpegNormBadge, "ffmpeg-normalize", DependencyChecker.resolveBinary(normCmd));
     updateBadge(ffprobeBadge, "ffprobe", DependencyChecker.resolveBinary("ffprobe"));
 }

 private void updateBadge(Label badge, String toolName, String resolvedPath) {
     if (resolvedPath != null) {
         badge.setText("✔ " + toolName);
         badge.setStyle("-fx-background-color: #d4edda; -fx-text-fill: #155724; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-weight: bold; -fx-font-size: 11px;");
         badge.setTooltip(new Tooltip("Found at: " + resolvedPath));
     } else {
         badge.setText("⚠ " + toolName + " (Missing)");
         badge.setStyle("-fx-background-color: #fff3cd; -fx-text-fill: #856404; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-weight: bold; -fx-font-size: 11px;");
         badge.setTooltip(new Tooltip(toolName + " not found in PATH. Check Global Settings."));
     }
 }

 

}
