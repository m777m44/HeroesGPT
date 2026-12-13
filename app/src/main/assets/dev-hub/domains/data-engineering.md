<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# Data engineering

Build trustworthy data pipelines with explicit schemas, incremental processing, lineage, and recovery behavior.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- SQL, Python or another data-processing language, and basic storage concepts.
- Understanding of batch jobs, files, and network failures.

## Learning path

1. Model source data, destination schemas, ownership, and freshness requirements before selecting orchestration tools.
2. Build an idempotent batch pipeline with validation, partitioning, and visible input-output counts.
3. Add incremental processing, checkpoints, schema-evolution rules, and clear handling of late or duplicate records.
4. Test retries, backfills, dependency failures, and data-quality alerts using reproducible datasets.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Apache Airflow documentation](https://airflow.apache.org/docs/) | Documentation | Learn orchestration concepts, scheduling, task dependencies, and deployment considerations. |
| [Apache Spark documentation](https://spark.apache.org/docs/latest/) | Documentation | Study distributed data processing and execution behavior when a single machine is insufficient. |
| [Apache Airflow source](https://github.com/apache/airflow) | Repository | Read workflow examples, operators, and scheduler-related implementation. |
| [Apache Beam source](https://github.com/apache/beam) | Repository | Explore a unified programming model for batch and streaming pipelines. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Validated batch import

Load a public dataset into a database with schema checks, rejected-record reporting, and a rerun that does not duplicate rows.

### Intermediate: Incremental warehouse pipeline

Build staging and modeled tables with checkpoints, data tests, and lineage notes. Demonstrate a safe backfill after a logic change.

### Advanced: Late-data processing lab

Process a stream or simulated event log with duplicate and late events. Define correctness, replay the source, and verify recovery after interruption.

## Readiness checklist

- [ ] State freshness, completeness, schema, and ownership expectations for each dataset.
- [ ] Rerun or backfill a pipeline without silently duplicating or losing data.
- [ ] Explain how retries, late events, and schema changes affect downstream consumers.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Databases and storage](../databases/README.md)
- [Distributed systems](../distributed-systems/README.md)
- [Data analytics and visualization](../data-analytics/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
