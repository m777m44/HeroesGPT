<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Core engineering

# Compilers and interpreters

Translate source text into meaning and execution while making errors understandable and transformations testable.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Recursion, trees, stacks, and one programming language.
- Basic familiarity with parsing, types, or low-level execution is helpful but not required to begin.

## Learning path

1. Define a tiny language and implement tokenization with source locations and useful lexical errors.
2. Build a parser and abstract syntax tree, then implement scope resolution and semantic checks.
3. Add an interpreter or intermediate representation and test evaluation order, control flow, and error cases.
4. Study code generation and optimization only after the language's semantics are explicit and regression-tested.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Crafting Interpreters](https://craftinginterpreters.com/) | Book | Build an interpreter while learning language design and execution models. |
| [LLVM documentation](https://llvm.org/docs/) | Documentation | Study compiler infrastructure, intermediate representation, and implementation tutorials. |
| [Crafting Interpreters source](https://github.com/munificent/craftinginterpreters) | Repository | Compare your implementation with the book's source and test suite. |
| [LLVM project](https://github.com/llvm/llvm-project) | Repository | Explore a large compiler toolchain and its testing and review conventions. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Expression interpreter

Parse arithmetic with precedence and parentheses. Report line and column errors and test malformed expressions.

### Intermediate: Small scripting language

Add variables, functions, lexical scope, and control flow. Write a language reference and a conformance test set.

### Advanced: Bytecode or IR backend

Compile the same language to bytecode or a documented IR. Compare it with the interpreter and test transformations against observable semantics.

## Readiness checklist

- [ ] Explain the separation between lexing, parsing, semantic analysis, and execution.
- [ ] Preserve source locations and report actionable errors.
- [ ] Show that an optimization preserves behavior for your defined language semantics.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Algorithms and data structures](../algorithms-data-structures/README.md)
- [Programming languages](../programming-languages/README.md)
- [WebAssembly](../webassembly/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
