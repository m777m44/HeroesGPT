<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# AI and machine learning

Build predictive systems with honest evaluation, reproducible data handling, and comparisons against simple baselines.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Python, arrays, basic probability, and introductory linear algebra.
- Comfort cleaning tabular data and separating features from targets.

## Learning path

1. Define a prediction task, its decision context, and a baseline before selecting a model.
2. Split data by the real deployment setting and fit preprocessing only on the permitted training data.
3. Train and compare a few appropriate models using meaningful metrics and error analysis.
4. Package inference with versioned artifacts, document limitations, and monitor for changes in data and performance.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [scikit-learn user guide](https://scikit-learn.org/stable/user_guide.html) | Documentation | Learn preprocessing, model selection, evaluation, and classical machine learning workflows. |
| [PyTorch tutorials](https://docs.pytorch.org/tutorials/) | Documentation | Study tensor-based modeling, training loops, and deep learning examples. |
| [scikit-learn source](https://github.com/scikit-learn/scikit-learn) | Repository | Inspect estimator interfaces, validation utilities, tests, and implementation details. |
| [PyTorch examples](https://github.com/pytorch/examples) | Repository | Read runnable example models while checking their assumptions and required resources. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Baseline prediction study

Choose a licensed public dataset, define a split and metric, and compare a trivial baseline with one trained model. Record leakage checks.

### Intermediate: Reproducible training pipeline

Version preprocessing, seeds, dependencies, and model artifacts. Compare models on the same held-out protocol and report error slices.

### Advanced: Monitored inference service

Serve a model with input validation and latency measurements. Add a data-quality check, rollback plan, and a model card describing intended use and limitations.

## Readiness checklist

- [ ] Explain the split strategy, baseline, and metric in terms of the real task.
- [ ] Identify plausible leakage paths and keep evaluation data out of model selection.
- [ ] Report failure cases, resource requirements, and limitations alongside aggregate scores.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Data science and experimentation](../data-science/README.md)
- [LLM engineering](../llm-engineering/README.md)
- [Computer vision](../computer-vision/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
