<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Quality and developer growth

# Accessibility and inclusive interfaces

Build interfaces people can perceive, operate, understand, and use with different devices and assistive technologies.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic HTML and UI development for web work, or equivalent native UI concepts.
- Willingness to test with a keyboard and available assistive tools.

## Learning path

1. Learn semantic structure, accessible names, focus behavior, labels, and how assistive technologies expose an interface.
2. Build forms, navigation, and interactive controls using native elements before inventing custom widgets.
3. Test keyboard use, zoom, contrast, motion preferences, errors, and screen-reader behavior on representative workflows.
4. Combine automated checks with manual testing and user feedback; document remaining barriers and prioritize their impact.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [WAI tutorials](https://www.w3.org/WAI/tutorials/) | Documentation | Learn accessible page structure, forms, images, tables, and common interaction patterns. |
| [WCAG overview](https://www.w3.org/WAI/standards-guidelines/wcag/) | Reference | Understand the guidelines and their supporting explanatory material. |
| [axe-core source](https://github.com/dequelabs/axe-core) | Repository | Study automated accessibility rules and their documented limitations. |
| [Pa11y source](https://github.com/pa11y/pa11y) | Repository | Explore automated checks that can support, but not replace, manual evaluation. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Accessible form

Build a form with clear labels, instructions, validation, and error recovery. Verify keyboard order and screen-reader announcements.

### Intermediate: Workflow accessibility review

Audit a complete user journey with automated and manual checks. Record barriers, reproduction steps, impact, and tested fixes.

### Advanced: Accessible component library slice

Build several reusable controls with documented semantics and focus behavior. Test across input methods and include known limitations.

## Readiness checklist

- [ ] Complete the primary workflow using a keyboard and explain focus movement.
- [ ] Provide meaningful names, instructions, errors, and non-color-only cues.
- [ ] Combine automation with manual testing rather than treating a clean scan as complete verification.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Frontend development](../frontend/README.md)
- [UI and UX design](../ui-ux-design/README.md)
- [Testing and software quality](../testing-quality/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
