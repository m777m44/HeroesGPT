<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Build software

# Full-stack development

Connect frontend, backend, data, and deployment into a coherent product that people can actually use.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Ability to build a simple web page and a basic HTTP endpoint.
- Basic SQL, Git, and familiarity with browser network tools.

## Learning path

1. Define a small user journey and its data model before choosing the application stack.
2. Build one vertical slice from browser interaction through server validation to persistent storage.
3. Handle sessions, authorization, forms, caching, and shared contracts across the client-server boundary.
4. Add end-to-end tests, deployment configuration, migrations, and a rollback procedure.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [Full Stack Open](https://fullstackopen.com/en/) | Course | Follow exercises that connect frontend development, servers, testing, and deployment. |
| [Next.js documentation](https://nextjs.org/docs) | Documentation | Study one integrated React application framework and its routing and rendering model. |
| [Next.js source](https://github.com/vercel/next.js) | Repository | Read framework examples and investigate rendering or deployment behavior. |
| [React Router source](https://github.com/remix-run/react-router) | Repository | Explore routing, data loading, and application patterns in another ecosystem project. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Personal project tracker

Build and deploy one create-read-update-delete workflow with a database. Include validation on the server and useful client feedback.

### Intermediate: Team scheduling app

Implement invitation-based membership, timezone-aware scheduling, and end-to-end authorization tests. Explain concurrent editing behavior.

### Advanced: Resilient small product

Add background work, monitoring, backups, and a documented recovery drill. Run a small usability test and fix one observed problem.

## Readiness checklist

- [ ] Trace a user action through every layer and identify each trust boundary.
- [ ] Test the entire user journey, including invalid and unauthorized actions.
- [ ] Rebuild the application from its README and restore a sample backup.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Frontend development](../frontend/README.md)
- [Backend development](../backend/README.md)
- [DevOps and delivery](../devops/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
