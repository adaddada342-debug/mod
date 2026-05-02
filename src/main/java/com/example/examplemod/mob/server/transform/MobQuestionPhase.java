package com.example.examplemod.mob.server.transform;

public enum MobQuestionPhase {
    PRESSURE,
    EXTRACTION_SURGE,
    CATASTROPHIC_CONTROL,
    AFTERMATH;

    public MobQuestionPhase nextLoopingPhase() {
        return switch (this) {
            case PRESSURE -> EXTRACTION_SURGE;
            case EXTRACTION_SURGE -> CATASTROPHIC_CONTROL;
            case CATASTROPHIC_CONTROL -> AFTERMATH;
            case AFTERMATH -> EXTRACTION_SURGE;
        };
    }
}