package projectsimulator;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class ALUAndIO {
    private String compareFlag = "NONE"; // EQUAL, GREATER, or LESS
    private String lastAluDetail = "Idle";

    private IntSupplier inputProvider;
    private IntConsumer outputConsumer;

    private Queue<Integer> testInputs = new LinkedList<>();
    private List<Integer> outputHistory = new ArrayList<>();

    public ALUAndIO(IntSupplier inputProvider, IntConsumer outputConsumer) {
        this.inputProvider = inputProvider;
        this.outputConsumer = outputConsumer;
    }

    public void reset() {
        compareFlag = "NONE";
        lastAluDetail = "Idle";
        testInputs.clear();
        outputHistory.clear();
    }

    public void clearStepHighlights() {
        lastAluDetail = "Idle";
    }

    // --- Arithmetic Operations ---
    public int add(int a, int b) {
        int res = a + b;
        lastAluDetail = String.format("ADD: %d + %d = %d", a, b, res);
        return res;
    }

    public int sub(int a, int b) {
        int res = a - b;
        lastAluDetail = String.format("SUB: %d - %d = %d", a, b, res);
        return res;
    }

    // --- Logical Operations ---
    public int and(int a, int b) {
        int res = a & b;
        lastAluDetail = String.format("AND: %d & %d = %d", a, b, res);
        return res;
    }

    public int or(int a, int b) {
        int res = a | b;
        lastAluDetail = String.format("OR: %d | %d = %d", a, b, res);
        return res;
    }

    // --- Comparison Operation ---
    public String compare(int a, int b) {
        if (a == b) {
            compareFlag = "EQUAL";
        } else if (a > b) {
            compareFlag = "GREATER";
        } else {
            compareFlag = "LESS";
        }
        lastAluDetail = String.format("CMP: %d vs %d -> %s", a, b, compareFlag);
        return compareFlag;
    }

    public String getCompareFlag() {
        return compareFlag;
    }

    public String getLastAluDetail() {
        return lastAluDetail;
    }

    // --- Input & Output ---
    public void addTestInput(int value) {
        testInputs.add(value);
    }

    public int readInput() {
        if (!testInputs.isEmpty()) {
            return testInputs.poll();
        }
        if (inputProvider != null) {
            return inputProvider.getAsInt();
        }
        throw new IllegalStateException("No input source available.");
    }

    public void writeOutput(int value, boolean silent) {
        outputHistory.add(value);
        if (!silent && outputConsumer != null) {
            outputConsumer.accept(value);
        }
    }

    public List<Integer> getOutputHistory() {
        return outputHistory;
    }
}