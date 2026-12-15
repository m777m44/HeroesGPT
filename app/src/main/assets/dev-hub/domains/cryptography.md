<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Applied cryptography

Use reviewed cryptographic libraries and established protocols while understanding keys, nonces, authenticity, and lifecycle risks.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Programming, binary data, and basic probability or discrete mathematics.
- A clear application threat model and willingness to avoid custom production cryptography.

## Learning path

1. Distinguish hashing, password hashing, message authentication, encryption, and digital signatures.
2. Use high-level authenticated-encryption and password-hashing interfaces with library-managed safe defaults where available.
3. Design key generation, storage, rotation, identity binding, and failure handling as part of the application.
4. Test tampering and malformed inputs, review protocol assumptions, and clearly label any handwritten primitive as educational only.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Python cryptography documentation](https://cryptography.io/en/latest/) | Documentation | Use high-level recipes and understand the boundary between supported interfaces and low-level primitives. |
| [Libsodium documentation](https://libsodium.gitbook.io/doc) | Documentation | Study a library's authenticated encryption, hashing, and key-handling interfaces. |
| [cryptography source](https://github.com/pyca/cryptography) | Repository | Read a maintained Python cryptography library's interfaces and tests. |
| [Libsodium source](https://github.com/jedisct1/libsodium) | Repository | Explore implementation and test organization in a cryptographic library. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Tamper-evident message example

Use a maintained library to authenticate messages and reject altered input. Document key handling and what authentication does not protect.

### Intermediate: Encrypted local archive prototype

Use authenticated encryption with a versioned file format and established key-derivation interface. Test corrupted files and wrong-key behavior.

### Advanced: Key rotation design exercise

Build a small signing or encryption service with key identifiers and a rotation simulation. Document compromise recovery and obtain expert review before any production use.

## Readiness checklist

- [ ] Explain the security goal of each primitive and avoid treating hashing as encryption.
- [ ] Follow the chosen library's nonce, randomness, key, and error-handling requirements.
- [ ] Describe key compromise and recovery rather than focusing only on the encryption call.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Cybersecurity and application security](../security/README.md)
- [Networking and internet protocols](../networking/README.md)
- [Blockchain and smart contracts](../blockchain-web3/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
