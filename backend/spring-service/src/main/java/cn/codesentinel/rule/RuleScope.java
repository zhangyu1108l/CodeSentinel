package cn.codesentinel.rule;

public enum RuleScope {
    PROJECT,
    TEAM,
    GLOBAL;

    public int defaultPriority() {
        return switch (this) {
            case PROJECT -> 100;
            case TEAM -> 200;
            case GLOBAL -> 300;
        };
    }
}
