<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Core engineering

# Algorithms and data structures

Choose representations and algorithms by correctness, complexity, and the workload you actually have.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Functions, loops, recursion, and collections in one programming language.
- Basic algebra and comfort tracing a short program by hand.

## Learning path

1. Analyze time and space complexity while implementing arrays, lists, stacks, queues, and hash tables.
2. Study sorting, searching, recursion, and invariants; compare expected and worst-case behavior.
3. Implement trees, heaps, graphs, and standard traversals, then apply greedy and dynamic programming techniques.
4. Use profiling and workload-shaped benchmarks to justify a data-structure choice rather than optimizing by intuition.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [MIT Introduction to Algorithms](https://ocw.mit.edu/courses/6-006-introduction-to-algorithms-fall-2011/) | Course | Study foundational algorithmic reasoning with lectures, assignments, and course materials. |
| [Open Data Structures](https://opendatastructures.org/) | Book | Read data-structure implementations alongside their analysis. |
| [The Algorithms Python](https://github.com/TheAlgorithms/Python) | Repository | Compare educational implementations after solving a problem independently. |
| [The Algorithms JavaScript](https://github.com/TheAlgorithms/JavaScript) | Repository | Read alternative implementations and discuss language-specific representation choices. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Tested collection library

Implement a stack, queue, and hash-backed lookup. State invariants and test empty, duplicate, and boundary cases.

### Intermediate: Route finder

Represent a graph and implement breadth-first search and weighted shortest paths. Test disconnected nodes and explain algorithm assumptions.

### Advanced: Workload-based index comparison

Compare a sorted list, hash table, and tree-based index on read-heavy and write-heavy workloads. Publish reproducible timing and memory results.

## Readiness checklist

- [ ] State the invariant and complexity of a chosen algorithm.
- [ ] Select edge cases that could falsify your solution, rather than only checking examples.
- [ ] Explain the assumptions under which an algorithm is correct and efficient.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [System design](../system-design/README.md)
- [Career development and interviews](../career-interviews/README.md)
- [Compilers and interpreters](../compilers/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
