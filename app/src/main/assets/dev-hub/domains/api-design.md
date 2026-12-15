<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Build software

# API design and integration

Design explicit service contracts, consistent errors, authorization boundaries, and integrations that tolerate failure.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic HTTP methods, status codes, headers, and JSON.
- Ability to implement and call a simple server endpoint.

## Learning path

1. Model resources and operations, including pagination, filtering, and error representation.
2. Write a machine-readable contract and validate both requests and responses against it.
3. Design authentication, per-resource authorization, idempotency, rate limits, and compatibility rules.
4. Test a real client integration and document retries, timeouts, deprecation, and observability.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [OpenAPI specification](https://spec.openapis.org/oas/v3.1.1.html) | Reference | Describe HTTP API contracts using a versioned specification. |
| [JSON Schema getting started](https://json-schema.org/learn/getting-started-step-by-step) | Documentation | Learn structural validation and the limits of schemas versus business rules. |
| [OpenAPI specification source](https://github.com/OAI/OpenAPI-Specification) | Repository | Follow specification examples, proposals, and compatibility discussions. |
| [Spectral source](https://github.com/stoplightio/spectral) | Repository | Explore linting of API descriptions and organization-specific contract rules. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Contract-first task API

Write an OpenAPI description, implement it, and test schema conformance for both success and error responses.

### Intermediate: Webhook delivery service

Implement signature verification, replay protection, bounded retries, and an idempotent receiver. Include duplicate-delivery tests.

### Advanced: Versioned partner integration

Build a client and service that evolve through a compatible change. Document limits, timeout budgets, and a deprecation migration.

## Readiness checklist

- [ ] Distinguish transport failures, validation errors, and business conflicts.
- [ ] Demonstrate object-level authorization and idempotent retry behavior.
- [ ] Explain compatibility guarantees and verify the contract in automated tests.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Backend development](../backend/README.md)
- [Cybersecurity and application security](../security/README.md)
- [Distributed systems](../distributed-systems/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
