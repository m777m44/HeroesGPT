<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Core engineering

# Databases and storage

Model data, preserve invariants, write efficient queries, and practice backup and recovery before you need them.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic programming and familiarity with files and structured data.
- Enough SQL to read a SELECT statement, or willingness to learn it first.

## Learning path

1. Learn relational modeling, keys, constraints, joins, and transaction boundaries using a small real dataset.
2. Inspect query plans and add indexes based on measured access patterns and write costs.
3. Study isolation, locks, migrations, backups, and the differences between relational and other storage models.
4. Rehearse recovery, concurrent updates, and schema evolution while checking application invariants.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [PostgreSQL tutorial](https://www.postgresql.org/docs/current/tutorial.html) | Documentation | Learn relational concepts, SQL, and PostgreSQL through a structured introduction. |
| [SQLite documentation](https://www.sqlite.org/docs.html) | Documentation | Study embedded SQL, file-based persistence, and the engine's documented constraints. |
| [PostgreSQL source](https://github.com/postgres/postgres) | Repository | Read a production database's implementation, tests, and contributor documentation. |
| [SQLite source mirror](https://github.com/sqlite/sqlite) | Repository | Browse engine internals; follow the project's own contribution and source-hosting guidance. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Library lending database

Create a schema with keys and constraints, write representative queries, and include sample data and migrations.

### Intermediate: Concurrent reservation service

Model limited inventory and test competing reservations. Explain the isolation level and demonstrate prevention of overselling.

### Advanced: Recovery and performance lab

Generate a workload, inspect query plans, measure an index trade-off, and restore a backup into a fresh database with integrity checks.

## Readiness checklist

- [ ] Use constraints and transactions to protect data rather than relying only on application checks.
- [ ] Read a query plan and justify an index with measurements.
- [ ] Restore a backup and explain the data-loss and downtime assumptions.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Backend development](../backend/README.md)
- [Data engineering](../data-engineering/README.md)
- [Distributed systems](../distributed-systems/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
