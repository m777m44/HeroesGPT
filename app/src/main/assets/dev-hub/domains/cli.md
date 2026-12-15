<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Build software

# Command-line applications

Design composable terminal tools with clear interfaces, safe defaults, and dependable exit behavior.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic command-line navigation, files, and environment variables.
- One scripting or compiled language and the ability to run automated tests.

## Learning path

1. Define commands, flags, stdin, stdout, stderr, and exit codes as a public interface.
2. Parse arguments, validate inputs, and keep machine-readable output separate from progress messages.
3. Add dry runs for bulk changes, timeouts for external processes, and explicit overwrite behavior.
4. Test pipelines, non-interactive use, unusual paths, interruption, and installation from a clean environment.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Command Line Interface Guidelines](https://clig.dev/) | Reference | Use a focused guide to command behavior, discoverability, composition, and humane defaults. |
| [Python argparse](https://docs.python.org/3/library/argparse.html) | Documentation | Build a dependency-free command parser and learn its validation and help facilities. |
| [Click source](https://github.com/pallets/click) | Repository | Study command composition, testing helpers, and terminal behavior. |
| [Bubble Tea source](https://github.com/charmbracelet/bubbletea) | Repository | Explore event-driven terminal interfaces after a simple CLI is no longer sufficient. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Searchable bookmark CLI

Read and write a local bookmark file, support filtering, and provide JSON output. Test exit codes and malformed input.

### Intermediate: Safe batch renamer

Preview changes before applying them. Detect collisions, handle spaces and Unicode, and record enough information for recovery.

### Advanced: Concurrent workspace inspector

Inspect many repositories with bounded concurrency and timeouts. Produce deterministic output and isolate each repository's errors.

## Readiness checklist

- [ ] Document stdout, stderr, exit codes, and configuration precedence.
- [ ] Invoke external commands with argument lists instead of constructing a shell string from user input.
- [ ] Test dry runs, broken pipes, timeouts, and paths containing spaces.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Developer tools and workflow](../developer-tools/README.md)
- [Linux and systems fundamentals](../linux-systems/README.md)
- [Testing and software quality](../testing-quality/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
