<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Build software

# Desktop application development

Build installable applications with native integrations, durable local data, and predictable update behavior.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Comfort with one application language and event-driven programming.
- Access to at least one target desktop operating system.

## Learning path

1. Choose a native toolkit or web-based desktop shell and learn its event loop and process boundaries.
2. Implement windows, menus, keyboard shortcuts, preferences, and platform-appropriate file access.
3. Separate UI work from long-running tasks and protect local persistence from partial writes.
4. Package the application, test clean installation and upgrade, and document signing and update constraints.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Qt documentation](https://doc.qt.io/qt-6/) | Documentation | Learn a mature cross-platform toolkit and its application, UI, and threading models. |
| [Tauri documentation](https://v2.tauri.app/) | Documentation | Study a desktop application shell with explicit frontend-to-native capability boundaries. |
| [Tauri source](https://github.com/tauri-apps/tauri) | Repository | Inspect application examples and native command permissions. |
| [Electron source](https://github.com/electron/electron) | Repository | Explore a desktop runtime built around browser and Node.js technologies. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Local Markdown notebook

Create a notebook with open-save dialogs, unsaved-change warnings, shortcuts, and atomic file saves.

### Intermediate: Background file indexer

Keep the UI responsive while indexing a selected folder. Support progress, cancellation, permission errors, and restart recovery.

### Advanced: Packaged desktop utility

Produce an installer for one platform and document others' constraints. Test settings migration, clean uninstall, and a failed update scenario.

## Readiness checklist

- [ ] Explain your UI thread and how work crosses process or thread boundaries.
- [ ] Handle paths, permissions, and corrupted local state without losing user data.
- [ ] Install and upgrade a packaged build on a clean test environment.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Accessibility and inclusive interfaces](../accessibility/README.md)
- [Cybersecurity and application security](../security/README.md)
- [Testing and software quality](../testing-quality/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
