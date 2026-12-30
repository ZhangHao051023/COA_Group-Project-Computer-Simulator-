package projectsimulator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CPU {
    private MemoryAndRegisters hardware;
    private ALUAndIO aluIo;

    private List<String> program = new ArrayList<>();
    private boolean halted = false;

    // Visual state trackers
    private int lastExecutedPC = -1;
    private String currentIR = "NONE";
    private String lastActivity = "Ready. Load a program and click Step or Run.";

    public CPU(MemoryAndRegisters hardware, ALUAndIO aluIo) {
        this.hardware = hardware;
        this.aluIo = aluIo;
    }

    public void loadProgram(String sourceText) {
        loadProgram(sourceText.split("\\r?\\n"));
    }

    public void loadProgram(String[] lines) {
        hardware.reset();
        aluIo.reset();
        program.clear();
        halted = false;
        lastExecutedPC = -1;
        currentIR = "NONE";
        lastActivity = "Program loaded. Ready to fetch PC = 0.";

        for (String line : lines) {
            int commentIndex = line.indexOf(';');
            if (commentIndex != -1) {
                line = line.substring(0, commentIndex);
            }
            line = line.trim();
            if (!line.isEmpty()) {
                program.add(line);
            }
        }
    }

    public boolean isHalted() {
        return halted;
    }

    public List<String> getProgramLines() {
        return Collections.unmodifiableList(program);
    }

    public int getLastExecutedPC() {
        return lastExecutedPC;
    }

    public String getCurrentIR() {
        return currentIR;
    }

    public String getLastActivity() {
        return lastActivity;
    }

    // Executes one Fetch -> Decode -> Execute cycle and returns a trace line
    public String step(boolean silentIO) {
        if (halted) {
            return "CPU is already HALTED.";
        }

        hardware.clearStepHighlights();
        aluIo.clearStepHighlights();

        int currentPC = hardware.getPC();
        if (currentPC >= program.size()) {
            halted = true;
            lastActivity = "End of program reached (Halted).";
            return "Program ended (no HALT instruction found).";
        }

        // 1. FETCH
        String instruction = program.get(currentPC);
        currentIR = instruction;
        lastExecutedPC = currentPC;
        hardware.incrementPC();

        // 2. DECODE
        String[] parts = instruction.split("[\\s,]+");
        String opcode = parts[0].toUpperCase();

        // 3. EXECUTE
        switch (opcode) {
            case "LOAD": { // LOAD Rd, number
                checkOperandCount(parts, 3, instruction);
                int val = parseNumber(parts[2]);
                hardware.setRegister(parts[1], val);
                lastActivity = "Data Transfer: Loaded constant " + val + " into " + parts[1].toUpperCase();
                break;
            }
            case "LOADM": { // LOADM Rd, memoryAddress
                checkOperandCount(parts, 3, instruction);
                int addr = parseNumber(parts[2]);
                int val = hardware.readMemory(addr);
                hardware.setRegister(parts[1], val);
                lastActivity = "Bus Read: Memory[" + addr + "] (" + val + ") -> " + parts[1].toUpperCase();
                break;
            }
            case "STORE": { // STORE memoryAddress, Rs
                checkOperandCount(parts, 3, instruction);
                int addr = parseNumber(parts[1]);
                int val = hardware.getRegister(parts[2]);
                hardware.writeMemory(addr, val);
                lastActivity = "Bus Write: " + parts[2].toUpperCase() + " (" + val + ") -> Memory[" + addr + "]";
                break;
            }
            case "ADD": { // ADD Rd, Rs1, Rs2
                checkOperandCount(parts, 4, instruction);
                int res = aluIo.add(hardware.getRegister(parts[2]), hardware.getRegister(parts[3]));
                hardware.setRegister(parts[1], res);
                lastActivity = "ALU -> " + parts[1].toUpperCase() + " (" + aluIo.getLastAluDetail() + ")";
                break;
            }
            case "SUB": { // SUB Rd, Rs1, Rs2
                checkOperandCount(parts, 4, instruction);
                int res = aluIo.sub(hardware.getRegister(parts[2]), hardware.getRegister(parts[3]));
                hardware.setRegister(parts[1], res);
                lastActivity = "ALU -> " + parts[1].toUpperCase() + " (" + aluIo.getLastAluDetail() + ")";
                break;
            }
            case "AND": { // AND Rd, Rs1, Rs2
                checkOperandCount(parts, 4, instruction);
                int res = aluIo.and(hardware.getRegister(parts[2]), hardware.getRegister(parts[3]));
                hardware.setRegister(parts[1], res);
                lastActivity = "ALU -> " + parts[1].toUpperCase() + " (" + aluIo.getLastAluDetail() + ")";
                break;
            }
            case "OR": { // OR Rd, Rs1, Rs2
                checkOperandCount(parts, 4, instruction);
                int res = aluIo.or(hardware.getRegister(parts[2]), hardware.getRegister(parts[3]));
                hardware.setRegister(parts[1], res);
                lastActivity = "ALU -> " + parts[1].toUpperCase() + " (" + aluIo.getLastAluDetail() + ")";
                break;
            }
            case "CMP": { // CMP Rs1, Rs2
                checkOperandCount(parts, 3, instruction);
                aluIo.compare(hardware.getRegister(parts[1]), hardware.getRegister(parts[2]));
                lastActivity = "ALU Comparison: " + aluIo.getLastAluDetail();
                break;
            }
            case "INPUT": { // INPUT Rd
                checkOperandCount(parts, 2, instruction);
                int userInput = aluIo.readInput();
                hardware.setRegister(parts[1], userInput);
                lastActivity = "I/O Read: Input value " + userInput + " -> " + parts[1].toUpperCase();
                break;
            }
            case "OUTPUT": { // OUTPUT Rs
                checkOperandCount(parts, 2, instruction);
                int outVal = hardware.getRegister(parts[1]);
                aluIo.writeOutput(outVal, silentIO);
                lastActivity = "I/O Write: " + parts[1].toUpperCase() + " (" + outVal + ") -> Console Output";
                break;
            }
            case "HALT": {
                halted = true;
                lastActivity = "Control: HALT reached. Execution stopped.";
                break;
            }
            default:
                throw new IllegalArgumentException("Unknown instruction '" + opcode + "' in: " + instruction);
        }

        return String.format("PC=%-2d | %-18s | Next PC=%-2d | %s | CMP=%s",
                currentPC, instruction, hardware.getPC(),
                hardware.getRegistersSummary(), aluIo.getCompareFlag());
    }

    public void runAll(boolean silentIO) {
        int safetyLimit = 500;
        int steps = 0;
        while (!halted && steps < safetyLimit) {
            step(silentIO);
            steps++;
        }
    }

    private void checkOperandCount(String[] parts, int expectedParts, String instruction) {
        if (parts.length != expectedParts) {
            throw new IllegalArgumentException("Invalid syntax in instruction: " + instruction);
        }
    }

    private int parseNumber(String token) {
        try {
            return Integer.parseInt(token.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Expected a whole number, but got '" + token + "'.");
        }
    }
}