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
        updateDetail(detail);
    }

    /** Add an observed stage, for workflows whose steps are not known in advance. */
    public void advance(String title, String detail) {
        String clean = title == null ? "" : title.replace('\n', ' ').replace('\r', ' ').trim();
        if (clean.isEmpty()) { updateDetail(detail); return; }
        if (clean.length() > 160) clean = clean.substring(0, 160) + "…";
        if (active >= 0 && clean.equals(plan.steps.get(active).title)) {
            updateDetail(detail);
            return;
        }
        // The persisted plan protocol supports at most 24 steps.
        if (plan.steps.size() >= 24) { updateDetail(detail); return; }
        if (active >= 0) plan.steps.get(active).state = PlanParser.DONE;
        plan.steps.add(new PlanParser.Step(clean, PlanParser.ACTIVE));
        active = plan.steps.size() - 1;
        updateDetail(detail);
    }

    public void updateDetail(String detail) {
        if (active < 0) return;
        String text = detail == null ? "" : detail.replace('\n', ' ').replace('\r', ' ').trim();
        plan.activeDetail = text.length() > 240 ? text.substring(0, 240) + "…" : text;
    }

    /** Completion ends the current stage; interruption leaves it pending, not falsely complete. */
    public void finish(boolean completed) {
        if (active >= 0) plan.steps.get(active).state = completed ? PlanParser.DONE : PlanParser.TODO;
        active = -1;
        plan.activeDetail = "";
    }

    public PlanParser.Plan plan() { return plan; }
}
