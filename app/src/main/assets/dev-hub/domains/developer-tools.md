<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Quality and developer growth

# Developer tools and workflow

Use editors, shells, search, debuggers, and automation to shorten the path from a question to reliable evidence.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic programming and a small project you can inspect.
- Access to a terminal and any editor; paid tools are not required.

## Learning path

1. Learn navigation, project search, version-control views, and language-aware editing in one editor.
2. Use shell pipelines, quoting, environment variables, and reproducible commands for routine work.
3. Debug with breakpoints, stack traces, logging, and profiling rather than repeatedly guessing at fixes.
4. Automate a repeated task with a documented script and keep configuration portable and free of secrets.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [The Missing Semester](https://missing.csail.mit.edu/) | Course | Learn shell tools, editors, version control, debugging, profiling, and practical workflows. |
| [Visual Studio Code documentation](https://code.visualstudio.com/docs) | Documentation | Explore editor navigation, debugging, tasks, and project configuration. |
| [Neovim source](https://github.com/neovim/neovim) | Repository | Study an extensible terminal-based editor and its documented configuration model. |
| [ripgrep source](https://github.com/BurntSushi/ripgrep) | Repository | Learn a fast search tool and inspect its examples, flags, and implementation. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Personal workflow reference

Document the commands you actually use to search, run, debug, and test a project. Verify each one from a fresh terminal.

### Intermediate: One-command development task

Automate a recurring setup or verification task with explicit inputs, safe defaults, and useful errors. Test it on a clean checkout.

### Advanced: Measured debugging workflow

Investigate a real performance or correctness issue using a debugger or profiler. Preserve a reproducer and explain which evidence led to the fix.

## Readiness checklist

- [ ] Find a definition, caller, failure, or relevant log without browsing files blindly.
- [ ] Keep credentials and machine-specific paths out of shared configuration.
- [ ] Choose automation because a task is repeated and understood, not because a tool is fashionable.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Command-line applications](../cli/README.md)
- [Git and open-source collaboration](../git-open-source/README.md)
- [Testing and software quality](../testing-quality/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
