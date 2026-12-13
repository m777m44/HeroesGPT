<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Core engineering

# System design

Turn product requirements into explicit architecture decisions, capacity estimates, and failure-aware trade-offs.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic backend development, databases, and HTTP.
- Ability to estimate rates, storage growth, and latency with simple arithmetic.

## Learning path

1. Clarify users, operations, consistency needs, traffic shape, and failure expectations before drawing components.
2. Estimate throughput and storage, then choose boundaries, data models, indexes, caches, and queues.
3. Walk through overload, partial failures, migrations, and recovery; state where consistency or availability changes.
4. Build a small prototype to test the riskiest assumption and record the decisions in an architecture note.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [The Architecture of Open Source Applications](https://aosabook.org/en/) | Book | Read explanations of real systems from contributors and compare their design constraints. |
| [Google SRE book](https://sre.google/sre-book/table-of-contents/) | Book | Connect architecture choices to reliability, operations, and failure handling. |
| [System Design Primer](https://github.com/donnemartin/system-design-primer) | Repository | Use worked design prompts and component discussions as practice material. |
| [Patterns of Distributed Systems](https://martinfowler.com/articles/patterns-of-distributed-systems/) | Reference | Study pattern explanations grounded in replication, coordination, and fault tolerance. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Design a URL shortener

Write requirements, API contracts, a data model, and rough capacity estimates. Explain collisions, abuse prevention, and expiration.

### Intermediate: Prototype a queue-backed workflow

Build a small order or notification workflow. Demonstrate duplicate handling, retries, and a clear source of truth.

### Advanced: Architecture review with evidence

Design a multi-region service, identify failure domains, and test one high-risk assumption with a prototype or simulation. Record trade-offs and alternatives.

## Readiness checklist

- [ ] Tie each component to a requirement rather than adding technology for appearance.
- [ ] Estimate capacity with units and distinguish peak from average traffic.
- [ ] Explain failure modes, data ownership, and a recovery strategy.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Distributed systems](../distributed-systems/README.md)
- [Databases and storage](../databases/README.md)
- [Site reliability engineering](../sre/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
