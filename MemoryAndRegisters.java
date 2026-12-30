package projectsimulator;

import java.util.Arrays;

public class MemoryAndRegisters {
    public static final int NUM_REGISTERS = 4;  // R0, R1, R2, R3
    public static final int MEMORY_SIZE = 16;   // Addresses 0 to 15

    private int[] registers = new int[NUM_REGISTERS];
    private int[] memory = new int[MEMORY_SIZE];
    private int pc = 0; // Program Counter

    // Visual highlight trackers for JavaFX
    private int lastModifiedReg = -1;
    private int lastAccessedMem = -1;
    private String lastMemOp = ""; // "READ" or "WRITE"

    public void reset() {
        Arrays.fill(registers, 0);
        Arrays.fill(memory, 0);
        pc = 0;
        clearStepHighlights();
    }

    public void clearStepHighlights() {
        lastModifiedReg = -1;
        lastAccessedMem = -1;
        lastMemOp = "";
    }

    // Validate register name (R0 to R3)
    private int getRegisterIndex(String regName) {
        if (regName == null) {
            throw new IllegalArgumentException("Invalid register: null. Valid registers are R0 to R3.");
        }
        String clean = regName.trim().toUpperCase();
        if (clean.length() == 2 && clean.charAt(0) == 'R') {
            int index = clean.charAt(1) - '0';
            if (index >= 0 && index < NUM_REGISTERS) {
                return index;
            }
        }
        throw new IllegalArgumentException("Invalid register '" + regName + "'. Valid registers are R0 to R3.");
    }

    // Validate memory address (0 to 15)
    private void checkMemoryAddress(int address) {
        if (address < 0 || address >= MEMORY_SIZE) {
            throw new IllegalArgumentException(
                "Invalid memory address " + address + ". Valid addresses are 0 to " + (MEMORY_SIZE - 1) + "."
            );
        }
    }

    public int getRegister(String regName) {
        return registers[getRegisterIndex(regName)];
    }

    public int getRegisterByIndex(int index) {
        return registers[index];
    }

    public void setRegister(String regName, int value) {
        int index = getRegisterIndex(regName);
        registers[index] = value;
        lastModifiedReg = index;
    }

    public int readMemory(int address) {
        checkMemoryAddress(address);
        lastAccessedMem = address;
        lastMemOp = "READ";
        return memory[address];
    }

    public void writeMemory(int address, int value) {
        checkMemoryAddress(address);
        memory[address] = value;
        lastAccessedMem = address;
        lastMemOp = "WRITE";
    }

    // Used by the GUI to display memory without triggering a highlight
    public int peekMemory(int address) {
        return memory[address];
    }

    public int getPC() {
        return pc;
    }

    public void incrementPC() {
        pc++;
    }

    public int getLastModifiedReg() {
        return lastModifiedReg;
    }

    public int getLastAccessedMem() {
        return lastAccessedMem;
    }

    public String getLastMemOp() {
        return lastMemOp;
    }

    public String getRegistersSummary() {
        return String.format("R0=%d, R1=%d, R2=%d, R3=%d",
                registers[0], registers[1], registers[2], registers[3]);
    }
}