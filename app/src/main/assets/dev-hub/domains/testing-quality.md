<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Quality and developer growth

# Testing and software quality

Build confidence through risk-based tests, reproducible failures, useful feedback, and maintainable automation.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Ability to read and change a small codebase.
- A testable feature with explicit expected behavior.

## Learning path

1. Identify business risks and write observable acceptance criteria before choosing a test framework.
2. Test small units and boundaries with controlled inputs, clear assertions, and minimal mocking.
3. Add integration and end-to-end tests for important workflows, keeping fixtures isolated and failures diagnosable.
4. Improve the suite with reproducibility, flake investigation, coverage interpretation, and targeted performance or property checks.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [pytest documentation](https://docs.pytest.org/en/stable/) | Documentation | Learn test discovery, fixtures, parameterization, and useful failure reporting. |
| [Playwright introduction](https://playwright.dev/docs/intro) | Documentation | Build browser-based checks around user-visible behavior. |
| [pytest source](https://github.com/pytest-dev/pytest) | Repository | Study a test framework's own test suite, plugins, and fixture design. |
| [Playwright source](https://github.com/microsoft/playwright) | Repository | Explore browser automation implementation and example testing patterns. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Regression test collection

Choose a small application, reproduce three meaningful bugs, and add tests that fail before each fix and pass afterward.

### Intermediate: Critical-path integration suite

Test a user journey across service and database boundaries with isolated fixtures. Cover failures and unauthorized actions, not only success.

### Advanced: Reliable quality pipeline

Add a small set of end-to-end checks, analyze a flaky test, and introduce one property or performance check justified by product risk.

## Readiness checklist

- [ ] Explain which failure each test is intended to catch.
- [ ] Make tests independent, repeatable, and understandable when they fail.
- [ ] Use coverage as evidence of execution, not proof that the system is correct.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Developer tools and workflow](../developer-tools/README.md)
- [DevOps and delivery](../devops/README.md)
- [Accessibility and inclusive interfaces](../accessibility/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
