<!-- Generated from catalog.json by scripts/build.py. Edit the catalog, then rebuild. -->
[All domains](../../README.md#domain-directory) / Specialist engineering

# Cybersecurity and application security

Identify trust boundaries, prevent common application flaws, and verify defenses in environments you are authorized to test.

This guide is a route through the field. Pick one stack and one project; use the remaining links when they solve a specific problem.

## Before you start

- Basic HTTP, programming, operating-system concepts, and networking.
- An isolated local lab or explicit written authorization for every system you test.

## Learning path

1. Model assets, actors, entry points, and trust boundaries before selecting security tools.
2. Learn secure input handling, authentication, authorization, session management, and secret storage.
3. Practice finding and fixing vulnerabilities in intentionally vulnerable local applications, preserving a reproducible test case.
4. Integrate dependency review, security tests, logging, and a responsible reporting process into normal development.

## Selected resources

| Resource | Type | Use it for |
| --- | --- | --- |
| [OWASP Web Security Testing Guide](https://owasp.org/www-project-web-security-testing-guide/) | Reference | Study a structured approach to authorized web application security testing. |
| [OWASP Cheat Sheet Series](https://cheatsheetseries.owasp.org/) | Reference | Find focused defensive guidance for specific application-security problems. |
| [OWASP Juice Shop](https://github.com/juice-shop/juice-shop) | Repository | Run an intentionally vulnerable application in an isolated practice environment. |
| [OWASP WSTG source](https://github.com/OWASP/wstg) | Repository | Read and contribute to testing guidance and its supporting material. |

Read the documentation for the version you install. A repository link is an invitation to study its code, not a recommendation to adopt every dependency. External projects keep their own licenses; hosted services and hardware may cost money.

## Build something

### Starter: Threat model and defensive review

Map a small application's assets and trust boundaries, identify plausible failures, and implement one defense with a regression test.

### Intermediate: Authorized local security lab

Run an intentionally vulnerable app locally, document a finding without exposing a public target, and demonstrate the corresponding fix or mitigation.

### Advanced: Security regression pipeline

Add dependency checks, authorization tests, secret-handling checks, and a triage process. Explain what the automation cannot detect.

## Readiness checklist

- [ ] Explain authorization at each resource boundary and test denied access.
- [ ] Keep practice targets isolated and document authorization and scope.
- [ ] Report reproducible findings with impact, evidence, and a defensive remediation path.

For every project, include setup instructions, a reproducible example, tests or a repeatable evaluation, and a short explanation of trade-offs. Keep credentials and private data out of commits.

## Go deeper

- [Applied cryptography](../cryptography/README.md)
- [Networking and internet protocols](../networking/README.md)
- [Backend development](../backend/README.md)

## Improve this guide

Found a broken link or a missing prerequisite? Follow the [contribution guide](../../CONTRIBUTING.md). Prefer a focused correction with a clear reason over a large link dump.
