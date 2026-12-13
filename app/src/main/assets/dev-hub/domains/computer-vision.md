<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Data and artificial intelligence

# Computer vision

Process and interpret images with reproducible evaluation, careful data splits, and realistic deployment constraints.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Python, arrays, linear algebra basics, and introductory machine learning.
- Image data with a documented license and permission to use it.

## Learning path

1. Learn image representation, color spaces, filtering, geometry, and how preprocessing changes the input.
2. Build a classical or pretrained baseline appropriate to classification, detection, segmentation, or matching.
3. Split data by subjects or acquisition context when needed and evaluate performance across relevant conditions.
4. Test robustness, inference latency, memory, privacy, and failure handling in the intended environment.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [OpenCV tutorials](https://docs.opencv.org/4.x/d9/df8/tutorial_root.html) | Documentation | Learn image processing, feature extraction, geometry, and computer vision APIs. |
| [Torchvision documentation](https://docs.pytorch.org/vision/stable/index.html) | Documentation | Study image transforms, datasets, models, and vision-specific evaluation tools. |
| [OpenCV source](https://github.com/opencv/opencv) | Repository | Inspect computer-vision algorithms and their tests and examples. |
| [Torchvision source](https://github.com/pytorch/vision) | Repository | Read model and transform implementations and compare preprocessing assumptions. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Image processing explorer

Implement several documented filters or geometric operations on licensed sample images. Compare outputs and test channel and shape handling.

### Intermediate: Evaluated image classifier

Train or adapt a model with a leakage-aware split. Report a confusion matrix and error examples across lighting or acquisition conditions.

### Advanced: Resource-constrained vision pipeline

Run a vision task on a target device or constrained runtime. Measure end-to-end latency, memory, and failure behavior on unfamiliar inputs.

## Readiness checklist

- [ ] Explain the preprocessing expected by the model or algorithm.
- [ ] Justify the data split and avoid near-duplicate images across evaluation boundaries.
- [ ] Report condition-specific failures and protect identifiable or sensitive image data.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [AI and machine learning](../ai-machine-learning/README.md)
- [Computer graphics and rendering](../graphics-rendering/README.md)
- [Embedded systems and IoT](../embedded-iot/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
