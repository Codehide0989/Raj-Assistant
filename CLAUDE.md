# Repository build rules

- All builds and tests run only on GitHub Actions, never on a local PC.
- Read `.github/workflows/` first and improve existing workflows rather than creating a duplicate workflow.
- The build workflow must run on every push, every pull request, and `workflow_dispatch`.
- Workflows must run tests before building the debug APK.
- Upload `app/build/outputs/apk/debug/app-debug.apk` as a GitHub Actions artifact for download and installation.
- Work on a separate branch. Push changes and inspect the GitHub Actions run result.
- If a run fails, read the logs, fix the problem, and push again until it passes. Never assume success without checking the run.
- If the logs cannot be read, ask for the error log; never infer or assume a build result.
- Never place API keys or keystores in source code. Store required secrets in GitHub Secrets and document each secret name and setup location.
- At the end of each phase, provide the GitHub Actions run link and the APK artifact name.
