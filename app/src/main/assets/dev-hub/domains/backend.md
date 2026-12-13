<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Build software

# Backend development

Implement server-side application logic, persistence, background work, and reliable service behavior.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Working knowledge of one programming language.
- Basic HTTP requests, command-line use, and Git.

## Learning path

1. Trace a request from routing through validation, business logic, and an HTTP response.
2. Model persistent data, write migrations, and use transactions to protect application invariants.
3. Add authentication, authorization, configuration, and background tasks with explicit failure handling.
4. Test integration boundaries, instrument the service, and rehearse a deployment and rollback.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Django documentation](https://docs.djangoproject.com/en/stable/) | Documentation | Learn a structured application framework with ORM, authentication, and deployment guidance. |
| [FastAPI documentation](https://fastapi.tiangolo.com/) | Documentation | Explore typed request validation and API-oriented service development. |
| [Django source](https://github.com/django/django) | Repository | Study mature framework tests, database abstractions, and security-related changes. |
| [FastAPI source](https://github.com/fastapi/fastapi) | Repository | Follow examples, tests, and design choices for a smaller API-focused framework. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Notes service

Create a CRUD service backed by a database. Include migrations, input validation, consistent errors, and integration tests.

### Intermediate: Background export service

Queue an export job, expose its status, and make retries idempotent. Demonstrate recovery from a worker crash.

### Advanced: Multi-tenant service

Add tenant isolation, role-based authorization, audit events, and observability. Prove cross-tenant access is rejected in tests.

## Readiness checklist

- [ ] Explain transaction boundaries and the failure cases they prevent.
- [ ] Distinguish authentication, authorization, validation, and business rules.
- [ ] Deploy from documented configuration and recover from a failed database or worker.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [API design and integration](../api-design/README.md)
- [Databases and storage](../databases/README.md)
- [Cybersecurity and application security](../security/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
