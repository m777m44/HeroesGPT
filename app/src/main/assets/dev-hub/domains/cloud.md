<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Infrastructure and operations

# Cloud engineering

Build infrastructure with explicit identity, networking, deployment, observability, and cost boundaries.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic Linux, networking, and deployment of a small application.
- A local sandbox first; a provider account is optional and may incur charges.

## Learning path

1. Learn one provider's identity model, regions, networking, compute, and storage before comparing services.
2. Deploy a small service with least-privilege access, separated configuration, and managed secrets.
3. Represent infrastructure as reviewed code and design backups, logs, and recovery alongside the application.
4. Test a failure and teardown procedure, then review quotas, billing controls, and every resource that remains allocated.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [AWS overview](https://docs.aws.amazon.com/whitepapers/latest/aws-overview/introduction.html) | Documentation | Map one provider's service categories before choosing specific products. |
| [Azure Architecture Center](https://learn.microsoft.com/en-us/azure/architecture/) | Documentation | Compare architecture patterns, design considerations, and operational guidance. |
| [Cloud Foundation Fabric](https://github.com/GoogleCloudPlatform/cloud-foundation-fabric) | Repository | Read infrastructure examples and blueprints for Google Cloud; review permissions before use. |
| [AWS CDK examples](https://github.com/aws-samples/aws-cdk-examples) | Repository | Study infrastructure-as-code examples rather than deploying unreviewed templates. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Documented sandbox deployment

Run a small service locally or in a disposable cloud environment. Record identity, networking, configuration, and a complete teardown checklist.

### Intermediate: Infrastructure-as-code environment

Provision an isolated application and database with reviewed code, secret references, and backup configuration. Verify repeatable deployment and destruction.

### Advanced: Recovery and cost review

Simulate a dependency failure, recover from backup, and document the observed recovery time. Inventory ongoing charges and identify abandoned resources.

## Readiness checklist

- [ ] Explain which identities can deploy, read data, or change permissions.
- [ ] Reproduce the environment from reviewed code without committed credentials.
- [ ] Demonstrate recovery and confirm teardown with a resource inventory.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [DevOps and delivery](../devops/README.md)
- [Networking and internet protocols](../networking/README.md)
- [Site reliability engineering](../sre/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
