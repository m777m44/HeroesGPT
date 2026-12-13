<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# Natural language processing

Represent, analyze, and evaluate language data while accounting for ambiguity, domain variation, and annotation limits.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Python, text processing, and introductory statistics or machine learning.
- A text dataset with clear usage rights and a defined target task.

## Learning path

1. Define the language, domain, labels, and annotation guidelines before collecting or transforming text.
2. Learn tokenization, normalization, lexical methods, and simple statistical baselines.
3. Compare linguistic pipelines or pretrained representations using a split that reflects the intended users and documents.
4. Analyze errors by language variety, document type, and label ambiguity, and document privacy and deployment constraints.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Natural Language Processing with Python](https://www.nltk.org/book/) | Book | Study language-processing tasks and linguistic foundations through practical examples. |
| [spaCy usage guides](https://spacy.io/usage) | Documentation | Learn tokenization, annotation pipelines, training, and production-oriented NLP workflows. |
| [spaCy source](https://github.com/explosion/spaCy) | Repository | Inspect language pipelines, examples, and model integration. |
| [Tokenizers source](https://github.com/huggingface/tokenizers) | Repository | Explore how tokenization is implemented and why tokenizer choices affect downstream models. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Text exploration toolkit

Analyze a public text collection with documented tokenization, word statistics, and representative examples. Explain what normalization removes.

### Intermediate: Labeled text classifier

Create or use a documented label set and compare a simple baseline with one stronger model. Report class-specific errors and ambiguous examples.

### Advanced: Domain adaptation study

Evaluate an NLP pipeline on a new domain or language variety. Document annotation agreement, distribution differences, and which improvements generalize.

## Readiness checklist

- [ ] Explain how tokenization and normalization affect your task.
- [ ] Distinguish annotation uncertainty from model error and inspect representative failures.
- [ ] Protect personal text data and report where the evaluation may not transfer.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [LLM engineering](../llm-engineering/README.md)
- [AI and machine learning](../ai-machine-learning/README.md)
- [Data science and experimentation](../data-science/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
