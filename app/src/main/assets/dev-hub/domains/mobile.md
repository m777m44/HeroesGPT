<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Build software

# Mobile development

Create applications that respect device lifecycles, limited networks, platform conventions, and user privacy.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- One programming language and basic event-driven UI concepts.
- A development device or emulator and enough disk space for its toolchain.

## Learning path

1. Choose one native or cross-platform stack and learn its layout, navigation, and state model.
2. Understand lifecycle events, permissions, local storage, and platform-specific interaction conventions.
3. Implement network requests, offline behavior, background limitations, and secure credential storage.
4. Test on representative devices, add accessibility labels, and rehearse signing and release configuration.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Android courses](https://developer.android.com/courses) | Course | Learn native Android application development and platform fundamentals. |
| [Flutter documentation](https://docs.flutter.dev/) | Documentation | Follow a cross-platform UI toolkit's setup, architecture, and testing guidance. |
| [Flutter source](https://github.com/flutter/flutter) | Repository | Inspect framework examples, widget tests, and platform integration issues. |
| [React Native source](https://github.com/facebook/react-native) | Repository | Explore a JavaScript-based native application stack and its platform boundaries. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Offline habit log

Create a locally persisted habit tracker with navigation and accessible controls. Demonstrate correct behavior after app restart.

### Intermediate: Resilient field notebook

Add account integration, queued edits, conflict handling, and airplane-mode tests. Clearly distinguish synced and pending changes.

### Advanced: Release-ready mobile client

Add deep links, crash reporting configuration, automated UI tests, and a signed test build. Document permissions and data retention.

## Readiness checklist

- [ ] Explain how your chosen platform handles lifecycle and background execution.
- [ ] Use platform-supported secure storage for tokens and request only needed permissions.
- [ ] Demonstrate offline recovery and keyboard, screen-reader, or platform accessibility support.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [API design and integration](../api-design/README.md)
- [Accessibility and inclusive interfaces](../accessibility/README.md)
- [Testing and software quality](../testing-quality/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
