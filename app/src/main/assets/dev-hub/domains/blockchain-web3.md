<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Blockchain and smart contracts

Study distributed ledgers, transactions, contract execution, and adversarial interfaces using local chains or test networks.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic programming, cryptographic concepts, and distributed-system fundamentals.
- A local development chain; never use real funds or production keys for learning exercises.

## Learning path

1. Understand accounts, signatures, transactions, execution fees, consensus assumptions, and finality in the chosen system.
2. Write a minimal contract and test access control, state transitions, events, and invalid calls locally.
3. Study common contract failure patterns and use reviewed libraries with explicit upgrade and ownership assumptions.
4. Test application integration, indexing, key separation, and incident limits; obtain specialist review before production use.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Ethereum developer documentation](https://ethereum.org/en/developers/docs/) | Documentation | Learn one ecosystem's accounts, transactions, contracts, and execution model. |
| [Solidity documentation](https://docs.soliditylang.org/en/latest/) | Documentation | Study language semantics and security considerations for smart contracts. |
| [Go Ethereum source](https://github.com/ethereum/go-ethereum) | Repository | Inspect a client implementation and local development tooling. |
| [OpenZeppelin Contracts](https://github.com/OpenZeppelin/openzeppelin-contracts) | Repository | Read reusable contract modules and tests while checking version-specific assumptions. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Local contract state machine

Implement a small contract on a local chain with explicit permissions and events. Test every state transition and rejected call.

### Intermediate: Test-network application

Build an interface for a test-only contract, expose transaction state clearly, and handle rejected signatures, reorganizations, and failed execution.

### Advanced: Contract invariant lab

Define and fuzz contract invariants, review privileged operations, and simulate an upgrade or pause design. Publish limitations without claiming an audit.

## Readiness checklist

- [ ] Separate learning accounts and keys from any account holding real assets.
- [ ] Explain authorization, finality assumptions, and irreversible effects.
- [ ] Test invalid and adversarial call sequences and seek review before production deployment.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Applied cryptography](../cryptography/README.md)
- [Distributed systems](../distributed-systems/README.md)
- [Cybersecurity and application security](../security/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
