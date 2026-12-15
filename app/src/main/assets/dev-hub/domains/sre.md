<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Infrastructure and operations

# Site reliability engineering

Turn user-facing reliability goals into instrumentation, operational limits, incident response, and tested recovery.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Experience running a service and reading logs.
- Basic metrics, HTTP behavior, and the difference between a symptom and a cause.

## Learning path

1. Define user-centered service-level indicators and objectives with explicit measurement windows.
2. Collect metrics, logs, and traces, then create dashboards that answer concrete operational questions.
3. Use error budgets, actionable alerts, runbooks, and incident roles to guide response and change.
4. Run failure exercises and blameless reviews, then remove recurring manual work with tested automation.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [The SRE Workbook](https://sre.google/workbook/table-of-contents/) | Book | Study practical reliability exercises, SLOs, alerting, and operational processes. |
| [Prometheus overview](https://prometheus.io/docs/introduction/overview/) | Documentation | Learn a metrics collection and query model before designing alerts. |
| [Prometheus source](https://github.com/prometheus/prometheus) | Repository | Explore metrics, scraping, rule evaluation, and operational implementation. |
| [OpenTelemetry Collector](https://github.com/open-telemetry/opentelemetry-collector) | Repository | Study configurable telemetry collection and processing across signals. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Useful service dashboard

Instrument one user journey with request rate, errors, and duration. Include a dashboard explanation and a sample failure.

### Intermediate: SLO and alerting lab

Define an SLO, generate normal and failing traffic, and create an alert tied to user impact with a runnable response guide.

### Advanced: Incident and recovery exercise

Inject a controlled dependency failure, capture a timeline, recover the service, and publish a review with tested follow-up improvements.

## Readiness checklist

- [ ] Distinguish an SLI, SLO, error budget, and contractual SLA.
- [ ] Explain why each alert requires action and who can take it.
- [ ] Recover from a rehearsed failure and verify the user journey afterward.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Distributed systems](../distributed-systems/README.md)
- [DevOps and delivery](../devops/README.md)
- [Technical writing and documentation](../technical-writing/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
