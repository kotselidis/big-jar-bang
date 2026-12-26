package demo.bigjarbang;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.Instruction;
import java.lang.classfile.Label;
import java.lang.classfile.instruction.BranchInstruction;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.IncrementInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LabelTarget;
import java.lang.classfile.instruction.LineNumber;
import java.lang.classfile.instruction.LoadInstruction;
import java.lang.classfile.instruction.LocalVariable;
import java.lang.classfile.instruction.StoreInstruction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** The way into the method: what somebody wrote, the bytecode in the class file that runs, and the program that TornadoVM wrote for the GPU. */
final class Dive {

    /** One step of the bytecode. @param line of the method that it came from, 1 for the first one @param at its place in the bytecode @param what it does, in our words */
    public record Step(int line, int at, String code, String what) {
    }

    /** What the page writes. @param depth 1 for the Java, 2 for the bytecode, 3 for the GPU, and what is between them @param gpu the program, or "" @param why there is none, or "" */
    public record Shapes(double depth, String java, List<Step> steps, String gpu, String why, boolean ready) {
    }

    static final int GPU = 3;

    private final String java;
    private final List<Step> steps;
    private final String gpu;
    private final String why;
    private double depth;
    private double speed;
    private int target = 1;

    Dive(String java, List<Step> steps, String gpu, String why) {
        this.java = java;
        this.steps = steps;
        this.gpu = gpu;
        this.why = why;
    }

    void to(int level) {
        target = level;
    }

    double depth() {
        return depth;
    }

    boolean hasGpu() {
        return !gpu.isEmpty();
    }

    boolean over() {
        return target == 0 && depth < 0.01;
    }

    void step(double seconds) {
        double wanted = Math.clamp((target - depth) * 2.4, -1.1, 0.8);
        speed += (wanted - speed) * (1 - Math.exp(-4 * seconds));
        depth = Math.clamp(depth + speed * seconds, 0, GPU);
    }

    /** How much of the sky is gone. It never goes completely. */
    double veil() {
        return 0.8 * Math.clamp(depth * 1.4 - 0.2, 0, 1);
    }

    Shapes shapes(boolean ready) {
        return new Shapes(depth, java, steps, gpu, why, ready);
    }

    /** Reads the bytecode of the method. @param before lines of the source that nobody typed */
    static List<Step> steps(byte[] file, int before) throws IOException {
        var method = ClassFile.of().parse(file).methods().stream().filter(m -> m.methodName().equalsString("mine")).findFirst().orElseThrow(() -> new IOException("no method"));
        var code = method.code().orElseThrow(() -> new IOException("no bytecode"));
        var places = new HashMap<Label, Integer>();
        var names = new HashMap<Integer, String>();
        int at = 0;
        for (var part : code) {
            switch (part) {
                case LabelTarget t -> places.put(t.label(), at);
                case LocalVariable v -> names.putIfAbsent(v.slot(), v.name().stringValue());
                case Instruction i -> at += i.sizeInBytes();
                default -> { }
            }
        }
        var steps = new ArrayList<Step>();
        int line = 0;
        at = 0;
        for (var part : code) {
            if (part instanceof LineNumber n) {
                line = n.line() - before;
            } else if (part instanceof Instruction i) {
                steps.add(step(i, line, at, places, names));
                at += i.sizeInBytes();
            }
        }
        return steps;
    }

    private static Step step(Instruction i, int line, int at, java.util.Map<Label, Integer> places, java.util.Map<Integer, String> names) {
        String op = i.opcode().name().toLowerCase(Locale.ROOT);
        return switch (i) {
            case LoadInstruction l -> new Step(line, at, op + (op.matches(".*_\\d") ? "" : " " + l.slot()), "take " + names.getOrDefault(l.slot(), "a value"));
            case StoreInstruction s -> new Step(line, at, op + (op.matches(".*_\\d") ? "" : " " + s.slot()), "keep it as " + names.getOrDefault(s.slot(), "a value"));
            case IncrementInstruction n -> new Step(line, at, op + " " + n.slot() + " " + n.constant(), "add " + n.constant() + " to " + names.getOrDefault(n.slot(), "a value"));
            case ConstantInstruction c -> new Step(line, at, op.matches(".*_\\w+") && !op.contains("ldc") ? op : op + " " + c.constantValue(), "take " + c.constantValue());
            case InvokeInstruction v -> new Step(line, at, op + " " + v.name().stringValue(), "call " + v.name().stringValue());
            case BranchInstruction b -> new Step(line, at, op + " " + places.get(b.target()), op.startsWith("goto") ? "go on at " + places.get(b.target()) : branch(op) + ", go to " + places.get(b.target()));
            default -> new Step(line, at, op, plain(op));
        };
    }

    private static String branch(String op) {
        return switch (op.replace("if_icmp", "if")) {
            case "ifeq" -> "if equal";
            case "ifne" -> "if not equal";
            case "iflt" -> "if less";
            case "ifle" -> "if less or equal";
            case "ifgt" -> "if greater";
            default -> "if greater or equal";
        };
    }

    private static String plain(String op) {
        return op.endsWith("return") ? "give it back" : op.contains("cmp") ? "compare" : switch (op.length() > 1 ? op.substring(1) : op) {
            case "add" -> "add";
            case "sub" -> "subtract";
            case "mul" -> "multiply";
            case "div" -> "divide";
            case "rem" -> "the rest of a division";
            case "neg" -> "turn the sign";
            case "2i" -> "make it whole";
            case "2f", "2d", "2l" -> "change its kind";
            case "up" -> "take it twice";
            case "op" -> "drop it";
            default -> "";
        };
    }

    /** The kernel with the method in it, out of all programs that TornadoVM wrote down, or "". */
    static String kernel(String all) {
        var out = new StringBuilder();
        boolean in = false;
        int open = 0;
        for (String line : all.lines().toList()) {
            in |= line.contains("Far_near") && line.contains("kernel") || line.contains("Far_near") && line.contains("__global__");
            if (in) {
                out.append(line.replaceAll("\\s+// Far\\.java:\\d+", "")).append('\n');
                open += (int) (line.chars().filter(c -> c == '{').count() - line.chars().filter(c -> c == '}').count());
                if (open == 0 && line.strip().startsWith("}")) {
                    break;
                }
            }
        }
        // the first line has all that a GPU could want to know. What this kernel does not use is left out, and the page says so
        return out.toString().replaceFirst("\\((?s:.)*?\\)\\s*\\{", "( … )\n{").strip();
    }
}
