package com.heroes.gpt;

/** Tracks only stages actually entered by a pipeline. Not a success or time estimate. */
public final class PlanProgress {
    private final PlanParser.Plan plan;
    private int active = -1;

    public PlanProgress(String[] titles) {
        plan = PlanParser.fromStages(titles, -1, false);
    }

    /** A later event closes the previously entered stage; unvisited stages stay pending. */
    public void activate(int index, String detail) {
        if (index < 0 || index >= plan.steps.size()) return;
        if (active >= 0 && active != index) plan.steps.get(active).state = PlanParser.DONE;
        active = index;
        plan.steps.get(index).state = PlanParser.ACTIVE;
        plan.activeDetail = detail == null ? "" : detail;
    }

    /** Completion ends the current stage; interruption leaves it pending, not falsely complete. */
    public void finish(boolean completed) {
        if (active >= 0) plan.steps.get(active).state = completed ? PlanParser.DONE : PlanParser.TODO;
        active = -1;
        plan.activeDetail = "";
    }

    public PlanParser.Plan plan() { return plan; }
}
