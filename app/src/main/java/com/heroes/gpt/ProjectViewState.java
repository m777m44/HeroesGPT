package com.heroes.gpt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** In-memory view/editor state belonging to one conversation, not to message positions globally. */
public final class ProjectViewState {
    public final Set<String> expanded = new HashSet<>();
    public final Set<String> dismissed = new HashSet<>();
    public final Map<String, String> edited = new HashMap<>();
    public final List<String> workspaceFiles = new ArrayList<>();
    public final Map<String, String> workspaceContents = new HashMap<>();
    public final List<CodeArtifacts.Artifact> imported = new ArrayList<>();
    public boolean projectBarDismissed;

    public static ProjectViewState capture(Set<String> expanded, Set<String> dismissed,
            Map<String, String> edited, List<String> files, Map<String, String> contents,
            List<CodeArtifacts.Artifact> imported, boolean barDismissed) {
        ProjectViewState state = new ProjectViewState();
        state.expanded.addAll(expanded); state.dismissed.addAll(dismissed); state.edited.putAll(edited);
        state.workspaceFiles.addAll(files); state.workspaceContents.putAll(contents);
        state.imported.addAll(imported); state.projectBarDismissed = barDismissed;
        return state;
    }

    /** Replaces the target collections; it never merges state across chats. */
    public void restore(Set<String> expanded, Set<String> dismissed, Map<String, String> edited,
            List<String> files, Map<String, String> contents, List<CodeArtifacts.Artifact> imported) {
        expanded.clear(); expanded.addAll(this.expanded);
        dismissed.clear(); dismissed.addAll(this.dismissed);
        edited.clear(); edited.putAll(this.edited);
        files.clear(); files.addAll(workspaceFiles);
        contents.clear(); contents.putAll(workspaceContents);
        imported.clear(); imported.addAll(this.imported);
    }
}
