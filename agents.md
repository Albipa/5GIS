## Legacy code (HIGH PRIORITY RULE)
The course exercises produced legacy code, located in /legacy (read-only reference; copy
into src/ only via the process below). The assignment says to "modify or extend the algorithms
implemented in the exercises", so REUSE LEGACY CODE WHENEVER POSSIBLE instead of writing new code.

Rules:
1. Before writing any class, check /docs/LEGACY_INVENTORY.md (created in Prompt 0) for an existing
   equivalent. If one exists, reuse it: extend, wrap, or adapt it. Only write new code when nothing
   suitable exists, and say why in the commit message.
2. Legacy conventions take precedence over the conventions in this file (package names, Raster
   API, row/column order, Java version, build setup) unless the legacy behaviour is demonstrably
   wrong. If you must deviate, document the deviation in docs/LEGACY_INVENTORY.md.
3. Prefer minimal, well-commented changes to legacy classes. Mark every modification with
   `// MODIFIED (generator project): <what and why>` and keep original method signatures where possible
   so other legacy code keeps working.
4. Never silently "fix" or rewrite legacy code. If you find a bug (e.g., locale-dependent number
   formatting, wrong row order, off-by-one), report it, fix it minimally, and record it.
5. Maintain docs/SOURCES.md: for every reused or adapted legacy file, list the original file/exercise,
   what was changed, and why. Any code from outside the legacy folder or from the internet must
   also be listed with its source/URL and licence. The course requires transparent documentation of
   borrowed code, and the user manual will draw on this file.
6. Legacy tests, if any, must keep passing.