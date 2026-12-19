package dev.emi.emi.config;

public enum HelpLevel {
    NONE,
    NORMAL,
    VERBOSE;

    public boolean has(HelpLevel level) {
        return this.ordinal() >= level.ordinal();
    }
}
