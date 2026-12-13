<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Core engineering

# WebAssembly

Compile portable modules and design explicit interfaces between sandboxed code and its browser or server host.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- One language that can target WebAssembly and basic build-tool knowledge.
- Understanding of functions, memory, and host application interfaces.

## Learning path

1. Learn the module model, imports, exports, linear memory, and the difference between WebAssembly and JavaScript APIs.
2. Compile a small function and call it from a host with explicit serialization and error handling.
3. Explore WASI or component interfaces, checking runtime support for the exact features you choose.
4. Measure boundary-crossing overhead, constrain capabilities, and package reproducible builds for your target runtime.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [WebAssembly developer guide](https://webassembly.org/getting-started/developers-guide/) | Documentation | Understand the ecosystem and routes from source languages to modules. |
| [Wasmtime documentation](https://docs.wasmtime.dev/) | Documentation | Learn a runtime's embedding, security, and WASI-related interfaces. |
| [Wasmtime source](https://github.com/bytecodealliance/wasmtime) | Repository | Inspect runtime implementation and examples of embedding portable modules. |
| [Emscripten source](https://github.com/emscripten-core/emscripten) | Repository | Explore a toolchain for bringing C and C++ programs to WebAssembly. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Portable computation module

Compile a deterministic computation and call it from a browser or CLI host. Test input validation and result parity with a native build.

### Intermediate: Capability-limited plugin

Build a small host that loads a module with explicit allowed operations. Test missing imports, traps, and resource limits.

### Advanced: Measured module integration

Move one measured hotspot or reusable library behind a module interface. Compare end-to-end performance, payload size, and debugging costs.

## Readiness checklist

- [ ] Explain imports, exports, linear memory, and which capabilities come from the host.
- [ ] Verify the runtime features your module requires instead of assuming universal support.
- [ ] Measure the full call path and handle traps and resource exhaustion.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Compilers and interpreters](../compilers/README.md)
- [Cybersecurity and application security](../security/README.md)
- [Frontend development](../frontend/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
