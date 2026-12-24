package io.github.xiao232ming.oritechaddonsone.addon;

/** The two ways the destroy addon can dispose of machine output. */
public enum DestroyMode {
    /** Let the normal output storage fill first, then discard the part that does not fit. */
    OVERFLOW("overflow"),
    /** Discard every output that matches the configured item or fluid filters. */
    FILTER("filter");

    private final String id;

    DestroyMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String labelKey() {
        return "gui.oritechaddonsone.destroy.mode." + id;
    }

    public static DestroyMode byOrdinal(int ordinal) {
        var values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : OVERFLOW;
    }
}
