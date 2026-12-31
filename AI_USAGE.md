# AI Usage Disclaimer

This project is developed with the assistance of AI coding agents. This file
discloses what was AI-generated and what was not, so users, reviewers and
downstream maintainers can judge the code with that context in mind.

## What was written by AI

All development of this fork since December 2026 — the commits authored as
`agent <agent@helios.local>` — was produced with AI coding agents working
under the workflow described in `AGENTS.md`. That covers substantial parts of
the Java UI code, the native JNI bridge, the Gradle/CMake build system, the
firmware patch machinery in `patch/`, the manual viewer, the documentation
and the release tooling.

The agents run on the OpenCode harness with large language models. The
repository does not record which specific model was used in each session, but
the majority of the work has been done by Qwen4 35B A3B GGUF.

## What was not written by AI

- The WP 34s firmware itself (the `wp34s/` submodule, pinned to revision
  r3928) is human-written GPL software by the WP 34s project authors.
- The original Android port code is by Pablo Martín Medrano (2020–2021) and
  Jacopo Maltagliati (2025), as recorded in the git history and the copyright
  headers of the source files.

AI tools are not copyright holders; attribution in this repository rests with
the human authors and copyright holders named in the git history and file
headers.

## Human role and reliability

The repository maintainer directs the work, decides what is committed, and
takes responsibility for the project. AI-generated code can nonetheless
contain subtle errors, and this project has no automated test suite:
verification is done by building the app and exercising it manually.
Contributors and users should review the code as they normally would and
should not assume that every line has been independently verified by a human.

## Licensing

AI assistance does not change the project's licensing. The code is released
under the GNU General Public License v3 or later (see `LICENSE`); the upstream
firmware carries its own GPL terms.

---

*This disclaimer itself was drafted with AI assistance at the maintainer's
direction.*
