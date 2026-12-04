package dev.xzyyysh.chessengine.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyHuman {

    public static final int LINES = 3;
    public static final int MAX_SKILL = 20;

    private static final int DEPTH_JITTER = 1;
    private static final double TIME_JITTER = 0.25d;
    private static final String DEFAULT_PRESET = "master";

    private static final Map<String, Preset> PRESETS = new LinkedHashMap<>();

    static {
        register("beginner", 0.14d, 52d, 240, 1, -6);
        register("novice", 0.19d, 38d, 165, 2, -5);
        register("casual", 0.24d, 29d, 115, 4, -4);
        register("intermediate", 0.29d, 23d, 85, 6, -3);
        register("club", 0.34d, 18d, 55, 8, -2);
        register("expert", 0.40d, 14d, 40, 10, -1);
        register(DEFAULT_PRESET, 0.44d, 12d, 32, 12, 0);
        register("hikaru", 0.50d, 10d, 24, 14, 1);
        register("gm", 0.65d, 6d, 12, 16, 3);
        register("stealth", 0.78d, 4d, 6, 18, 4);
    }

    private ChessyHuman() {
    }

    public static Preset preset(String name) {
        Preset preset = name == null ? null : PRESETS.get(name.trim().toLowerCase());
        return preset == null ? PRESETS.get(DEFAULT_PRESET) : preset;
    }

    public static String[] names() {
        return PRESETS.keySet().toArray(new String[0]);
    }

    public static String shift(String name, int delta) {
        String[] names = names();
        String current = preset(name).name;
        int index = 0;
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(current)) {
                index = i;
                break;
            }
        }
        int next = (index + delta) % names.length;
        return names[next < 0 ? next + names.length : next];
    }

    public static int depth(int base, Preset preset) {
        int adjusted = base + preset.depthAdj;
        int jitter = ThreadLocalRandom.current().nextInt(-DEPTH_JITTER, DEPTH_JITTER + 1);
        int value = adjusted + jitter;
        return value < ChessySettings.MIN_DEPTH ? ChessySettings.MIN_DEPTH
                : (value > ChessySettings.MAX_DEPTH ? ChessySettings.MAX_DEPTH : value);
    }

    public static int time(ChessySettings settings) {
        int budget = settings.humanTime();
        if (budget <= 0) {
            return 0;
        }
        double factor = 1d + (ThreadLocalRandom.current().nextDouble() - 0.5d) * 2d * TIME_JITTER;
        return Math.max(50, (int) Math.round(budget * factor));
    }

    public static ChessyCandidate choose(Preset preset, Map<Integer, ChessyCandidate> candidates) {
        ChessyCandidate first = candidates.get(1);
        if (first == null || first.move == null || first.mate != 0 || preset.top1 >= 1d) {
            return null;
        }
        List<Choice> alternatives = new ArrayList<>();
        double sum = 0d;
        for (ChessyCandidate candidate : candidates.values()) {
            if (candidate == first || candidate.move == null || candidate.mate != 0) {
                continue;
            }
            int loss = first.cp - candidate.cp;
            if (loss < 0 || loss > preset.maxLoss) {
                continue;
            }
            double weight = Math.exp(-loss / preset.temp);
            if (weight <= 0d) {
                continue;
            }
            alternatives.add(new Choice(candidate, weight));
            sum += weight;
        }
        if (alternatives.isEmpty()) {
            return null;
        }
        double straight = preset.top1 / (1d - preset.top1) * sum;
        double ticket = ThreadLocalRandom.current().nextDouble(straight + sum);
        if (ticket < straight) {
            return null;
        }
        double cursor = ticket - straight;
        for (Choice choice : alternatives) {
            cursor -= choice.weight;
            if (cursor <= 0d) {
                return choice.candidate;
            }
        }
        return alternatives.get(alternatives.size() - 1).candidate;
    }

    private static void register(String name, double top1, double temp, int maxLoss, int skill, int depthAdj) {
        PRESETS.put(name, new Preset(name, top1, temp, maxLoss, skill, depthAdj));
    }

    public static final class Preset {

        public final String name;
        public final double top1;
        public final double temp;
        public final int maxLoss;
        public final int skill;
        public final int depthAdj;

        private Preset(String name, double top1, double temp, int maxLoss, int skill, int depthAdj) {
            this.name = name;
            this.top1 = top1;
            this.temp = temp;
            this.maxLoss = maxLoss;
            this.skill = skill;
            this.depthAdj = depthAdj;
        }

        public String describe() {
            return name + " top1=" + top1 + " temp=" + temp + " maxLoss=" + maxLoss
                    + " skill=" + skill + " depthAdj=" + depthAdj;
        }
    }

    private static final class Choice {

        private final ChessyCandidate candidate;
        private final double weight;

        private Choice(ChessyCandidate candidate, double weight) {
            this.candidate = candidate;
            this.weight = weight;
        }
    }
}
