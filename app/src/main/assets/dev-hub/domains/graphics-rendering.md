<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Computer graphics and rendering

Turn geometry, materials, light, and cameras into images while understanding the rendering pipeline and its costs.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Vectors, matrices, trigonometry, and basic programming.
- Access to a graphics-capable environment; begin with small scenes.

## Learning path

1. Learn coordinates, transforms, cameras, rasterization, and the distinction between geometry and appearance.
2. Implement shading, textures, depth, and lighting in a small renderer or graphics API.
3. Study sampling, color management, physically motivated materials, and basic ray tracing.
4. Profile frame time, bandwidth, draw calls, or sample cost and compare optimizations with image-quality evidence.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [LearnOpenGL](https://learnopengl.com/) | Course | Follow practical explanations of a rasterization pipeline and graphics programming. |
| [Ray Tracing in One Weekend](https://raytracing.github.io/) | Book | Build a small ray tracer and learn sampling, materials, and image formation. |
| [LearnOpenGL source](https://github.com/JoeyDeVries/LearnOpenGL) | Repository | Compare implementation examples with the associated explanations. |
| [Three.js source](https://github.com/mrdoob/three.js) | Repository | Explore a browser-based rendering library and a broad set of focused examples. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Transform and lighting scene

Render a few objects with a movable camera and a documented coordinate system. Show correct normals and depth handling.

### Intermediate: Small ray tracer

Implement spheres, diffuse and reflective materials, and antialiasing. Include deterministic test scenes and compare image outputs.

### Advanced: Measured rendering feature

Add a rendering feature such as instancing or a material model. Measure frame cost or convergence and explain visual and numerical trade-offs.

## Readiness checklist

- [ ] Explain coordinate transforms and the role of normals and color spaces.
- [ ] Distinguish numerical artifacts, sampling noise, and incorrect scene data.
- [ ] Profile a representative scene and compare image quality before and after optimization.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Game development](../game-development/README.md)
- [Computer vision](../computer-vision/README.md)
- [WebAssembly](../webassembly/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
