package com.heroes.gpt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Independent deployment inputs captured from one chat, with later files taking precedence. */
public final class ArtifactSnapshots {
    private ArtifactSnapshots() { }

    public static List<CodeArtifacts.Artifact> merge(List<CodeArtifacts.Artifact> prior,
                                                      List<CodeArtifacts.Artifact> generated) {
        Map<String, CodeArtifacts.Artifact> byPath = new LinkedHashMap<>();
        add(byPath, prior);
        add(byPath, generated);
        return new ArrayList<>(byPath.values());
    }

    private static void add(Map<String, CodeArtifacts.Artifact> out, List<CodeArtifacts.Artifact> values) {
        if (values == null) return;
        for (CodeArtifacts.Artifact a : values) {
            if (a == null || a.fileName == null || a.fileName.isEmpty() || a.content == null) continue;
            CodeArtifacts.Artifact copy = new CodeArtifacts.Artifact();
            copy.id = a.id; copy.fileName = a.fileName; copy.language = a.language;
            copy.langKey = a.langKey; copy.ext = a.ext; copy.icon = a.icon;
            copy.badgeColor = a.badgeColor; copy.content = a.content; copy.lines = a.lines;
            copy.sizeBytes = a.sizeBytes; copy.previewable = a.previewable;
            copy.runnable = a.runnable; copy.isDocument = a.isDocument;
            out.put(copy.fileName, copy);
        }
    }
}
