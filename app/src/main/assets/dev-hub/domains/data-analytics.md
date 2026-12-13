<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# Data analytics and visualization

Answer business or product questions with documented metrics, reliable SQL, and charts that support a decision.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic SQL and comfort with tables and simple descriptive statistics.
- A concrete question and a dataset you are allowed to analyze.

## Learning path

1. Define each metric's numerator, denominator, time window, exclusions, and intended decision.
2. Join and aggregate data while checking grain, duplicates, missing records, and timezone boundaries.
3. Choose charts that match the comparison and disclose units, uncertainty, and filtering.
4. Deliver a dashboard or report with reconciliation checks, source definitions, and an explanation of what the data cannot establish.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [DuckDB documentation](https://duckdb.org/docs/stable/) | Documentation | Run analytical SQL over local files and learn query and storage behavior. |
| [Observable Plot documentation](https://observablehq.com/plot/) | Documentation | Learn declarative charts with explicit scales, marks, and transformations. |
| [DuckDB source](https://github.com/duckdb/duckdb) | Repository | Explore an analytical database and its examples and test approach. |
| [Metabase source](https://github.com/metabase/metabase) | Repository | Study an open-source analytics application and its dashboard workflow. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Metric definition notebook

Calculate a few product metrics from sample events. Include SQL, a metric dictionary, and tests for duplicate and missing events.

### Intermediate: Decision-oriented dashboard

Build a dashboard for one audience with a clear question, labeled units, filter behavior, and totals reconciled against raw queries.

### Advanced: Reproducible cohort analysis

Analyze retention or another cohort-based question with explicit eligibility and time windows. Show uncertainty and test alternate definitions.

## Readiness checklist

- [ ] Explain the data grain and avoid accidental multiplication from joins.
- [ ] Reconcile reported totals and make metric definitions visible.
- [ ] Choose a chart that communicates the comparison without distorting scale or hiding missing data.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Data science and experimentation](../data-science/README.md)
- [Data engineering](../data-engineering/README.md)
- [Technical writing and documentation](../technical-writing/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
