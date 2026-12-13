<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Infrastructure and operations

# Linux and systems fundamentals

Understand processes, filesystems, permissions, memory, services, and the tools used to inspect a running system.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic shell navigation and a disposable Linux environment or virtual machine.
- Familiarity with a text editor and a small program you can run.

## Learning path

1. Learn filesystem layout, users, groups, permissions, pipes, redirection, and shell quoting.
2. Inspect processes, signals, environment variables, open files, and resource consumption.
3. Run a service with explicit users, configuration, logging, and restart behavior.
4. Diagnose storage, memory, CPU, and network problems in a disposable environment and record the evidence.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [GNU Bash manual](https://www.gnu.org/software/bash/manual/) | Documentation | Learn shell expansion, quoting, pipelines, scripting, and execution semantics. |
| [Linux kernel documentation](https://www.kernel.org/doc/html/latest/) | Documentation | Consult system interfaces and kernel behavior after learning user-space basics. |
| [Linux source](https://github.com/torvalds/linux) | Repository | Explore operating-system implementation and the scale of subsystem organization. |
| [systemd source](https://github.com/systemd/systemd) | Repository | Study a service-management stack used by many, but not all, Linux distributions. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: System inspection report

Write a script that reports processes, memory, disks, and service state without modifying the system. Handle missing tools and permission errors.

### Intermediate: Supervised local service

Run a small service under an unprivileged user with persistent logs and a documented restart policy. Test termination and startup failure.

### Advanced: Resource-pressure lab

In a disposable VM, reproduce a storage or memory constraint, diagnose it from evidence, and recover without deleting unrelated data.

## Readiness checklist

- [ ] Use permissions and process ownership rather than running everything as an administrator.
- [ ] Explain shell quoting, signals, file descriptors, and environment inheritance.
- [ ] Choose a diagnostic tool based on a hypothesis and record what its output establishes.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Networking and internet protocols](../networking/README.md)
- [DevOps and delivery](../devops/README.md)
- [Command-line applications](../cli/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
