<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Game development

Build playable systems through input, simulation, feedback, level design, asset workflows, and iterative playtesting.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic programming, vectors, and comfort with an editor.
- A small game idea and assets you created or are licensed to use.

## Learning path

1. Choose one engine and build a playable loop using scenes, input, movement, and collision.
2. Understand frame updates, physics timing, state transitions, resources, and save data.
3. Add feedback, menus, audio, accessibility options, and a small content pipeline.
4. Playtest early, profile a real bottleneck, and package a build with clear controls and asset attribution.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Godot getting started](https://docs.godotengine.org/en/stable/getting_started/introduction/index.html) | Documentation | Learn an engine's scene model and build a small game from official guidance. |
| [Game Programming Patterns](https://gameprogrammingpatterns.com/) | Book | Study architectural patterns grounded in game-programming problems. |
| [Godot engine](https://github.com/godotengine/godot) | Repository | Explore engine implementation, issue reports, and contribution practices. |
| [Godot demo projects](https://github.com/godotengine/godot-demo-projects) | Repository | Inspect focused examples and check their engine-version requirements. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: One-screen arcade game

Build a complete loop with restart, score, pause, and clear controls. Include a playable export and an asset-license list.

### Intermediate: Small level-based game

Add persistence, audio settings, remappable controls where practical, and several tested levels. Record feedback from people unfamiliar with the game.

### Advanced: Performance-tested vertical slice

Build a short polished slice with a performance target and representative content. Profile and fix one bottleneck, then document platform and production limits.

## Readiness checklist

- [ ] Explain the update loop, simulation timing, and ownership of game state.
- [ ] Ship a playable build that someone else can start without your editor.
- [ ] Use playtest evidence and profiling rather than adding features to avoid fixing the core loop.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Computer graphics and rendering](../graphics-rendering/README.md)
- [Accessibility and inclusive interfaces](../accessibility/README.md)
- [Testing and software quality](../testing-quality/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
