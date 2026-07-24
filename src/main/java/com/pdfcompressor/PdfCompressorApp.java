package com.pdfcompressor;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public class PdfCompressorApp extends Application {

    private static final double WINDOW_WIDTH = 560;
    private static final double WINDOW_HEIGHT = 240;
    private static final double ALERT_WIDTH = 420;
    private static final double ALERT_HEIGHT = 220;

    private Stage stage;
    private TextField pathField;
    private Slider qualitySlider;
    private Label qualityLabel;
    private Label qualityValueLabel;
    private Button browseButton;
    private Button compressButton;
    private Button langButton;
    private Label statusLabel;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        I18n.setLang(I18n.Lang.EN);

        pathField = new TextField();
        HBox.setHgrow(pathField, Priority.ALWAYS);

        browseButton = new Button();
        browseButton.setOnAction(e -> browseForPdf());

        HBox pathRow = new HBox(8, pathField, browseButton);
        pathRow.setAlignment(Pos.CENTER_LEFT);

        qualitySlider = new Slider(10, 100, 60);
        qualitySlider.setMajorTickUnit(10);
        qualitySlider.setMinorTickCount(1);
        qualitySlider.setShowTickMarks(true);
        qualitySlider.setShowTickLabels(true);
        qualitySlider.setSnapToTicks(true);
        qualitySlider.setBlockIncrement(5);

        qualityLabel = new Label();
        qualityValueLabel = new Label("60%");
        qualityValueLabel.setMinWidth(40);
        qualitySlider.valueProperty().addListener((obs, oldVal, newVal) ->
                qualityValueLabel.setText(Math.round(newVal.doubleValue()) + "%"));

        HBox qualityRow = new HBox(10, qualityLabel, qualitySlider, qualityValueLabel);
        qualityRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(qualitySlider, Priority.ALWAYS);

        compressButton = new Button();
        compressButton.setMaxWidth(Double.MAX_VALUE);
        compressButton.setOnAction(e -> compressPdf());

        statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.setMinHeight(Region.USE_PREF_SIZE);

        langButton = new Button();
        langButton.setOnAction(e -> {
            I18n.toggle();
            applyTexts();
        });

        HBox langRow = new HBox(langButton);
        langRow.setAlignment(Pos.CENTER_RIGHT);

        VBox root = new VBox(14, pathRow, qualityRow, compressButton, statusLabel, langRow);
        root.setPadding(new Insets(16));
        root.setPrefSize(WINDOW_WIDTH, WINDOW_HEIGHT);

        applyTexts();

        stage.setScene(new Scene(root, WINDOW_WIDTH, WINDOW_HEIGHT));
        stage.setResizable(false);
        stage.setWidth(WINDOW_WIDTH);
        stage.setHeight(WINDOW_HEIGHT);
        stage.show();
    }

    private void applyTexts() {
        stage.setTitle(I18n.t("app.title"));
        pathField.setPromptText(I18n.t("path.prompt"));
        browseButton.setText(I18n.t("browse"));
        qualityLabel.setText(I18n.t("quality"));
        compressButton.setText(I18n.t("compress"));
        langButton.setText(I18n.t("lang.switch"));
        statusLabel.setText(I18n.t("status.ready"));
    }

    private void browseForPdf() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.t("chooser.title"));
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(I18n.t("chooser.filter"), "*.pdf"));

        String current = pathField.getText().trim();
        if (!current.isEmpty()) {
            Path parent = Path.of(current).getParent();
            if (parent != null && Files.isDirectory(parent)) {
                chooser.setInitialDirectory(parent.toFile());
            }
        }

        File selected = chooser.showOpenDialog(stage);
        if (selected != null) {
            pathField.setText(selected.getAbsolutePath());
            statusLabel.setText(I18n.t("status.ready.to.compress"));
        }
    }

    private void compressPdf() {
        String inputPath = pathField.getText().trim();
        if (inputPath.isEmpty()) {
            showError(I18n.t("error.empty.path"));
            return;
        }

        Path input = Path.of(inputPath);
        if (!Files.isRegularFile(input) || !inputPath.toLowerCase().endsWith(".pdf")) {
            showError(I18n.t("error.invalid.pdf"));
            return;
        }

        float quality = (float) (qualitySlider.getValue() / 100.0);
        Path output = PdfCompressor.compressedSibling(input);

        setBusy(true);
        statusLabel.setText(I18n.t("status.compressing"));

        Task<PdfCompressor.Result> task = new Task<>() {
            @Override
            protected PdfCompressor.Result call() throws Exception {
                return PdfCompressor.compress(input, output, quality);
            }
        };

        task.setOnSucceeded(e -> {
            setBusy(false);
            PdfCompressor.Result result = task.getValue();
            String message = I18n.t(
                    "status.saved",
                    result.outputPath(),
                    formatSize(result.originalBytes()),
                    formatSize(result.compressedBytes()),
                    result.ratioPercent());
            statusLabel.setText(message);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(I18n.t("success.title"));
            alert.setHeaderText(I18n.t("success.header"));
            alert.setContentText(message);
            alert.setResizable(false);
            alert.getDialogPane().setPrefSize(ALERT_WIDTH, ALERT_HEIGHT);
            alert.getDialogPane().setMinSize(ALERT_WIDTH, ALERT_HEIGHT);
            alert.getDialogPane().setMaxSize(ALERT_WIDTH, ALERT_HEIGHT);
            alert.showAndWait();
        });

        task.setOnFailed(e -> {
            setBusy(false);
            Throwable error = task.getException();
            String detail = error != null && error.getMessage() != null
                    ? error.getMessage()
                    : I18n.t("error.unknown");
            statusLabel.setText(I18n.t("status.error", detail));
            showError(detail);
        });

        Thread worker = new Thread(task, "pdf-compress");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean busy) {
        compressButton.setDisable(busy);
        pathField.setDisable(busy);
        qualitySlider.setDisable(busy);
        browseButton.setDisable(busy);
        langButton.setDisable(busy);
    }

    private void showError(String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(I18n.t("error.title"));
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.setResizable(false);
            alert.getDialogPane().setPrefSize(ALERT_WIDTH, ALERT_HEIGHT);
            alert.getDialogPane().setMinSize(ALERT_WIDTH, ALERT_HEIGHT);
            alert.getDialogPane().setMaxSize(ALERT_WIDTH, ALERT_HEIGHT);
            alert.showAndWait();
        });
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
