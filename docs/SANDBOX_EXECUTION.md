# Running shell files in the Android sandbox

The runner starts the bundled Alpine PRoot with the project mapped at
`/workspace`. Project files are copied there under their relative paths; shell
files are made executable, while the selected script is run using bash (or sh
when bash is unavailable). PRoot is a compatibility environment, **not a
security boundary**: generated scripts require the normal user approval and
must be reviewed before execution.

Docker and a Docker daemon are not available in this environment. A script
that requires image builds or container orchestration needs an environment
that actually supports them, or a task-specific replacement designed and
reviewed for Alpine. Removing the `docker` lines is not generally equivalent.
Likewise, a missing `./launch_sandbox.sh` cannot be fixed by changing
permissions: the file and its interpreter must actually exist at the expected
path. A file reported missing may also have an unavailable interpreter in its
shebang.

For exit 127 the runner shows diagnostics based on the process output. It does
not rewrite and rerun a script after partial execution: doing so could repeat
network requests, deployments, file deletion or other side effects. Fix or
regenerate the project files, review the changes, then start a new run.
