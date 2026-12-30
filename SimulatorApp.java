package projectsimulator;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.Optional;

public class SimulatorApp extends Application {

    private static final String DEMO_PROGRAM = String.join("\n",
        "INPUT R0           ; Read a number from user into R0",
        "LOAD R1, 10        ; Load constant 10 into R1",
        "ADD R2, R0, R1     ; R2 = R0 + 10 (Addition)",
        "STORE 5, R2        ; Store R2 into Memory[5]",
        "LOADM R3, 5        ; Load Memory[5] back into R3",
        "SUB R3, R3, R1     ; R3 = R3 - 10 (Subtraction)",
        "AND R1, R2, R1     ; R1 = R2 AND 10 (Logical AND)",
        "CMP R0, R3         ; Compare R0 and R3 (Expected: EQUAL)",
        "OUTPUT R2          ; Display addition result",
        "OUTPUT R1          ; Display logical AND result",
        "HALT               ; Stop execution"
    );

    // Core Simulator Objects
    private MemoryAndRegisters hardware;
    private ALUAndIO aluIo;
    private CPU cpu;

    // UI Controls
    private TextArea codeEditor;
    private ListView<String> instructionList;
    private Label pcLabel, irLabel, cmpLabel, statusLabel, aluLabel, activityLabel;
    private Label[] regValueLabels = new Label[MemoryAndRegisters.NUM_REGISTERS];
    private VBox[] regCards = new VBox[MemoryAndRegisters.NUM_REGISTERS];
    private Label[] memValueLabels = new Label[MemoryAndRegisters.MEMORY_SIZE];
    private VBox[] memCells = new VBox[MemoryAndRegisters.MEMORY_SIZE];
    private TextArea consoleOutput;
    private TextArea traceLog;
    private Button autoPlayBtn;

    // Auto-Play Timer
    private Timeline autoPlayTimeline;
    private boolean isAutoPlaying = false;

    @Override
    public void start(Stage stage) {
        hardware = new MemoryAndRegisters();
        aluIo = new ALUAndIO(this::promptUserForInput, this::appendConsoleOutput);
        cpu = new CPU(hardware, aluIo);

        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: #F4F6F9; -fx-font-family: 'Segoe UI', Arial, sans-serif;");

        root.setTop(buildTopBar());
        root.setLeft(buildLeftProgramPanel());
        root.setCenter(buildCenterHardwarePanel());
        root.setRight(buildRightConsolePanel());

        // Setup Auto-Play Timer (0.9 seconds per step)
        autoPlayTimeline = new Timeline(new KeyFrame(Duration.millis(900), e -> {
            // Pause briefly and run on FX thread so INPUT dialogs never conflict with animation
            autoPlayTimeline.pause();
            Platform.runLater(() -> {
                boolean ok = executeSingleStep();
                if (ok && isAutoPlaying && !cpu.isHalted()) {
                    autoPlayTimeline.play();
                } else {
                    stopAutoPlay();
                }
            });
        }));
        autoPlayTimeline.setCycleCount(Timeline.INDEFINITE);

        // Load demo program on startup
        loadProgramFromEditor();

        Scene scene = new Scene(root, 1220, 740);
        stage.setTitle("CSIS2083 Simple Computer System Simulator (JavaFX)");
        stage.setScene(scene);
        stage.show();
    }

    // ==================== TOP TOOLBAR ====================
    private HBox buildTopBar() {
        Label title = new Label("Computer System Simulator");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: white;");

        Button loadBtn = createStyledButton("Load / Reset", "#3B82F6");
        loadBtn.setOnAction(e -> {
            stopAutoPlay();
            loadProgramFromEditor();
        });

        Button stepBtn = createStyledButton("Step (1 Cycle)", "#10B981");
        stepBtn.setOnAction(e -> {
            stopAutoPlay();
            executeSingleStep();
        });

        autoPlayBtn = createStyledButton("Auto-Play", "#8B5CF6");
        autoPlayBtn.setOnAction(e -> toggleAutoPlay());

        Button runAllBtn = createStyledButton("Run All", "#F59E0B");
        runAllBtn.setOnAction(e -> {
            stopAutoPlay();
            executeRunAll();
        });

        Button testBtn = createStyledButton("Run Test Suite", "#EC4899");
        testBtn.setOnAction(e -> openTestSuiteWindow());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(10, title, spacer, loadBtn, stepBtn, autoPlayBtn, runAllBtn, testBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(12, 18, 12, 18));
        bar.setStyle("-fx-background-color: #1E293B;");
        return bar;
    }

    // ==================== LEFT PANEL: CODE & PC VIEW ====================
    private VBox buildLeftProgramPanel() {
        Label editorTitle = new Label("1. Assembly Program Editor");
        editorTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #1E293B;");

        codeEditor = new TextArea(DEMO_PROGRAM);
        codeEditor.setStyle("-fx-font-family: 'Consolas', 'Courier New', monospace; -fx-font-size: 12px;");
        codeEditor.setPrefHeight(260);

        Label execTitle = new Label("2. Loaded Instructions (Blue = Next PC, Green = Executed)");
        execTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #1E293B;");

        instructionList = new ListView<>();
        instructionList.setStyle("-fx-font-family: 'Consolas', 'Courier New', monospace; -fx-font-size: 12px;");
        VBox.setVgrow(instructionList, Priority.ALWAYS);

        // Highlight PC and Last Executed instruction rows
        instructionList.setCellFactory(lv -> new ListCell<String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    int idx = getIndex();
                    String prefix = (idx == hardware.getPC() && !cpu.isHalted()) ? "▶ " : "  ";
                    setText(String.format("%s[%02d] %s", prefix, idx, item));

                    if (idx == hardware.getPC() && !cpu.isHalted()) {
                        setStyle("-fx-background-color: #DBEAFE; -fx-text-fill: #1D4ED8; -fx-font-weight: bold;");
                    } else if (idx == cpu.getLastExecutedPC()) {
                        setStyle("-fx-background-color: #DCFCE7; -fx-text-fill: #15803D; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-background-color: white; -fx-text-fill: #334155;");
                    }
                }
            }
        });

        VBox leftBox = new VBox(8, editorTitle, codeEditor, execTitle, instructionList);
        leftBox.setPadding(new Insets(14));
        leftBox.setPrefWidth(360);
        return leftBox;
    }

    // ==================== CENTER PANEL: CPU, REGISTERS & MEMORY ====================
    private VBox buildCenterHardwarePanel() {
        // --- Control Unit & ALU Box ---
        Label cuTitle = new Label("CPU Control Unit & ALU");
        cuTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #0F172A;");

        pcLabel = createInfoPill("PC: 0", "#DBEAFE", "#1E40AF");
        irLabel = createInfoPill("IR: NONE", "#F1F5F9", "#334155");
        cmpLabel = createInfoPill("CMP Flag: NONE", "#FEF3C7", "#92400E");
        statusLabel = createInfoPill("Status: READY", "#DCFCE7", "#166534");

        FlowPane cuPills = new FlowPane(8, 8, pcLabel, statusLabel, cmpLabel, irLabel);

        aluLabel = new Label("ALU: Idle");
        aluLabel.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 13px; "
                + "-fx-text-fill: #4338CA; -fx-font-weight: bold;");

        activityLabel = new Label("System Bus: Ready");
        activityLabel.setWrapText(true);
        activityLabel.setStyle("-fx-background-color: #EFF6FF; -fx-border-color: #93C5FD; "
                + "-fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 8; "
                + "-fx-font-size: 12px; -fx-text-fill: #1E3A8A;");
        activityLabel.setMaxWidth(Double.MAX_VALUE);

        VBox cuBox = new VBox(10, cuTitle, cuPills, aluLabel, activityLabel);
        cuBox.setPadding(new Insets(12));
        cuBox.setStyle(cardStyle());

        // --- Registers Box (R0 to R3) ---
        Label regTitle = new Label("CPU Registers (R0 - R3)");
        regTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #0F172A;");

        HBox regRow = new HBox(10);
        for (int i = 0; i < MemoryAndRegisters.NUM_REGISTERS; i++) {
            Label nameLbl = new Label("R" + i);
            nameLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #64748B;");

            Label valLbl = new Label("0");
            valLbl.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");
            regValueLabels[i] = valLbl;

            VBox card = new VBox(4, nameLbl, valLbl);
            card.setAlignment(Pos.CENTER);
            card.setPadding(new Insets(10));
            card.setStyle(defaultCellStyle());
            HBox.setHgrow(card, Priority.ALWAYS);
            regCards[i] = card;
            regRow.getChildren().add(card);
        }

        VBox regBox = new VBox(10, regTitle, regRow);
        regBox.setPadding(new Insets(12));
        regBox.setStyle(cardStyle());

        // --- Main Memory Grid (16 Locations: 0 to 15) ---
        Label memTitle = new Label("Main Memory (16 Locations: Blue = Read, Amber = Write)");
        memTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #0F172A;");

        GridPane memGrid = new GridPane();
        memGrid.setHgap(8);
        memGrid.setVgap(8);

        for (int i = 0; i < MemoryAndRegisters.MEMORY_SIZE; i++) {
            Label addrLbl = new Label("Addr [" + i + "]");
            addrLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B; -fx-font-weight: bold;");

            Label valLbl = new Label("0");
            valLbl.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");
            memValueLabels[i] = valLbl;

            VBox cell = new VBox(3, addrLbl, valLbl);
            cell.setAlignment(Pos.CENTER);
            cell.setPadding(new Insets(8));
            cell.setStyle(defaultCellStyle());
            GridPane.setHgrow(cell, Priority.ALWAYS);
            memCells[i] = cell;

            memGrid.add(cell, i % 4, i / 4);
        }

        VBox memBox = new VBox(10, memTitle, memGrid);
        memBox.setPadding(new Insets(12));
        memBox.setStyle(cardStyle());
        VBox.setVgrow(memBox, Priority.ALWAYS);

        VBox centerBox = new VBox(12, cuBox, regBox, memBox);
        centerBox.setPadding(new Insets(14, 6, 14, 6));
        return centerBox;
    }

    // ==================== RIGHT PANEL: I/O CONSOLE & TRACE ====================
    private VBox buildRightConsolePanel() {
        Label ioTitle = new Label("I/O Console (INPUT / OUTPUT)");
        ioTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #1E293B;");

        consoleOutput = new TextArea();
        consoleOutput.setEditable(false);
        consoleOutput.setPrefHeight(200);
        consoleOutput.setStyle("-fx-control-inner-background: #0F172A; -fx-text-fill: #38BDF8; "
                + "-fx-font-family: 'Consolas', monospace; -fx-font-size: 13px;");

        Label traceTitle = new Label("Execution Trace Log");
        traceTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #1E293B;");

        traceLog = new TextArea();
        traceLog.setEditable(false);
        traceLog.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");
        VBox.setVgrow(traceLog, Priority.ALWAYS);

        VBox rightBox = new VBox(8, ioTitle, consoleOutput, traceTitle, traceLog);
        rightBox.setPadding(new Insets(14));
        rightBox.setPrefWidth(340);
        return rightBox;
    }

    // ==================== EXECUTION ACTIONS ====================
    private void loadProgramFromEditor() {
        cpu.loadProgram(codeEditor.getText());
        instructionList.setItems(FXCollections.observableArrayList(cpu.getProgramLines()));
        consoleOutput.clear();
        traceLog.clear();
        statusLabel.setText("Status: READY");
        statusLabel.setStyle(pillStyle("#DCFCE7", "#166534"));
        refreshUI();
    }

    private boolean executeSingleStep() {
        if (cpu.isHalted()) {
            return false;
        }
        try {
            String trace = cpu.step(false);
            traceLog.appendText(trace + "\n");
            if (cpu.isHalted()) {
                statusLabel.setText("Status: HALTED");
                statusLabel.setStyle(pillStyle("#E2E8F0", "#334155"));
            } else {
                statusLabel.setText("Status: RUNNING");
                statusLabel.setStyle(pillStyle("#DBEAFE", "#1E40AF"));
            }
            refreshUI();
            return true;
        } catch (IllegalArgumentException ex) {
            statusLabel.setText("Status: ERROR");
            statusLabel.setStyle(pillStyle("#FEE2E2", "#991B1B"));
            activityLabel.setText("SIMULATOR ERROR: " + ex.getMessage());
            consoleOutput.appendText("ERROR > " + ex.getMessage() + "\n");
            showErrorAlert("Simulator Error", ex.getMessage());
            refreshUI();
            return false;
        }
    }

    private void executeRunAll() {
        int limit = 500;
        int steps = 0;
        while (!cpu.isHalted() && steps < limit) {
            if (!executeSingleStep()) {
                break;
            }
            steps++;
        }
    }

    private void toggleAutoPlay() {
        if (isAutoPlaying) {
            stopAutoPlay();
        } else {
            if (cpu.isHalted()) {
                loadProgramFromEditor();
            }
            isAutoPlaying = true;
            autoPlayBtn.setText("Pause");
            autoPlayTimeline.play();
        }
    }

    private void stopAutoPlay() {
        isAutoPlaying = false;
        autoPlayTimeline.stop();
        autoPlayBtn.setText("Auto-Play");
    }

    // ==================== I/O CALLBACKS ====================
    private int promptUserForInput() {
        while (true) {
            TextInputDialog dialog = new TextInputDialog("20");
            dialog.setTitle("CPU INPUT Instruction");
            dialog.setHeaderText("The simulator is executing an INPUT instruction.");
            dialog.setContentText("Enter a whole integer:");
            Optional<String> result = dialog.showAndWait();

            if (!result.isPresent()) {
                throw new IllegalArgumentException("Input cancelled by user.");
            }
            try {
                int val = Integer.parseInt(result.get().trim());
                consoleOutput.appendText("INPUT  < " + val + "\n");
                return val;
            } catch (NumberFormatException e) {
                showErrorAlert("Invalid Input", "Please enter a valid whole integer.");
            }
        }
    }

    private void appendConsoleOutput(int value) {
        consoleOutput.appendText("OUTPUT > " + value + "\n");
    }

    // ==================== VISUAL REFRESH ====================
    private void refreshUI() {
        pcLabel.setText("PC: " + hardware.getPC());
        irLabel.setText("IR: " + cpu.getCurrentIR());
        cmpLabel.setText("CMP Flag: " + aluIo.getCompareFlag());
        aluLabel.setText("ALU: " + aluIo.getLastAluDetail());
        activityLabel.setText("System Bus: " + cpu.getLastActivity());

        // Update Register Cards with green highlight for changed register
        for (int i = 0; i < MemoryAndRegisters.NUM_REGISTERS; i++) {
            regValueLabels[i].setText(String.valueOf(hardware.getRegisterByIndex(i)));
            if (i == hardware.getLastModifiedReg()) {
                regCards[i].setStyle("-fx-background-color: #DCFCE7; -fx-border-color: #16A34A; "
                        + "-fx-border-width: 2; -fx-border-radius: 6; -fx-background-radius: 6;");
            } else {
                regCards[i].setStyle(defaultCellStyle());
            }
        }

        // Update Memory Cells (Blue = READ, Amber = WRITE)
        for (int i = 0; i < MemoryAndRegisters.MEMORY_SIZE; i++) {
            memValueLabels[i].setText(String.valueOf(hardware.peekMemory(i)));
            if (i == hardware.getLastAccessedMem()) {
                if ("WRITE".equals(hardware.getLastMemOp())) {
                    memCells[i].setStyle("-fx-background-color: #FEF3C7; -fx-border-color: #D97706; "
                            + "-fx-border-width: 2; -fx-border-radius: 6; -fx-background-radius: 6;");
                } else {
                    memCells[i].setStyle("-fx-background-color: #DBEAFE; -fx-border-color: #2563EB; "
                            + "-fx-border-width: 2; -fx-border-radius: 6; -fx-background-radius: 6;");
                }
            } else {
                memCells[i].setStyle(defaultCellStyle());
            }
        }

        instructionList.refresh();
        if (hardware.getPC() >= 0 && hardware.getPC() < instructionList.getItems().size()) {
            instructionList.scrollTo(hardware.getPC());
        }
    }

    // ==================== AUTOMATED TEST SUITE WINDOW ====================
    private static class TestRow {
        final String id, input, expected, actual, status;

        TestRow(String id, String input, String expected, String actual) {
            this.id = id;
            this.input = input;
            this.expected = expected;
            this.actual = actual;
            this.status = expected.equals(actual) ? "PASS" : "FAIL";
        }
    }

    private void openTestSuiteWindow() {
        // Use isolated simulator objects so the main screen state is untouched
        MemoryAndRegisters hw = new MemoryAndRegisters();
        ALUAndIO io = new ALUAndIO(null, null);
        CPU testCpu = new CPU(hw, io);

        ObservableList<TestRow> rows = FXCollections.observableArrayList();

        // TC01: Data Transfer
        rows.add(runCase("TC01", "LOAD, STORE 3, LOADM", "Mem[3]=42, R2=42", () -> {
            testCpu.loadProgram(new String[] { "LOAD R1, 42", "STORE 3, R1", "LOADM R2, 3", "HALT" });
            testCpu.runAll(true);
            return "Mem[3]=" + hw.readMemory(3) + ", R2=" + hw.getRegister("R2");
        }));

        // TC02: Addition
        rows.add(runCase("TC02", "ADD R3, R1(10), R2(20)", "R3=30", () -> {
            testCpu.loadProgram(new String[] { "LOAD R1, 10", "LOAD R2, 20", "ADD R3, R1, R2", "HALT" });
            testCpu.runAll(true);
            return "R3=" + hw.getRegister("R3");
        }));

        // TC03: Subtraction
        rows.add(runCase("TC03", "SUB R3, R1(20), R2(8)", "R3=12", () -> {
            testCpu.loadProgram(new String[] { "LOAD R1, 20", "LOAD R2, 8", "SUB R3, R1, R2", "HALT" });
            testCpu.runAll(true);
            return "R3=" + hw.getRegister("R3");
        }));

        // TC04: Logic AND & OR
        rows.add(runCase("TC04", "AND/OR on 12 and 10", "R2=8, R3=14", () -> {
            testCpu.loadProgram(new String[] { "LOAD R0, 12", "LOAD R1, 10", "AND R2, R0, R1", "OR R3, R0, R1", "HALT" });
            testCpu.runAll(true);
            return "R2=" + hw.getRegister("R2") + ", R3=" + hw.getRegister("R3");
        }));

        // TC05: Comparison
        rows.add(runCase("TC05", "CMP R0(15), R1(15)", "CMP=EQUAL", () -> {
            testCpu.loadProgram(new String[] { "LOAD R0, 15", "LOAD R1, 15", "CMP R0, R1", "HALT" });
            testCpu.runAll(true);
            return "CMP=" + io.getCompareFlag();
        }));

        // TC06: Full Demo Program
        rows.add(runCase("TC06", "Full Demo (INPUT=20)", "M5=30, Out=[30, 10]", () -> {
            testCpu.loadProgram(DEMO_PROGRAM);
            io.addTestInput(20);
            testCpu.runAll(true);
            return "M5=" + hw.readMemory(5) + ", Out=" + io.getOutputHistory();
        }));

        // TC07: Invalid Register
        rows.add(runCase("TC07", "Invalid Reg (LOAD R5, 10)", "Invalid register error", () -> {
            try {
                testCpu.loadProgram(new String[] { "LOAD R5, 10", "HALT" });
                testCpu.runAll(true);
                return "No error thrown";
            } catch (IllegalArgumentException e) {
                return e.getMessage().contains("Invalid register") ? "Invalid register error" : e.getMessage();
            }
        }));

        // TC08: Invalid Memory Address
        rows.add(runCase("TC08", "Invalid Mem (STORE 20, R1)", "Invalid memory error", () -> {
            try {
                testCpu.loadProgram(new String[] { "LOAD R1, 9", "STORE 20, R1", "HALT" });
                testCpu.runAll(true);
                return "No error thrown";
            } catch (IllegalArgumentException e) {
                return e.getMessage().contains("Invalid memory address") ? "Invalid memory error" : e.getMessage();
            }
        }));

        TableView<TestRow> table = new TableView<>(rows);

        TableColumn<TestRow, String> idCol = new TableColumn<>("ID");
        idCol.setPrefWidth(65);
        idCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().id));

        TableColumn<TestRow, String> inputCol = new TableColumn<>("Test Input / Instruction");
        inputCol.setPrefWidth(220);
        inputCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().input));

        TableColumn<TestRow, String> expCol = new TableColumn<>("Expected Result");
        expCol.setPrefWidth(180);
        expCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().expected));

        TableColumn<TestRow, String> actCol = new TableColumn<>("Actual Result");
        actCol.setPrefWidth(180);
        actCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().actual));

        TableColumn<TestRow, String> statusCol = new TableColumn<>("Status");
        statusCol.setPrefWidth(85);
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));
        statusCol.setCellFactory(col -> new TableCell<TestRow, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    setStyle("PASS".equals(item)
                            ? "-fx-text-fill: #15803D; -fx-font-weight: bold; -fx-alignment: CENTER;"
                            : "-fx-text-fill: #B91C1C; -fx-font-weight: bold; -fx-alignment: CENTER;");
                }
            }
        });

        table.getColumns().addAll(idCol, inputCol, expCol, actCol, statusCol);

        long passed = rows.stream().filter(r -> "PASS".equals(r.status)).count();
        Label summary = new Label("Automated Verification Summary: " + passed + " / " + rows.size() + " Tests PASSED");
        summary.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #15803D;");

        VBox layout = new VBox(12, summary, table);
        layout.setPadding(new Insets(16));
        VBox.setVgrow(table, Priority.ALWAYS);

        Stage testStage = new Stage();
        testStage.setTitle("Simulator Automated Test Results");
        testStage.setScene(new Scene(layout, 770, 360));
        testStage.show();
    }

    @FunctionalInterface
    private interface TestRunner {
        String run();
    }

    private TestRow runCase(String id, String input, String expected, TestRunner runner) {
        try {
            return new TestRow(id, input, expected, runner.run());
        } catch (Exception e) {
            return new TestRow(id, input, expected, e.getMessage());
        }
    }

    // ==================== STYLING HELPERS ====================
    private Button createStyledButton(String text, String colorHex) {
        Button btn = new Button(text);
        btn.setStyle("-fx-background-color: " + colorHex + "; -fx-text-fill: white; "
                + "-fx-font-weight: bold; -fx-background-radius: 6; -fx-padding: 7 14 7 14; -fx-cursor: hand;");
        return btn;
    }

    private Label createInfoPill(String text, String bgHex, String textHex) {
        Label lbl = new Label(text);
        lbl.setStyle(pillStyle(bgHex, textHex));
        return lbl;
    }

    private String pillStyle(String bgHex, String textHex) {
        return "-fx-background-color: " + bgHex + "; -fx-text-fill: " + textHex + "; "
                + "-fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 5 10 5 10; -fx-background-radius: 14;";
    }

    private String cardStyle() {
        return "-fx-background-color: white; -fx-border-color: #CBD5E1; "
                + "-fx-border-radius: 8; -fx-background-radius: 8;";
    }

    private String defaultCellStyle() {
        return "-fx-background-color: #F8FAFC; -fx-border-color: #CBD5E1; "
                + "-fx-border-radius: 6; -fx-background-radius: 6;";
    }

    private void showErrorAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static void main(String[] args) {
        launch(args);
    }
}