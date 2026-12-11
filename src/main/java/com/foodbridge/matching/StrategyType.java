package com.foodbridge.matching;

public enum StrategyType {
    /** Baseline: earliest-deadline-first, each batch goes to the nearest recipient with room. */
    GREEDY_EDF,
    /** Optimal: min-cost max-flow over a listing/recipient flow network. */
    MIN_COST_FLOW
}
