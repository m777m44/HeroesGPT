<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Core engineering

# Distributed systems

Reason about concurrency, partial failure, replication, coordination, and the guarantees a networked system can offer.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Concurrency fundamentals and experience building a networked service.
- Basic data structures, persistence, and comfort reading technical papers.

## Learning path

1. Model unreliable networks, independent clocks, failures, and concurrent operations explicitly.
2. Study replication, consistency models, leader election, consensus, and durable logs.
3. Implement bounded retries, idempotency, backpressure, and mechanisms for detecting rather than hiding inconsistency.
4. Test under delayed, reordered, duplicated, and lost messages; compare observed behavior with the guarantees you claim.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [MIT distributed systems](https://pdos.csail.mit.edu/6.824/) | Course | Follow a systems course centered on papers, implementation, and failure reasoning. |
| [Raft resources](https://raft.github.io/) | Reference | Study a consensus algorithm through papers, visualizations, and implementation references. |
| [etcd source](https://github.com/etcd-io/etcd) | Repository | Inspect a distributed key-value store and its coordination and testing practices. |
| [Apache ZooKeeper source](https://github.com/apache/zookeeper) | Repository | Explore a coordination service and compare its API and operational model. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Idempotent job queue

Build a queue consumer with durable deduplication. Show what happens when it crashes before and after recording completion.

### Intermediate: Replicated key-value simulator

Simulate a leader and followers with message delays and partitions. Specify which reads may be stale and how recovery works.

### Advanced: Failure-injected replicated service

Implement or extend a teaching consensus system. Use deterministic fault scenarios and invariant checks rather than claiming production readiness.

## Readiness checklist

- [ ] State your system's failure model and consistency guarantees precisely.
- [ ] Explain why a retry can duplicate effects and how your design handles it.
- [ ] Reproduce a partition or crash and verify that your stated invariants still hold.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [System design](../system-design/README.md)
- [Networking and internet protocols](../networking/README.md)
- [Site reliability engineering](../sre/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
