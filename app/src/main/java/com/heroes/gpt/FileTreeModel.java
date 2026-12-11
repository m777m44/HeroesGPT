package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure model behind the HEROES AGENTS file tree (no Android types, unit tested).
 *
 * Takes the flat list of generated file paths and produces the rows a VS Code style
 * explorer shows: folders first, alphabetical, with expand / collapse state and the
 * file that is currently being written marked as active.
 */
public final class FileTreeModel {

    public static final class Node {
        public final String name;
        /** Full path from the project root ("" for the root itself). */
        public final String path;
        public final boolean dir;
        public final List<Node> children = new ArrayList<>();

        Node(String name, String path, boolean dir) {
            this.name = name;
            this.path = path;
            this.dir = dir;
        }

        /** Number of files below this node (1 for a file). */
        public int fileCount() {
            if (!dir) return 1;
            int n = 0;
            for (Node c : children) n += c.fileCount();
            return n;
        }
    }

    public static final class Row {
        public final String name;
        public final String path;
        public final boolean dir;
        public final int depth;
        /** Folders only: whether the children are currently shown. */
        public final boolean expanded;
        /** The file being written right now, or a folder that contains it. */
        public final boolean active;
        /** Folders only: number of files inside. */
        public final int fileCount;

        Row(String name, String path, boolean dir, int depth, boolean expanded, boolean active, int fileCount) {
            this.name = name;
            this.path = path;
            this.dir = dir;
            this.depth = depth;
            this.expanded = expanded;
            this.active = active;
            this.fileCount = fileCount;
        }
    }

    private static final Comparator<Node> ORDER = (a, b) -> {
        if (a.dir != b.dir) return a.dir ? -1 : 1;
        int c = a.name.toLowerCase(Locale.ROOT).compareTo(b.name.toLowerCase(Locale.ROOT));
        return c != 0 ? c : a.name.compareTo(b.name);
    };

    private FileTreeModel() {}

    /** Normalises separators, drops empty / "." segments and refuses ".." escapes. */
    public static String normalize(String path) {
        return SandboxScript.safeRelativePath(path);
    }

    /** Builds the tree. Duplicate and invalid paths are ignored. */
    public static Node build(List<String> paths) {
        Node root = new Node("", "", true);
        if (paths == null) return root;
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : paths) {
            String p = normalize(raw);
            if (p == null || !seen.add(p)) continue;
            String[] parts = p.split("/");
            Node cur = root;
            StringBuilder acc = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) acc.append('/');
                acc.append(parts[i]);
                boolean last = i == parts.length - 1;
                Node next = null;
                for (Node c : cur.children) {
                    if (c.name.equals(parts[i]) && c.dir == !last) {
                        next = c;
                        break;
                    }
                }
                if (next == null) {
                    next = new Node(parts[i], acc.toString(), !last);
                    cur.children.add(next);
                }
                cur = next;
            }
        }
        sort(root);
        return root;
    }

    private static void sort(Node n) {
        if (!n.dir) return;
        Collections.sort(n.children, ORDER);
        for (Node c : n.children) sort(c);
    }

    /** Folder paths that contain {@code filePath}, outermost first. */
    public static List<String> ancestors(String filePath) {
        List<String> out = new ArrayList<>();
        String p = normalize(filePath);
        if (p == null) return out;
        int idx = p.indexOf('/');
        while (idx > 0) {
            out.add(p.substring(0, idx));
            idx = p.indexOf('/', idx + 1);
        }
        return out;
    }

    /**
     * Visible rows in display order.
     *
     * @param collapsedDirs folder paths the user collapsed (everything else is open)
     * @param activePath    file currently being written, or null
     */
    public static List<Row> flatten(Node root, Set<String> collapsedDirs, String activePath) {
        List<Row> out = new ArrayList<>();
        String active = normalize(activePath);
        if (root != null) walk(root, 0, collapsedDirs, active, out);
        return out;
    }

    private static void walk(Node n, int depth, Set<String> collapsed, String active, List<Row> out) {
        for (Node c : n.children) {
            if (c.dir) {
                boolean open = collapsed == null || !collapsed.contains(c.path);
                boolean holdsActive = active != null && active.startsWith(c.path + "/");
                out.add(new Row(c.name, c.path, true, depth, open, holdsActive, c.fileCount()));
                if (open) walk(c, depth + 1, collapsed, active, out);
            } else {
                out.add(new Row(c.name, c.path, false, depth, false, c.path.equals(active), 1));
            }
        }
    }

    /** Opens every folder on the way to {@code filePath} so the active file is visible. */
    public static void reveal(Set<String> collapsedDirs, String filePath) {
        if (collapsedDirs == null || collapsedDirs.isEmpty()) return;
        for (String a : ancestors(filePath)) collapsedDirs.remove(a);
    }

    /** Cheap fingerprint of what the view would render; equal fingerprints need no rebuild. */
    public static String signature(List<Row> rows) {
        StringBuilder sb = new StringBuilder(rows.size() * 24);
        for (Row r : rows) {
            sb.append(r.depth).append(r.dir ? (r.expanded ? 'D' : 'd') : 'f')
                    .append(r.active ? '*' : ' ').append(r.path);
            if (r.dir) sb.append('#').append(r.fileCount);
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Emoji icon for a row, VS Code explorer style. */
    public static String icon(Row r) {
        if (r.dir) return r.expanded ? "📂" : "📁";
        return "📄";
    }
}
