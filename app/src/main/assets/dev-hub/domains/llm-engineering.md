<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# LLM engineering

Build language-model applications with explicit evaluation, grounded retrieval, constrained tools, and visible operating costs.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Python or JavaScript, HTTP APIs, and basic application testing.
- Familiarity with language-model limitations and a dataset of representative user tasks.

## Learning path

1. Define a narrow task, failure cases, and an evaluation set before choosing a model or writing a complex prompt.
2. Build a simple baseline with structured input-output handling, timeouts, and observable token or inference usage.
3. Add retrieval or tool use only when evaluation shows a need; treat retrieved text and tool output as untrusted data.
4. Test prompt injection, unsupported answers, data leakage, and tool misuse, then document review boundaries and recovery behavior.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Hugging Face LLM course](https://huggingface.co/learn/llm-course/chapter1/1) | Course | Learn tokenization, model use, datasets, and language-model workflows. |
| [Transformers documentation](https://huggingface.co/docs/transformers/index) | Documentation | Inspect model loading, inference, configuration, and supported tasks. |
| [Transformers source](https://github.com/huggingface/transformers) | Repository | Study implementations and examples rather than treating model interfaces as opaque. |
| [llama.cpp source](https://github.com/ggml-org/llama.cpp) | Repository | Explore local inference, model formats, and hardware-dependent execution trade-offs. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Evaluated document assistant

Answer questions over a small public document set and cite retrieved passages. Include unsupported questions and report when the assistant should abstain.

### Intermediate: Retrieval comparison lab

Compare a no-retrieval baseline with two retrieval strategies on the same fixed tasks. Report answer support, latency, and resource use.

### Advanced: Constrained tool-using assistant

Allow a small set of typed tools in a sandbox. Require explicit authorization for consequential actions and test malicious instructions in retrieved text.

## Readiness checklist

- [ ] Evaluate representative successes and failures instead of selecting only impressive demos.
- [ ] Keep secrets and private data out of unapproved model inputs and logs.
- [ ] Separate untrusted model suggestions from authorized application actions and measure cost or resource use.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Natural language processing](../natural-language-processing/README.md)
- [Cybersecurity and application security](../security/README.md)
- [API design and integration](../api-design/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
