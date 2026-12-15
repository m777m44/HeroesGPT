<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Infrastructure and operations

# Networking and internet protocols

Trace how applications communicate through DNS, IP, transport protocols, TLS, HTTP, proxies, and firewalls.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic command-line use and understanding of processes.
- A local development environment where you can run a client and server.

## Learning path

1. Learn addressing, routing, ports, DNS resolution, and the distinction between a host and a service.
2. Trace TCP and UDP behavior, then study TLS and HTTP at the application boundary.
3. Inspect a request with client diagnostics and packet captures in a controlled local lab.
4. Introduce latency, connection failures, DNS mistakes, and proxy rules; explain symptoms using evidence from each layer.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [MDN HTTP overview](https://developer.mozilla.org/en-US/docs/Web/HTTP/Overview) | Documentation | Understand HTTP messages, intermediaries, caching, and the request-response model. |
| [Wireshark documentation](https://www.wireshark.org/docs/) | Documentation | Learn packet inspection and protocol analysis using project-maintained guides. |
| [Wireshark source](https://github.com/wireshark/wireshark) | Repository | Explore protocol dissectors and the structure of a network analysis tool. |
| [curl source](https://github.com/curl/curl) | Repository | Study a widely used transfer client and its protocol and TLS integration. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Request tracing notebook

Resolve a hostname, call a local HTTP server, and explain the DNS, connection, TLS, and HTTP stages visible in your tools.

### Intermediate: Reverse proxy lab

Place a local service behind a proxy with TLS in a development setup. Test headers, timeouts, routing, and upstream failures.

### Advanced: Failure diagnosis playground

Create reproducible latency, DNS, and connection-failure scenarios in an isolated lab. Write a diagnosis guide supported by captures and logs.

## Readiness checklist

- [ ] Explain the difference between name resolution, routing, connection establishment, and application errors.
- [ ] Capture only traffic you are authorized to inspect and protect captured credentials.
- [ ] Diagnose a failing request layer by layer rather than changing random timeouts.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Linux and systems fundamentals](../linux-systems/README.md)
- [Cybersecurity and application security](../security/README.md)
- [Distributed systems](../distributed-systems/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
