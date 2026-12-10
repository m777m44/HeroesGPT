package com.heroes.gpt;

/** Recovers a build answer whose stream was cut off before it finished. */
final class PartialAnswer {
    /** Less code than this is not worth continuing from. */
    static final int MIN_CODE_CHARS = 1500;

    private PartialAnswer() {}

    /**
     * Returns the cut-off answer in a parseable form (an open code fence is
     * closed), or null when it holds too little code to continue from.
     */
    static String salvage(String partial) {
        if (partial == null) return null;
        String text = partial.trim();
        int firstFence = text.indexOf("```");
        if (firstFence < 0 || text.length() - firstFence < MIN_CODE_CHARS) return null;
        int fences = 0;
        for (int i = firstFence; i >= 0; i = text.indexOf("```", i + 3)) fences++;
        if (fences % 2 == 1) text = text + "\n```";
        return text;
    }
}
