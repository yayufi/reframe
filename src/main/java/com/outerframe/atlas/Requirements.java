package com.outerframe.atlas;

import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import lombok.*;

/** Turns requirement columns ({@link Needs}) into readable lines. */
final class Requirements {
    static final Pattern SPACES = Pattern.compile("\\s+");
    /** Reuse parsed requirements across icons that share the same unlocks. */
    static final Map<Needs, List<Line>> CHECKABLE = new ConcurrentHashMap<>();

    @RequiredArgsConstructor
    static final class Line {
        final String text, skill;
        final int level;
        final String quest;
    }

    /** Lines such as {@code "25 Magic"} and {@code "Quest: Sea Slug"}. */
    private static List<Line> describe(Needs needs) {
        var lines = new ArrayList<Line>();
        for (String skill : needs.skills.split(";")) {
            var parts = SPACES.split(skill.trim(), 2);
            if (parts.length == 2 && isNumber(parts[0])) {
                String name = parts[1].trim();
                String shown = name.equals("Quest") ? " quest points"
                    : name.contains("+") ? " " + name.replace("+", " and ") + " together" : " " + name;
                lines.add(new Line(parts[0] + shown, name, Integer.parseInt(parts[0]), null));
            } else if (!skill.trim().isEmpty()) {
                lines.add(new Line(skill.trim(), null, 0, null));
            }
        }
        for (String quest : needs.quests.split(";")) {
            if (!quest.trim().isEmpty()) {
                lines.add(new Line("Quest: " + quest.trim(), null, 0, quest.trim()));
            }
        }
        return lines;
    }

    /** The lines {@link Unlocks} can tick off: skill levels and quests. */
    static List<Line> skillsAndQuests(Needs needs) {
        var lines = CHECKABLE.get(needs);
        if (lines == null) {
            lines = Collections.unmodifiableList(describe(needs));
            if (CHECKABLE.size() < Unlocks.CACHED) {
                CHECKABLE.put(needs, lines);
            }
        }
        return lines;
    }

    static boolean isNumber(String text) {
        return !text.isEmpty() && text.length() <= 9 && text.chars().allMatch(Character::isDigit);
    }
}
