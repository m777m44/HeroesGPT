<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# Data science and experimentation

Turn a question into a reproducible analysis with defensible statistics, clear assumptions, and useful communication.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Python or another analysis language and basic descriptive statistics.
- Familiarity with tables, missing values, and reading CSV or similar data.

## Learning path

1. Write a concrete question, identify the unit of analysis, and document how the data was collected.
2. Clean and explore the data while preserving provenance and distinguishing missingness from valid zero values.
3. Choose statistical methods that match the study design and state uncertainty and confounding limitations.
4. Package the analysis as a reproducible workflow with figures, data documentation, and a conclusion tied to the original question.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [pandas getting started](https://pandas.pydata.org/docs/getting_started/index.html) | Documentation | Learn tabular data manipulation and the library's core data structures. |
| [Scientific Python lectures](https://lectures.scientific-python.org/) | Course | Study numerical computing, visualization, and scientific Python workflows. |
| [pandas source](https://github.com/pandas-dev/pandas) | Repository | Explore data-frame operations, test cases, and behavior around difficult data. |
| [Jupyter Notebook source](https://github.com/jupyter/notebook) | Repository | Study an interactive analysis environment and its notebook-based workflow. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Reproducible exploration

Analyze a licensed public dataset with a data dictionary, missingness report, and three clearly labeled figures. Include a script that reruns the analysis.

### Intermediate: Experiment analysis

Analyze a simulated or documented experiment with an explicit estimand, uncertainty intervals, and stated assumptions. Check how exclusions affect the result.

### Advanced: Decision-focused analysis package

Build a versioned analysis pipeline and a short decision memo. Separate measured associations from causal claims and include sensitivity checks.

## Readiness checklist

- [ ] Explain the sampling process and which population your conclusion concerns.
- [ ] Report uncertainty and distinguish exploratory findings from planned tests.
- [ ] Recreate every figure and table from documented inputs.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Data analytics and visualization](../data-analytics/README.md)
- [AI and machine learning](../ai-machine-learning/README.md)
- [Technical writing and documentation](../technical-writing/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
