package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Bounded, locale-independent status line: one or more message keys with their arguments.
 * Rendering resolves every part in the current locale; parts are joined with a middle dot so a
 * composed line can keep a prefix and a refresh summary without concatenating raw strings.
 */
public record MessageRef(List<Part> parts) {

    public static final int MAX_PARTS = 3;
    public static final int MAX_ARGS = 4;
    private static final String SEPARATOR = " · ";
    private static final String GLUE = " ";
    private static final MessageRef EMPTY = new MessageRef(List.of());

    public MessageRef {
        List<Part> bounded = new ArrayList<>(partList(parts).size());
        for (Part part : partList(parts)) {
            if (bounded.size() >= MAX_PARTS) {
                break;
            }
            if (part != null) {
                bounded.add(part);
            }
        }
        parts = List.copyOf(bounded);
    }

    public static MessageRef empty() {
        return EMPTY;
    }

    public static MessageRef of(String key, Object... args) {
        return new MessageRef(List.of(new Part(key, args)));
    }

    /** Appends one key; a fourth part is dropped so a status line can never grow without bound. */
    public MessageRef plus(String key, Object... args) {
        if (parts.size() >= MAX_PARTS) {
            return this;
        }
        List<Part> next = new ArrayList<>(parts.size() + 1);
        next.addAll(parts);
        next.add(new Part(key, args));
        return new MessageRef(next);
    }

    /**
     * Appends one key directly after the previous text (a single space, no middle dot) so an
     * operation title can own a localized result suffix without rewording the joined status line.
     */
    public MessageRef plusSuffix(String key, Object... args) {
        if (parts.size() >= MAX_PARTS) {
            return this;
        }
        List<Part> next = new ArrayList<>(parts.size() + 1);
        next.addAll(parts);
        next.add(new Part(key, args, true));
        return new MessageRef(next);
    }

    /** Appends another reference part by part, still capped at {@link #MAX_PARTS}. */
    public MessageRef plus(MessageRef other) {
        if (other == null || other.parts.isEmpty() || parts.size() >= MAX_PARTS) {
            return this;
        }
        List<Part> next = new ArrayList<>(parts.size() + other.parts.size());
        next.addAll(parts);
        next.addAll(other.parts);
        return new MessageRef(next);
    }

    public boolean isEmpty() {
        return parts.isEmpty();
    }

    public String format(Messages messages) {
        if (messages == null || parts.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (Part part : parts) {
            String text = messages.t(part.key(), part.args().toArray());
            if (text.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(part.glueBefore() ? GLUE : SEPARATOR);
            }
            out.append(text);
        }
        return out.toString();
    }

    public record Part(String key, List<Object> args, boolean glueBefore) {

        public Part(String key, List<Object> args) {
            this(key, args, false);
        }

        public Part {
            key = key == null ? "" : key;
            List<Object> safe = new ArrayList<>(MAX_ARGS);
            if (args != null) {
                for (Object arg : args) {
                    if (safe.size() >= MAX_ARGS) {
                        break;
                    }
                    safe.add(arg == null ? "" : arg);
                }
            }
            args = List.copyOf(safe);
        }

        Part(String key, Object[] args) {
            this(key, args == null ? List.of() : Arrays.asList(args), false);
        }

        Part(String key, Object[] args, boolean glueBefore) {
            this(key, args == null ? List.of() : Arrays.asList(args), glueBefore);
        }
    }

    private static List<Part> partList(List<Part> parts) {
        return parts == null ? List.of() : parts;
    }
}
