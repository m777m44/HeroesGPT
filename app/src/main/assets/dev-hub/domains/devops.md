<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Infrastructure and operations

# DevOps and delivery

Make builds, tests, infrastructure changes, and releases repeatable, reviewable, and recoverable.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Git, shell basics, and the ability to run an application's tests.
- Basic Linux processes, files, networking, and environment configuration.

## Learning path

1. Create a deterministic build and test pipeline with explicit toolchain versions and dependency handling.
2. Package the application with clear runtime configuration, health checks, and a minimal attack surface.
3. Automate environment changes and releases with reviewed infrastructure and least-privilege credentials.
4. Practice rollback, migration compatibility, artifact provenance, and recovery when part of the pipeline fails.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Docker getting started](https://docs.docker.com/get-started/) | Documentation | Learn containers, images, networking, and application packaging fundamentals. |
| [OpenTofu documentation](https://opentofu.org/docs/) | Documentation | Study declarative infrastructure, state, planning, and provider interactions. |
| [Docker Compose source](https://github.com/docker/compose) | Repository | Explore reproducible multi-container development environments. |
| [Ansible source](https://github.com/ansible/ansible) | Repository | Study configuration management and repeatable automation patterns. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Continuous integration pipeline

Run tests on every pull request and publish a build artifact. Make a deliberately failing test block the pipeline.

### Intermediate: Reproducible application environment

Define an app and database locally with health checks and documented configuration. Recreate them on a clean machine.

### Advanced: Release and rollback rehearsal

Automate a staged release with a backward-compatible migration. Inject a failure, roll back safely, and record what remains changed.

## Readiness checklist

- [ ] Build and test the same revision in a clean environment.
- [ ] Keep secrets out of logs and grant workflows only the permissions they need.
- [ ] Explain rollback limits when a release includes state or schema changes.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Cloud engineering](../cloud/README.md)
- [Site reliability engineering](../sre/README.md)
- [Cybersecurity and application security](../security/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
