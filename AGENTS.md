# Git Commits

- **Never** add the AI (or any automated tool) as a co-author to commits. Commit authorship is human-only.

# Code Organization

- Sort all classes into appropriate subdirectories. Do not dump everything into a single flat package.
- All new modules must be prefixed with `metacraft-` (e.g., `metacraft-core`, `metacraft-util`).

# Reuse Existing Code

- **Do not reinvent the wheel.** Before writing a new utility, helper, or algorithm, search the codebase *and all imported libraries* (including Minecraft itself and its dependencies) for existing implementations.
- If equivalent functionality already exists, **use that code**.
- **Insufficient code in another METAmods module:** do **not** create a parallel copy. Tweak the existing module in place so it serves both callers.
- **Insufficient code in an external dependency** (Minecraft, Mojang libraries, DataFixerUpper, other mods, etc.): you **may** write your own implementation, since the dependency cannot be modified.

# Serialization

- Always use **DataFixerUpper codecs** for (de)serialization.
- Never write or modify custom JSON parsers. If you encounter a legacy custom parser, migrate it to a codec instead of extending it.

# Testing

- Add JUnit tests and game tests **only** when:
  - correctness is critical (e.g., data migration, resource management, network protocol), or
  - the user explicitly requests a test.
- Keep the number of tests to a **minimum**. One or two focused tests per feature is sufficient.
- Avoid large, multi-assertion test methods. Each test should verify a single behaviour.

# Documentation

- **Do not create README files** for new modules, even if the user requests one. Module purpose and usage should be conveyed through code comments, Javadoc, and package structure instead.

# Pull Requests

- PR titles and descriptions should be **short, concise, and to the point**.
- One sentence explaining the change is usually enough. Do not write essays or enumerate every minor edit.